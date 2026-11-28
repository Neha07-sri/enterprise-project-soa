package com.enterprise.interview.controller;

import com.enterprise.interview.entity.Interview;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InterviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullCrudFeedbackCancelAndValidationFlow() throws Exception {
        Interview interview = new Interview(
                701L, 10L, "Interview Tester", 20L, "Java Dev",
                4L, "Senior Tech Lead", LocalDateTime.now().plusDays(1),
                45, "TECHNICAL", "https://meet.company.com/room-701", "SCHEDULED"
        );

        // CREATE (201)
        MvcResult created = mockMvc.perform(post("/api/interviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(interview)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // READ (200)
        mockMvc.perform(get("/api/interviews/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationId").value(701));

        mockMvc.perform(get("/api/interviews/application/701"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].applicationId").value(701));

        mockMvc.perform(get("/api/interviews/candidate/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].candidateId").value(10));

        mockMvc.perform(get("/api/interviews/interviewer/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // CANCEL (200)
        mockMvc.perform(put("/api/interviews/" + id + "/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Rescheduling\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // UPDATE (200)
        interview.setMeetingLink("https://meet.company.com/updated-701");
        mockMvc.perform(put("/api/interviews/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(interview)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meetingLink").value("https://meet.company.com/updated-701"));

        // INVALID FEEDBACK RATING (400)
        mockMvc.perform(put("/api/interviews/" + id + "/feedback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":10,\"feedback\":\"Invalid rating\"}"))
                .andExpect(status().isBadRequest());

        // VALID FEEDBACK (200)
        mockMvc.perform(put("/api/interviews/" + id + "/feedback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"feedback\":\"Strong hire\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.rating").value(5));

        // DELETE (204)
        mockMvc.perform(delete("/api/interviews/" + id))
                .andExpect(status().isNoContent());

        // MISSING (404)
        mockMvc.perform(get("/api/interviews/" + id))
                .andExpect(status().isNotFound());
    }
}
