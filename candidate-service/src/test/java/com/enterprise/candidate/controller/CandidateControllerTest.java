package com.enterprise.candidate.controller;

import com.enterprise.candidate.entity.Candidate;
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
class CandidateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullCrudAndValidationFlow() throws Exception {
        Candidate c = new Candidate("CRUD Tester", "crud.tester@example.com", "+1 555-9999",
                "Hyderabad", "Backend Engineer", "Java, Spring Boot, MySQL", 4,
                "B.Tech", "https://example.com/r.pdf", "Experienced dev", "ACTIVE");

        // CREATE (201)
        MvcResult created = mockMvc.perform(post("/api/candidates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(c)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("crud.tester@example.com"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // READ ALL + FILTER BY SKILLS (200)
        mockMvc.perform(get("/api/candidates").param("skills", "MySQL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // READ BY ID (200)
        mockMvc.perform(get("/api/candidates/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("CRUD Tester"));

        // UPDATE (200)
        c.setTitle("Staff Engineer");
        mockMvc.perform(put("/api/candidates/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(c)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Staff Engineer"));

        // PATCH STATUS (200)
        mockMvc.perform(patch("/api/candidates/" + id + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORTLISTED"));

        // DELETE (204)
        mockMvc.perform(delete("/api/candidates/" + id))
                .andExpect(status().isNoContent());

        // MISSING RECORD (404)
        mockMvc.perform(get("/api/candidates/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidIdAndPayloadReturn400() throws Exception {
        mockMvc.perform(get("/api/candidates/-1"))
                .andExpect(status().isBadRequest());

        Candidate invalid = new Candidate("", "bad-email", null, null, null, null, -2, null, null, null, null);
        mockMvc.perform(post("/api/candidates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
    }
}
