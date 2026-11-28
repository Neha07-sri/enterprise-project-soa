package com.enterprise.pipeline.controller;

import com.enterprise.pipeline.dto.MoveStageRequest;
import com.enterprise.pipeline.entity.CandidatePipeline;
import com.enterprise.pipeline.entity.PipelineStage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PipelineControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullCrudStageTransitionAndValidationFlow() throws Exception {
        CandidatePipeline cp = new CandidatePipeline(
                901L, 50L, "Pipeline Tester", "pipeline.tester@example.com",
                "Java, Spring", 5, 60L, "Backend Engineer", PipelineStage.APPLIED, 3L, "Lead Recruiter"
        );

        // CREATE (201)
        MvcResult created = mockMvc.perform(post("/api/pipeline")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cp)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currentStage").value("APPLIED"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // READ KANBAN & ANALYTICS (200)
        mockMvc.perform(get("/api/pipeline/kanban"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.APPLIED").isArray());

        mockMvc.perform(get("/api/pipeline/analytics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCandidates").isNumber());

        // INVALID TRANSITION APPLIED -> HIRED without forceMove (400)
        MoveStageRequest invalidMove = new MoveStageRequest(PipelineStage.HIRED, 3L, "Recruiter", "Skipping stages");
        mockMvc.perform(post("/api/pipeline/" + id + "/move")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidMove)))
                .andExpect(status().isBadRequest());

        // VALID TRANSITION APPLIED -> SCREENING (200)
        MoveStageRequest validMove = new MoveStageRequest(PipelineStage.SCREENING, 3L, "Recruiter", "Passed screening");
        mockMvc.perform(post("/api/pipeline/" + id + "/move")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validMove)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStage").value("SCREENING"));

        // HISTORY (200)
        mockMvc.perform(get("/api/pipeline/" + id + "/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // UPDATE PUT (200)
        cp.setJobTitle("Lead Backend Engineer");
        mockMvc.perform(put("/api/pipeline/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobTitle").value("Lead Backend Engineer"));

        // DELETE (204)
        mockMvc.perform(delete("/api/pipeline/" + id))
                .andExpect(status().isNoContent());

        // MISSING (404)
        mockMvc.perform(get("/api/pipeline/" + id))
                .andExpect(status().isNotFound());
    }
}
