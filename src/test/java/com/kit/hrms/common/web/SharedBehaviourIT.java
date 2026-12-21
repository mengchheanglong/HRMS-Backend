package com.kit.hrms.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.support.IntegrationTest;
import com.kit.hrms.support.TestAccounts;
import com.kit.hrms.support.TestAccounts.Account;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class SharedBehaviourIT extends IntegrationTest {

    @Test
    @DisplayName("NFR-02 no token returns 401, and a missing permission returns 403")
    void permissions() throws Exception {
        mvc.perform(get("/api/v1/probe/payroll")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.error.requestId").isNotEmpty())
                .andExpect(jsonPath("$.error.fieldErrors").isEmpty());
        mvc.perform(get("/api/v1/probe/payroll").with(TestAccounts.withToken("not-a-token")))
                .andExpect(status().isUnauthorized());
        for (String role : new String[] {"SYSTEM_ADMIN", "HR_ADMIN", "DEPARTMENT_MANAGER", "MANAGEMENT", "EMPLOYEE"}) {
            mvc.perform(get("/api/v1/probe/payroll").with(accounts.asRole(role))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
        }
        mvc.perform(get("/api/v1/probe/payroll").with(accounts.asRole("PAYROLL_OFFICER"))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("AUTH-04 a manager reaches only current staff of a managed department")
    void departmentScope() throws Exception {
        Account manager = accounts.create("DEPARTMENT_MANAGER");
        UUID managed = accounts.createDepartment(manager.employeeId());
        UUID other = accounts.createDepartment(null);
        LocalDate start = LocalDate.of(2026, 1, 5);
        UUID inside = accounts.createEmployee();
        accounts.assign(inside, managed, start, null);
        UUID outside = accounts.createEmployee();
        accounts.assign(outside, other, start, null);
        UUID left = accounts.createEmployee();
        accounts.assign(left, managed, start, LocalDate.of(2027, 1, 14));

        mvc.perform(get("/api/v1/probe/employees/" + inside).with(accounts.as(manager))).andExpect(status().isOk());
        for (UUID id : new UUID[] {outside, left, UUID.randomUUID()}) {
            mvc.perform(get("/api/v1/probe/employees/" + id).with(accounts.as(manager)))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        }
        mvc.perform(get("/api/v1/probe/employees/" + outside).with(accounts.asRole("HR_ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("ADM-02 a decision is audited without pay amounts, and nobody decides for themselves")
    void selfActionAndAudit() throws Exception {
        Account hr = accounts.create("HR_ADMIN");
        mvc.perform(post("/api/v1/probe/employees/" + hr.employeeId() + "/approve").with(accounts.as(hr)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SELF_ACTION_FORBIDDEN"));

        UUID employeeId = accounts.createEmployee();
        mvc.perform(post("/api/v1/probe/employees/" + employeeId + "/approve").with(accounts.as(hr)))
                .andExpect(status().isOk());
        var event = jdbc.sql("""
                select actor_user_id, actor_name, before::text as before, after::text as after, request_id
                from audit_events where record_id = :id
                """).param("id", employeeId).query().singleRow();
        assertThat(event).containsEntry("actor_user_id", hr.userId()).containsEntry("actor_name", hr.username());
        assertThat(event.get("request_id")).isNotNull();
        assertThat(event.get("before") + "" + event.get("after")).contains("amount").doesNotContain("100", "200");
    }

    @Test
    @DisplayName("NFR-05 money is a string in JSON and keeps its decimals")
    void money() throws Exception {
        var user = accounts.create("EMPLOYEE");
        mvc.perform(json("{\"amount\":\"9999999999.10\",\"currency\":\"USD\"}").with(accounts.as(user)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.amount").value("9999999999.10"));
        mvc.perform(json("{\"amount\":\"1\",\"currency\":\"USD\",\"extra\":1}").with(accounts.as(user)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
        mvc.perform(json("{\"amount\":\"1\",\"currency\":\"EUR\"}").with(accounts.as(user)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Unknown paths, wrong methods and accounts without an employee use the standard error")
    void otherErrors() throws Exception {
        Account user = accounts.create("EMPLOYEE");
        mvc.perform(get("/api/v1/nothing-here").with(accounts.as(user))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        mvc.perform(post("/api/v1/probe/me").with(accounts.as(user))).andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
        jdbc.sql("update users set employee_id = null where id = :id").param("id", user.userId()).update();
        mvc.perform(get("/api/v1/probe/me").with(accounts.as(user))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("NO_EMPLOYEE_PROFILE"));
    }

    @Test
    @DisplayName("Health is public, and API documentation is off outside dev and staging")
    void publicEndpoints() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(String body) {
        return post("/api/v1/probe/money").contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
