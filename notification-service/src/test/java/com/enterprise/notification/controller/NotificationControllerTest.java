package com.enterprise.notification.controller;

import com.enterprise.notification.dto.StatusNotificationRequest;
import com.enterprise.notification.entity.Notification;
import com.enterprise.notification.repository.NotificationRepository;
import com.enterprise.notification.security.NotificationAuthFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationRepository notificationRepository;

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${internal.service.key}")
    private String internalServiceKey;

    private String recruiterToken;
    private String candidateAToken;
    private String candidateBToken;

    @BeforeEach
    void setUpTokens() {
        notificationRepository.deleteAll();
        recruiterToken = mintToken(3L, "recruiter@company.com", "RECRUITER");
        candidateAToken = mintToken(101L, "candidate.a@test.com", "CANDIDATE");
        candidateBToken = mintToken(102L, "candidate.b@test.com", "CANDIDATE");
    }

    private String mintToken(Long userId, String email, String role) {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .setClaims(Map.of("userId", userId, "role", role))
                .setSubject(email)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 300_000))
                .signWith(key)
                .compact();
    }

    @Test
    void fullCrudAndValidationFlowForStaff() throws Exception {
        Notification notification = new Notification(
                3L, "recruiter@company.com", "Test Alert", "Candidate progressed to interview.", "STAGE_CHANGE"
        );

        // CREATE (201)
        MvcResult created = mockMvc.perform(post("/api/notifications")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(notification)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Test Alert"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // READ ALL & BY ID (200)
        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .param("email", "recruiter@company.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id));

        mockMvc.perform(get("/api/notifications/" + id)
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));

        // UPDATE PUT (200)
        notification.setTitle("Updated Alert");
        mockMvc.perform(put("/api/notifications/" + id)
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(notification)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated Alert"));

        // MARK AS READ (200)
        mockMvc.perform(put("/api/notifications/" + id + "/read")
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        // DELETE (204)
        mockMvc.perform(delete("/api/notifications/" + id)
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isNoContent());

        // MISSING (404)
        mockMvc.perform(get("/api/notifications/" + id)
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidPayloadReturns400() throws Exception {
        Notification invalid = new Notification(3L, "recruiter@company.com", "", "", "GENERAL");
        mockMvc.perform(post("/api/notifications")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedAndHeaderSpoofingRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/notifications")
                        .header("X-User-Email", "admin@company.com")
                        .header("X-User-Roles", "ADMIN"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void candidateOwnershipChecksPreventCrossCandidateAccessAndMutation() throws Exception {
        Notification notifA = notificationRepository.save(new Notification(
                101L, "candidate.a@test.com", "Alert For A", "Interview scheduled for Candidate A.", "INTERVIEW_SCHEDULED"));
        Notification notifB = notificationRepository.save(new Notification(
                102L, "candidate.b@test.com", "Secret Alert For B", "Offer details for Candidate B.", "APPLICATION_STATUS_UPDATED"));

        // Candidate A sees only their own notification
        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + candidateAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].recipientEmail", hasItem("candidate.a@test.com")))
                .andExpect(jsonPath("$[*].recipientEmail", not(hasItem("candidate.b@test.com"))));

        // Candidate A attempting to tamper with ?email= or ?userId= is rejected (403)
        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + candidateAToken)
                        .param("email", "candidate.b@test.com"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + candidateAToken)
                        .param("userId", "102"))
                .andExpect(status().isForbidden());

        // Candidate A attempting to read or mark Candidate B's notification by ID is rejected (403)
        mockMvc.perform(get("/api/notifications/" + notifB.getId())
                        .header("Authorization", "Bearer " + candidateAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/notifications/" + notifB.getId() + "/read")
                        .header("Authorization", "Bearer " + candidateAToken))
                .andExpect(status().isForbidden());

        // Candidate A can read and mark their own notification as read (200)
        mockMvc.perform(get("/api/notifications/" + notifA.getId())
                        .header("Authorization", "Bearer " + candidateAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Alert For A"));

        mockMvc.perform(put("/api/notifications/" + notifA.getId() + "/read")
                        .header("Authorization", "Bearer " + candidateAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        // Candidate cannot create, edit, or delete notifications (403)
        mockMvc.perform(post("/api/notifications")
                        .header("Authorization", "Bearer " + candidateAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(notifA)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/notifications/" + notifA.getId())
                        .header("Authorization", "Bearer " + candidateAToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalServiceCanDispatchStatusNotificationGracefullyWithoutSmtp() throws Exception {
        StatusNotificationRequest req = new StatusNotificationRequest();
        req.setRecipientId(101L);
        req.setRecipientEmail("candidate.a@test.com");
        req.setRecipientName("Candidate A");
        req.setTitle("Interview Scheduled");
        req.setMessage("Your Technical Round has been scheduled.");
        req.setEventType("INTERVIEW_SCHEDULED");
        req.setStatusBadge("SCHEDULED");

        mockMvc.perform(post("/api/notifications/status")
                        .header(NotificationAuthFilter.INTERNAL_SERVICE_HEADER, internalServiceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.notification.recipientEmail").value("candidate.a@test.com"))
                .andExpect(jsonPath("$.emailSent").value(false));

        // Candidate token cannot invoke internal status notification dispatch (403)
        mockMvc.perform(post("/api/notifications/status")
                        .header("Authorization", "Bearer " + candidateAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }
}
