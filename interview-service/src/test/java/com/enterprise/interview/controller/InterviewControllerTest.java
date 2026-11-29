package com.enterprise.interview.controller;

import com.enterprise.interview.dto.RescheduleInterviewRequest;
import com.enterprise.interview.entity.Interview;
import com.enterprise.interview.repository.InterviewRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InterviewControllerTest {

    private static final String SECRET = "testOnlyJwtSigningSecretKeyForUnitAndGatewayTests2026Minimum256BitsLong!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InterviewRepository interviewRepository;

    @BeforeEach
    void cleanDb() {
        interviewRepository.deleteAll();
    }

    private String mintToken(String email, String role, Long userId) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .setClaims(Map.of("role", role, "userId", userId))
                .setSubject(email)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(key)
                .compact();
    }

    @Test
    void fullCrudFeedbackCancelAndOwnershipFlow() throws Exception {
        String staffToken = mintToken("recruiter@company.com", "RECRUITER", 3L);
        String assignedInterviewerToken = mintToken("interviewer4@company.com", "INTERVIEWER", 4L);
        String otherInterviewerToken = mintToken("interviewer99@company.com", "INTERVIEWER", 99L);
        String candToken = mintToken("tester10@example.com", "CANDIDATE", 10L);
        String otherCandToken = mintToken("other@example.com", "CANDIDATE", 88L);

        Interview interview = new Interview(
                701L, 10L, "Interview Tester", 20L, "Java Dev",
                4L, "Senior Tech Lead", LocalDateTime.now().plusDays(1),
                45, "TECHNICAL", "https://meet.company.com/room-701", "SCHEDULED"
        );
        interview.setCandidateEmail("tester10@example.com");
        interview.setInterviewerEmail("interviewer4@company.com");

        // CREATE (201) & UNAUTHENTICATED/CANDIDATE SCHEDULE BLOCKED (401/403)
        mockMvc.perform(post("/api/interviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(interview)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/interviews")
                        .header("Authorization", "Bearer " + assignedInterviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(interview)))
                .andExpect(status().isForbidden());

        MvcResult created = mockMvc.perform(post("/api/interviews")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(interview)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // READ (200) + OWNERSHIP ENFORCEMENT
        mockMvc.perform(get("/api/interviews/" + id)
                        .header("Authorization", "Bearer " + assignedInterviewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationId").value(701));
        mockMvc.perform(get("/api/interviews/" + id)
                        .header("Authorization", "Bearer " + otherInterviewerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/interviews/" + id)
                        .header("Authorization", "Bearer " + otherCandToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/interviews")
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/interviews/application/701")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].applicationId").value(701));

        mockMvc.perform(get("/api/interviews/candidate/10")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].candidateId").value(10));

        mockMvc.perform(get("/api/interviews/interviewer/4")
                        .header("Authorization", "Bearer " + assignedInterviewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // CANCEL (200)
        mockMvc.perform(put("/api/interviews/" + id + "/cancel")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Rescheduling\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // UPDATE (200)
        interview.setMeetingLink("https://meet.company.com/updated-701");
        mockMvc.perform(put("/api/interviews/" + id)
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(interview)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meetingLink").value("https://meet.company.com/updated-701"));

        // UNASSIGNED INTERVIEWER FEEDBACK FORBIDDEN (403)
        mockMvc.perform(put("/api/interviews/" + id + "/feedback")
                        .header("Authorization", "Bearer " + otherInterviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"feedback\":\"Unauthorized evaluation\"}"))
                .andExpect(status().isForbidden());

        // INVALID FEEDBACK RATING (400)
        mockMvc.perform(put("/api/interviews/" + id + "/feedback")
                        .header("Authorization", "Bearer " + assignedInterviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":10,\"feedback\":\"Invalid rating\"}"))
                .andExpect(status().isBadRequest());

        // VALID FEEDBACK BY ASSIGNED INTERVIEWER (200)
        mockMvc.perform(put("/api/interviews/" + id + "/feedback")
                        .header("Authorization", "Bearer " + assignedInterviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"feedback\":\"Strong hire\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.rating").value(5));

        // DELETE (204)
        mockMvc.perform(delete("/api/interviews/" + id)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isNoContent());

        // MISSING (404)
        mockMvc.perform(get("/api/interviews/" + id)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void rescheduleAndOverlappingConflictReturnExpectedStatuses() throws Exception {
        String staffToken = mintToken("recruiter@company.com", "RECRUITER", 3L);
        LocalDateTime slot = LocalDateTime.now().plusDays(3).withHour(14).withMinute(0).withSecond(0).withNano(0);
        Interview first = new Interview(
                702L, 11L, "Alice", 21L, "Platform Dev",
                9L, "Tech Lead", slot,
                60, "TECHNICAL", "https://meet.company.com/702", "SCHEDULED"
        );
        first.setCandidateEmail("alice@example.com");

        MvcResult created = mockMvc.perform(post("/api/interviews")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(first)))
                .andExpect(status().isCreated())
                .andReturn();
        Long firstId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // Overlapping slot for same interviewer -> 409 Conflict
        Interview overlapping = new Interview(
                703L, 12L, "Bob", 21L, "Platform Dev",
                9L, "Tech Lead", slot.plusMinutes(30),
                45, "TECHNICAL", "https://meet.company.com/703", "SCHEDULED"
        );
        mockMvc.perform(post("/api/interviews")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(overlapping)))
                .andExpect(status().isConflict());

        // Back-to-back non-overlapping slot for same interviewer -> 201 Created
        Interview backToBack = new Interview(
                704L, 13L, "Carol", 21L, "Platform Dev",
                9L, "Tech Lead", slot.plusMinutes(60),
                45, "TECHNICAL", "https://meet.company.com/704", "SCHEDULED"
        );
        mockMvc.perform(post("/api/interviews")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(backToBack)))
                .andExpect(status().isCreated());

        // Valid Reschedule (200) -> RESCHEDULED, count = 1
        RescheduleInterviewRequest reschedule = new RescheduleInterviewRequest();
        reschedule.setScheduledTime(slot.plusHours(3));
        reschedule.setReason("Interviewer requested afternoon slot");

        mockMvc.perform(put("/api/interviews/" + firstId + "/reschedule")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reschedule)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESCHEDULED"))
                .andExpect(jsonPath("$.rescheduledCount").value(1));

        // Cancel and verify rescheduling cancelled interview fails with 400, while slot becomes re-bookable
        mockMvc.perform(put("/api/interviews/" + firstId + "/cancel")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Role closed\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/interviews/" + firstId + "/reschedule")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reschedule)))
                .andExpect(status().isBadRequest());

        Interview replacementBooking = new Interview(
                705L, 14L, "Dan", 21L, "Platform Dev",
                9L, "Tech Lead", slot,
                60, "TECHNICAL", "https://meet.company.com/705", "SCHEDULED"
        );
        mockMvc.perform(post("/api/interviews")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(replacementBooking)))
                .andExpect(status().isCreated());
    }
}
