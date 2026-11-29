package com.enterprise.auth.controller;

import com.enterprise.auth.dto.LoginRequest;
import com.enterprise.auth.dto.RegisterRequest;
import com.enterprise.auth.dto.UpdateUserRequest;
import com.enterprise.auth.entity.Role;
import com.fasterxml.jackson.databind.JsonNode;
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
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    void registerLoginValidateAndUserCrudFlow() throws Exception {
        String uniqueEmail = "junit.user." + System.nanoTime() + "@company.com";
        RegisterRequest reg = new RegisterRequest("JUnit User", uniqueEmail, "password123", Role.RECRUITER, "Engineering");

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(uniqueEmail))
                .andReturn();

        Long createdId = objectMapper.readTree(regResult.getResponse().getContentAsString())
                .get("user").get("id").asLong();

        // Duplicate email returns 409
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isConflict());

        // Invalid login returns 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(uniqueEmail, "wrongpass"))))
                .andExpect(status().isUnauthorized());

        // Validate token
        String userToken = loginAndGetToken(uniqueEmail, "password123");
        mockMvc.perform(get("/api/auth/validate").param("token", userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        // Unauthenticated users list returns 401
        mockMvc.perform(get("/api/auth/users"))
                .andExpect(status().isUnauthorized());

        // Recruiter role accessing /api/auth/users returns 403
        mockMvc.perform(get("/api/auth/users")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        // Admin role can list, update, and delete user
        String adminToken = loginAndGetToken("admin@company.com", "password123");
        mockMvc.perform(get("/api/auth/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        UpdateUserRequest update = new UpdateUserRequest("JUnit User Updated", Role.HR_MANAGER, "HR", null);
        mockMvc.perform(put("/api/auth/users/" + createdId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("JUnit User Updated"))
                .andExpect(jsonPath("$.role").value("HR_MANAGER"));

        mockMvc.perform(delete("/api/auth/users/" + createdId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/users/" + createdId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminDeactivatePreventsLoginAndHrCannotMutateUsersWhileRecruiterReadsInterviewers() throws Exception {
        String uniqueEmail = "toggle.user." + System.nanoTime() + "@company.com";
        RegisterRequest reg = new RegisterRequest("Toggle User", uniqueEmail, "password123", Role.INTERVIEWER, "Engineering");
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andReturn();
        Long userId = objectMapper.readTree(regResult.getResponse().getContentAsString()).get("user").get("id").asLong();

        String adminToken = loginAndGetToken("admin@company.com", "password123");
        String hrToken = loginAndGetToken("hr@company.com", "password123");
        String recruiterToken = loginAndGetToken("recruiter@company.com", "password123");

        // Recruiter can list interviewers for scheduling
        mockMvc.perform(get("/api/auth/users/interviewers")
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // HR Manager can read users list, but cannot deactivate/mutate users
        mockMvc.perform(get("/api/auth/users")
                        .header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/auth/users/" + userId + "/status")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isForbidden());

        // Admin deactivates user -> login rejected with 403
        mockMvc.perform(patch("/api/auth/users/" + userId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(uniqueEmail, "password123"))))
                .andExpect(status().isForbidden());

        // Reactivate -> login succeeds
        mockMvc.perform(patch("/api/auth/users/" + userId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(uniqueEmail, "password123"))))
                .andExpect(status().isOk());
    }

    @Test
    void invalidRegistrationPayloadReturns400() throws Exception {
        RegisterRequest invalid = new RegisterRequest("", "not-an-email", "123", Role.CANDIDATE, "Eng");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unsupportedHttpMethodOnLoginReturns405() throws Exception {
        mockMvc.perform(get("/api/auth/login"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }
}
