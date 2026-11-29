package com.enterprise.application.controller;

import com.enterprise.application.entity.Application;
import com.enterprise.application.exception.ServiceUnavailableException;
import com.enterprise.application.service.InterServiceClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApplicationControllerTest {

    private static final String SECRET = "testOnlyJwtSigningSecretKeyForUnitAndGatewayTests2026Minimum256BitsLong!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private InterServiceClient interServiceClient;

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
    void fullCrudDuplicateConflictAndServiceUnavailableFlow() throws Exception {
        String recruiterToken = mintToken("recruiter@company.com", "RECRUITER", 3L);
        String hrToken = mintToken("hr@company.com", "HR_MANAGER", 2L);
        String otherCandidateToken = mintToken("other@example.com", "CANDIDATE", 88L);

        when(interServiceClient.verifyCandidateExists(50L))
                .thenReturn(Map.of("fullName", "Test User", "email", "test.user@example.com"));
        when(interServiceClient.verifyJobExists(60L))
                .thenReturn(Map.of("title", "Staff Java Dev", "department", "Engineering"));

        Application app = new Application();
        app.setCandidateId(50L);
        app.setJobId(60L);
        app.setCoverLetter("Ready to contribute.");

        // CREATE (201)
        MvcResult created = mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(app)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.candidateName").value("Test User"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // DUPLICATE CONFLICT (409)
        mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(app)))
                .andExpect(status().isConflict());

        // READ (200) & CANDIDATE CROSS-ACCESS BLOCKED (403)
        mockMvc.perform(get("/api/applications/" + id)
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobTitle").value("Staff Java Dev"));

        mockMvc.perform(get("/api/applications/" + id)
                        .header("Authorization", "Bearer " + otherCandidateToken))
                .andExpect(status().isForbidden());

        // UPDATE PUT (200)
        app.setStatus("SHORTLISTED");
        app.setCoverLetter("Updated cover letter");
        mockMvc.perform(put("/api/applications/" + id)
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(app)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORTLISTED"));

        // PATCH ASSIGN (200)
        mockMvc.perform(patch("/api/applications/" + id + "/assign")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recruiterId\":3,\"recruiterName\":\"Lead Recruiter\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recruiterName").value("Lead Recruiter"));

        // RECRUITER CANNOT APPROVE HIRED (403), HR CAN APPROVE OFFER/HIRED (200)
        mockMvc.perform(patch("/api/applications/" + id + "/status")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"HIRED\"}"))
                .andExpect(status().isForbidden());

        // PATCH STATUS (200) + CANDIDATE NOTIFICATION
        mockMvc.perform(patch("/api/applications/" + id + "/status")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INTERVIEW\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INTERVIEW"));

        verify(interServiceClient).notifyCandidateStatusChange(
                50L, "test.user@example.com", "Test User", "Staff Java Dev", "INTERVIEW");

        // DELETE (204)
        mockMvc.perform(delete("/api/applications/" + id)
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isNoContent());

        // MISSING (404)
        mockMvc.perform(get("/api/applications/" + id)
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isNotFound());

        // SERVICE COMMUNICATION FAILURE (503)
        when(interServiceClient.verifyCandidateExists(anyLong()))
                .thenThrow(new ServiceUnavailableException("Candidate Service is currently unavailable."));
        Application app2 = new Application();
        app2.setCandidateId(51L);
        app2.setJobId(60L);
        mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(app2)))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void invalidPayloadAndUnauthenticatedReturnExpectedErrors() throws Exception {
        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isUnauthorized());

        String recruiterToken = mintToken("recruiter@company.com", "RECRUITER", 3L);
        mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":-1,\"jobId\":1}"))
                .andExpect(status().isBadRequest());
    }
}
