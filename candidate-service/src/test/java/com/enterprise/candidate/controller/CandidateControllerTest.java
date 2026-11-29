package com.enterprise.candidate.controller;

import com.enterprise.candidate.entity.Candidate;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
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
import java.util.Date;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CandidateControllerTest {

    private static final String SECRET = "testOnlyJwtSigningSecretKeyForUnitAndGatewayTests2026Minimum256BitsLong!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    void fullCrudAndValidationFlow() throws Exception {
        String staffToken = mintToken("recruiter@company.com", "RECRUITER", 3L);
        Candidate c = new Candidate("CRUD Tester", "crud.tester@example.com", "+1 555-9999",
                "Hyderabad", "Backend Engineer", "Java, Spring Boot, MySQL", 4,
                "B.Tech", "https://example.com/r.pdf", "Experienced dev", "ACTIVE");

        // CREATE (201)
        MvcResult created = mockMvc.perform(post("/api/candidates")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(c)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("crud.tester@example.com"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // READ ALL + FILTER BY SKILLS (200)
        mockMvc.perform(get("/api/candidates")
                        .header("Authorization", "Bearer " + staffToken)
                        .param("skills", "MySQL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // READ BY ID (200)
        mockMvc.perform(get("/api/candidates/" + id)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("CRUD Tester"));

        // UPDATE (200)
        c.setTitle("Staff Engineer");
        mockMvc.perform(put("/api/candidates/" + id)
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(c)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Staff Engineer"));

        // PATCH STATUS (200)
        mockMvc.perform(patch("/api/candidates/" + id + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORTLISTED"));

        // CANDIDATE OWNERSHIP CHECKS: different candidate gets 403, owner gets 200
        String otherCandidateToken = mintToken("intruder@example.com", "CANDIDATE", 99L);
        String ownerToken = mintToken("crud.tester@example.com", "CANDIDATE", 55L);
        mockMvc.perform(get("/api/candidates/" + id)
                        .header("Authorization", "Bearer " + otherCandidateToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/candidates")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/candidates/" + id)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        // DELETE (204)
        mockMvc.perform(delete("/api/candidates/" + id)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isNoContent());

        // MISSING RECORD (404)
        mockMvc.perform(get("/api/candidates/" + id)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidIdPayloadAndUnauthenticatedReturnExpectedErrors() throws Exception {
        mockMvc.perform(get("/api/candidates"))
                .andExpect(status().isUnauthorized());

        String staffToken = mintToken("recruiter@company.com", "RECRUITER", 3L);
        mockMvc.perform(get("/api/candidates/-1")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isBadRequest());

        Candidate invalid = new Candidate("", "bad-email", null, null, null, null, -2, null, null, null, null);
        mockMvc.perform(post("/api/candidates")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
    }
}
