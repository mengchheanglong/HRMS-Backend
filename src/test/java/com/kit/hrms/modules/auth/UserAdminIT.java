package com.kit.hrms.modules.auth;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class UserAdminIT extends IntegrationTest {

    @Autowired
    private JsonMapper json;

    @Test
    @DisplayName("XR-HRMS-01 XR-HRMS-02 XR-HRMS-10 TECH_OPERATOR manages users, roles, employee links, and password resets")
    void userAndRoleLifecycle() throws Exception {
        // Non-operator refused with 403
        var hr = accounts.asRole("HR_OFFICER");
        mvc.perform(get("/api/v1/users").with(hr)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/roles").with(hr)).andExpect(status().isForbidden());

        var opAccount = accounts.create("TECH_OPERATOR");
        var op = accounts.as(opAccount);

        // List predefined roles
        mvc.perform(get("/api/v1/roles").with(op))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].code", hasItem("TECH_OPERATOR")));

        // Invalid role combination (HR_SETUP without HR_OFFICER) -> 422 ROLE_COMBINATION_INVALID
        mvc.perform(post("/api/v1/users").with(op)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"badcombo1","email":"badcombo1@test.example","roles":["HR_SETUP"]}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("ROLE_COMBINATION_INVALID"));

        // Create user linked to a new employee -> 201 with temporaryPassword and Cache-Control: no-store
        UUID empId = accounts.createEmployee();
        String uname = "acct_" + UUID.randomUUID().toString().substring(0, 8);
        MvcResult createRes = mvc.perform(post("/api/v1/users").with(op)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","email":"%s@test.example","employeeId":"%s","roles":["EMPLOYEE"]}
                                """.formatted(uname, uname, empId)))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.temporaryPassword").isNotEmpty())
                .andExpect(jsonPath("$.data.user.username").value(uname))
                .andReturn();

        JsonNode createdUser = json.readTree(createRes.getResponse().getContentAsString()).get("data").get("user");
        String userId = createdUser.get("id").asString();
        long version = createdUser.get("version").asLong();

        // Linking a second account to the same employee -> 409 EMPLOYEE_ALREADY_LINKED
        mvc.perform(post("/api/v1/users").with(op)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"dup_%s","email":"dup_%s@test.example","employeeId":"%s","roles":["EMPLOYEE"]}
                                """.formatted(uname, uname, empId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("EMPLOYEE_ALREADY_LINKED"));

        // Self-role change forbidden -> 403 SELF_ACTION_FORBIDDEN
        mvc.perform(put("/api/v1/users/" + opAccount.userId() + "/roles").with(op)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roles":["EMPLOYEE"]}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SELF_ACTION_FORBIDDEN"));

        // Update user details -> 200
        mvc.perform(put("/api/v1/users/" + userId).with(op)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","email":"updated_%s@test.example","employeeId":"%s","version":%d}
                                """.formatted(uname, uname, empId, version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("updated_" + uname + "@test.example"));

        // Update roles -> 200
        mvc.perform(put("/api/v1/users/" + userId + "/roles").with(op)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roles":["EMPLOYEE","HR_OFFICER","HR_SETUP"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles", hasItem("HR_SETUP")));

        // Reset password -> 200 with Cache-Control: no-store
        mvc.perform(post("/api/v1/users/" + userId + "/reset-password").with(op))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.temporaryPassword").isNotEmpty());

        // Deactivate and activate -> 200
        mvc.perform(post("/api/v1/users/" + userId + "/deactivate").with(op))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DEACTIVATED"));
        mvc.perform(post("/api/v1/users/" + userId + "/activate").with(op))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }
}
