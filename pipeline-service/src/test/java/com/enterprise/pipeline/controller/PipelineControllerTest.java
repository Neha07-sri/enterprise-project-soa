package com.enterprise.pipeline.controller;

import com.enterprise.pipeline.dto.MoveStageRequest;
import com.enterprise.pipeline.entity.CandidatePipeline;
import com.enterprise.pipeline.entity.PipelineStage;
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
class PipelineControllerTest {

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
    void fullCrudStageTransitionAndValidationFlow() throws Exception {
        String recruiterToken = mintToken("recruiter@company.com", "RECRUITER", 3L);
        String candidateToken = mintToken("cand@example.com", "CANDIDATE", 5L);

        CandidatePipeline cp = new CandidatePipeline(
                901L, 50L, "Pipeline Tester", "pipeline.tester@example.com",
                "Java, Spring", 5, 60L, "Backend Engineer", PipelineStage.APPLIED, 3L, "Lead Recruiter"
        );

        // CREATE (201)
        MvcResult created = mockMvc.perform(post("/api/pipeline")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cp)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currentStage").value("APPLIED"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // READ KANBAN & ANALYTICS & GLOBAL HISTORY (200), CANDIDATE FORBIDDEN (403)
        mockMvc.perform(get("/api/pipeline/kanban")
                        .header("Authorization", "Bearer " + candidateToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/pipeline/kanban")
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.APPLIED").isArray());

        mockMvc.perform(get("/api/pipeline/analytics")
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCandidates").isNumber());

        mockMvc.perform(get("/api/pipeline/history/all")
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // RECRUITER CANNOT APPROVE HIRED (403); INVALID TRANSITION WITHOUT FORCE MOVE FOR HR (400)
        MoveStageRequest recruiterHire = new MoveStageRequest(PipelineStage.HIRED, 3L, "Recruiter", "Approve hire");
        mockMvc.perform(post("/api/pipeline/" + id + "/move")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recruiterHire)))
                .andExpect(status().isForbidden());

        String hrToken = mintToken("hr@company.com", "HR_MANAGER", 2L);
        mockMvc.perform(post("/api/pipeline/" + id + "/move")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recruiterHire)))
                .andExpect(status().isBadRequest());

        // VALID TRANSITION APPLIED -> SCREENING (200)
        MoveStageRequest validMove = new MoveStageRequest(PipelineStage.SCREENING, 3L, "Recruiter", "Passed screening");
        mockMvc.perform(post("/api/pipeline/" + id + "/move")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validMove)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStage").value("SCREENING"));

        // HISTORY (200)
        mockMvc.perform(get("/api/pipeline/" + id + "/history")
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // UPDATE PUT (200)
        cp.setJobTitle("Lead Backend Engineer");
        mockMvc.perform(put("/api/pipeline/" + id)
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobTitle").value("Lead Backend Engineer"));

        // DELETE (204)
        mockMvc.perform(delete("/api/pipeline/" + id)
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isNoContent());

        // MISSING (404)
        mockMvc.perform(get("/api/pipeline/" + id)
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isNotFound());
    }
}
