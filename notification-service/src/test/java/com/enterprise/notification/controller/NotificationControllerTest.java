package com.enterprise.notification.controller;

import com.enterprise.notification.entity.Notification;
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
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullCrudAndValidationFlow() throws Exception {
        Notification notification = new Notification(
                3L, "recruiter@company.com", "Test Alert", "Candidate progressed to interview.", "STAGE_CHANGE"
        );

        // CREATE (201)
        MvcResult created = mockMvc.perform(post("/api/notifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(notification)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Test Alert"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // READ ALL & BY ID (200)
        mockMvc.perform(get("/api/notifications").param("email", "recruiter@company.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(get("/api/notifications/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));

        // UPDATE PUT (200)
        notification.setTitle("Updated Alert");
        mockMvc.perform(put("/api/notifications/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(notification)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated Alert"));

        // MARK AS READ (200)
        mockMvc.perform(put("/api/notifications/" + id + "/read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        // DELETE (204)
        mockMvc.perform(delete("/api/notifications/" + id))
                .andExpect(status().isNoContent());

        // MISSING (404)
        mockMvc.perform(get("/api/notifications/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidPayloadReturns400() throws Exception {
        Notification invalid = new Notification(3L, "recruiter@company.com", "", "", "GENERAL");
        mockMvc.perform(post("/api/notifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
    }
}
