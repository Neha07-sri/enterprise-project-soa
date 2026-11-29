package com.enterprise.job.controller;

import com.enterprise.job.entity.Job;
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
class JobControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullCrudAndValidationFlow() throws Exception {
        Job job = new Job("Cloud Architect", "Platform", "Java, Kubernetes, MySQL",
                "Senior", "Remote", "FULL_TIME", "$160k", "Lead cloud", "5+ yrs", "OPEN", 1L);

        // CREATE (201)
        MvcResult created = mockMvc.perform(post("/api/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(job)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Cloud Architect"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // READ (200)
        mockMvc.perform(get("/api/jobs").param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(get("/api/jobs/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.department").value("Platform"));

        // UPDATE (200)
        job.setTitle("Principal Cloud Architect");
        mockMvc.perform(put("/api/jobs/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(job)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Principal Cloud Architect"));

        // PATCH STATUS (200)
        mockMvc.perform(patch("/api/jobs/" + id + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        // DELETE (204)
        mockMvc.perform(delete("/api/jobs/" + id))
                .andExpect(status().isNoContent());

        // MISSING (404)
        mockMvc.perform(get("/api/jobs/" + id))
                .andExpect(status().isNotFound());

        // INSTANCE INFO FOR LOAD BALANCER VERIFICATION (200)
        mockMvc.perform(get("/api/jobs/instance-info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.service").value("JOB-SERVICE"))
                .andExpect(jsonPath("$.port").isNotEmpty());
    }

    @Test
    void invalidPayloadAndIdReturn400() throws Exception {
        mockMvc.perform(get("/api/jobs/0"))
                .andExpect(status().isBadRequest());

        Job invalid = new Job("", "", null, null, null, null, null, null, null, null, null);
        mockMvc.perform(post("/api/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
    }
}
