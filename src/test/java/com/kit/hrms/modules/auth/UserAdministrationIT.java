package com.kit.hrms.modules.auth;

import static com.kit.hrms.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kit.hrms.modules.auth.service.AuthService;
import com.kit.hrms.support.IntegrationTest;
import com.kit.hrms.support.TestAccounts;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class UserAdministrationIT extends IntegrationTest {

    private static final String USERS = "/api/v1/users";
    private static final String ROLES = "/api/v1/roles";

    @Autowired
    private AuthService auth;

    @Test
    @DisplayName("AUTH-04 all account and role operations require their permissions")
    void access() throws Exception {
        UUID target = accounts.create("EMPLOYEE").userId();
        RequestPostProcessor employee = accounts.asRole("EMPLOYEE");
        String user = USERS + "/" + target;
        for (MockHttpServletRequestBuilder request : List.of(
                get(USERS), get(user), get(ROLES),
                json(post(USERS), createBody("forbidden", "forbidden@test.example", null)),
                json(put(user), updateBody("forbidden", "forbidden@test.example", null, 0)),
                json(put(user + "/roles"), "{\"roles\":[\"EMPLOYEE\"]}"),
                post(user + "/activate"), post(user + "/deactivate"), post(user + "/reset-password"))) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.with(employee)).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
        }
    }

    @Test
    @DisplayName("AUTH-02 create, list, filter and edit accounts with versions and unique links")
    void profileManagement() throws Exception {
        RequestPostProcessor admin = accounts.asRole("TECH_OPERATOR");
        UUID employee = accounts.createEmployee();
        String created = mvc.perform(json(post(USERS),
                        createBody("account-admin-test", "account-admin@test.example", employee)).with(admin))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.user.roles", hasItem("HR_OFFICER")))
                .andExpect(jsonPath("$.data.user.employee.id").value(employee.toString()))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(created, "$.data.user.id");
        assertThat(JsonPath.<String>read(created, "$.data.user.externalId")).startsWith("usr_");
        String temporaryPassword = JsonPath.read(created, "$.data.temporaryPassword");
        assertThat(temporaryPassword).hasSizeGreaterThanOrEqualTo(12);
        assertThat(auth.login("account-admin-test", temporaryPassword, "test").mustChangePassword()).isTrue();

        mvc.perform(get(USERS).param("q", "ACCOUNT-ADMIN").param("size", "1")
                        .param("status", "ACTIVE", "DEACTIVATED").param("role", "HR_OFFICER", "EMPLOYEE")
                        .param("sort", "lastLoginAt,desc", "username,asc").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(id))
                .andExpect(jsonPath("$.meta.totalElements").value(1))
                .andExpect(jsonPath("$.data[0].temporaryPassword").doesNotExist());
        mvc.perform(get(USERS).param("sort", "passwordHash,asc").with(admin)).andExpect(status().isBadRequest());
        mvc.perform(get(USERS).param("q", "a").with(admin)).andExpect(status().isUnprocessableContent());
        mvc.perform(get(USERS).param("q", "%_").with(admin))
                .andExpect(jsonPath("$.meta.totalElements").value(0));

        String url = USERS + "/" + id;
        String current = mvc.perform(get(url).with(admin)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int version = JsonPath.read(current, "$.data.version");
        mvc.perform(json(put(url), updateBody("account-renamed", "renamed@test.example", null, version)).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("account-renamed"))
                .andExpect(jsonPath("$.data.version").value(version + 1))
                .andExpect(jsonPath("$.data.roles", hasItem("HR_OFFICER")));
        mvc.perform(json(put(url), updateBody("account-stale", "stale@test.example", null, version)).with(admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("STALE_VERSION"));
        mvc.perform(json(put(url), updateBody("x", "renamed@test.example", null, version + 1)).with(admin))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(json(post(USERS), createBody("ACCOUNT-RENAMED", "other@test.example", null)).with(admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.fieldErrors[0].field").value("username"));
        mvc.perform(json(post(USERS), createBody("other-account", "RENAMED@test.example", null)).with(admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.fieldErrors[0].field").value("email"));
        UUID linked = accounts.create("EMPLOYEE").employeeId();
        mvc.perform(json(put(url), updateBody("account-renamed", "renamed@test.example", linked, version + 1)).with(admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("EMPLOYEE_ALREADY_LINKED"));
        mvc.perform(json(post(USERS), createBody("x", "wrong-email", null)).with(admin))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get(USERS + "/" + UUID.randomUUID()).with(admin)).andExpect(status().isNotFound());
        mvc.perform(json(put(url + "/roles"), "{\"roles\":[]}").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles").isEmpty());
    }

    @Test
    @DisplayName("AUTH-03 role replacement takes effect on the next request and enforces add-on and self-assignment rules")
    void roleManagement() throws Exception {
        var administrator = accounts.create("TECH_OPERATOR");
        RequestPostProcessor admin = accounts.as(administrator);
        String ownUrl = USERS + "/" + administrator.userId();
        String own = mvc.perform(get(ownUrl).with(admin)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int ownVersion = JsonPath.read(own, "$.data.version");
        mvc.perform(json(put(ownUrl), updateBody(administrator.username(),
                        administrator.username() + "@test.example", null, ownVersion)).with(admin))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("SELF_ACTION_FORBIDDEN"));
        var employee = accounts.create("EMPLOYEE");
        String employeeUrl = USERS + "/" + employee.userId();
        RequestPostProcessor employeeSession = accounts.as(employee);

        mvc.perform(get(ROLES).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == 'TECH_OPERATOR')].permissions[0]", hasItem("audit:read:technical")));
        mvc.perform(get(ROLES).with(employeeSession)).andExpect(status().isForbidden());
        mvc.perform(json(put(employeeUrl + "/roles"), "{\"roles\":[\"HR_SETUP\"]}").with(admin))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("ROLE_COMBINATION_INVALID"));
        mvc.perform(json(put(employeeUrl + "/roles"), "{\"roles\":[\"HR_OFFICER\",\"HR_SETUP\"]}").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles", hasItems("HR_OFFICER", "HR_SETUP")));
        mvc.perform(json(put(employeeUrl + "/roles"), "{\"roles\":[\"EMPLOYEE\",\"NO_ROLE\"]}").with(admin))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(json(put(employeeUrl + "/roles"), "{\"roles\":[\"EMPLOYEE\",\"TECH_OPERATOR\"]}").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles", hasItems("EMPLOYEE", "TECH_OPERATOR")));
        mvc.perform(get(ROLES).with(employeeSession)).andExpect(status().isOk());
        mvc.perform(json(put(USERS + "/" + administrator.userId() + "/roles"), "{\"roles\":[\"EMPLOYEE\"]}").with(admin))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("SELF_ACTION_FORBIDDEN"));
    }

    @Test
    @DisplayName("AUTH-05 deactivation and password reset revoke sessions immediately")
    void sessionRevocation() throws Exception {
        var administrator = accounts.create("TECH_OPERATOR");
        RequestPostProcessor admin = accounts.as(administrator);
        var employee = accounts.create("EMPLOYEE");
        RequestPostProcessor current = accounts.as(employee);
        String url = USERS + "/" + employee.userId();
        mvc.perform(post(USERS + "/" + administrator.userId() + "/deactivate").with(admin))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("SELF_ACTION_FORBIDDEN"));
        mvc.perform(post(url + "/deactivate").with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DEACTIVATED"));
        mvc.perform(get("/api/v1/auth/me").with(current)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_REVOKED"));
        mvc.perform(post(url + "/deactivate").with(admin)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE"));
        mvc.perform(post(url + "/activate").with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        mvc.perform(post(url + "/activate").with(admin)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE"));

        RequestPostProcessor active = TestAccounts.withToken(auth.login(employee.username(), PASSWORD, "test").accessToken());
        String reset = mvc.perform(post(url + "/reset-password").with(admin))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/auth/me").with(active)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_REVOKED"));
        String password = JsonPath.read(reset, "$.data.temporaryPassword");
        assertThat(auth.login(employee.username(), password, "test").mustChangePassword()).isTrue();
        assertThat(jdbc.sql("select action from audit_events where record_id = :id")
                .param("id", employee.userId()).query(String.class).list())
                .contains("auth.user-activated", "auth.user-deactivated", "auth.password-reset");
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String createBody(String username, String email, UUID employeeId) {
        return """
                {"username":"%s","email":"%s","employeeId":%s,"roles":["HR_OFFICER"]}
                """.formatted(username, email, nullableId(employeeId));
    }

    private static String updateBody(String username, String email, UUID employeeId, int version) {
        return """
                {"username":"%s","email":"%s","employeeId":%s,"version":%s}
                """.formatted(username, email, nullableId(employeeId), version);
    }

    private static String nullableId(UUID id) {
        return id == null ? "null" : "\"" + id + "\"";
    }
}
