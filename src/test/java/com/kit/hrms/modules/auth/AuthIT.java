package com.kit.hrms.modules.auth;

import static com.kit.hrms.support.TestAccounts.PASSWORD;
import static com.kit.hrms.support.TestAccounts.withToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.support.IntegrationTest;
import com.kit.hrms.support.TestAccounts.Account;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class AuthIT extends IntegrationTest {

    private static final String ORIGIN = "http://localhost:4200";
    private static final AtomicInteger ADDRESS = new AtomicInteger();

    @Autowired
    private UserAccounts userAccounts;

    @Test
    @DisplayName("AUTH-01 sign in, refresh and sign out; the old refresh token then fails")
    void fullSession() throws Exception {
        MockHttpServletResponse login = login(accounts.create("HR_OFFICER").username(), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").value(900))
                .andReturn().getResponse();
        assertThat(login.getHeader(HttpHeaders.SET_COOKIE)).contains("HttpOnly", "SameSite=Strict",
                "Path=/api/v1/auth");
        assertThat(login.getContentAsString()).doesNotContain(cookie(login).getValue());

        MockHttpServletResponse refreshed = mvc.perform(refresh(cookie(login))).andExpect(status().isOk())
                .andReturn().getResponse();
        assertThat(cookie(refreshed).getValue()).isNotEqualTo(cookie(login).getValue());

        mvc.perform(post("/api/v1/auth/logout").cookie(cookie(refreshed)).header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isNoContent());
        mvc.perform(refresh(cookie(refreshed))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_REVOKED"));
        mvc.perform(get("/api/v1/auth/me").with(withToken(token(refreshed)))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_REVOKED"));
    }

    @Test
    @DisplayName("AUTH-01 an unknown user and a wrong password look the same")
    void sameFailure() throws Exception {
        String wrongPassword = login(accounts.create("EMPLOYEE").username(), "wrong")
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String unknownUser = login("nobody", "wrong").andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(wrongPassword, "$.error.code")).isEqualTo("INVALID_CREDENTIALS")
                .isEqualTo(JsonPath.read(unknownUser, "$.error.code"));
        assertThat(JsonPath.<String>read(wrongPassword, "$.error.message"))
                .isEqualTo(JsonPath.read(unknownUser, "$.error.message"));
    }

    @Test
    @DisplayName("AUTH-01 five failures lock the account for 15 minutes")
    void lockout() throws Exception {
        String username = accounts.create("EMPLOYEE").username();
        for (int i = 0; i < 5; i++) {
            login(username, "wrong").andExpect(status().isUnauthorized());
        }
        login(username, PASSWORD).andExpect(status().isUnauthorized());
        clock.advance(Duration.ofMinutes(15));
        login(username, PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("AUTH-01 the eleventh sign-in within a minute from one address is refused")
    void rateLimit() throws Exception {
        for (int i = 0; i < 10; i++) {
            login("nobody", "wrong", "198.51.100.1").andExpect(status().isUnauthorized());
        }
        login("nobody", "wrong", "198.51.100.1").andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "60"))
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
    }

    @Test
    @DisplayName("AUTH-01 a second tab may use the previous token for 10 seconds; later reuse ends the session")
    void tokenReuse() throws Exception {
        MockHttpServletResponse login = login(accounts.create("EMPLOYEE").username(), PASSWORD)
                .andReturn().getResponse();
        Cookie next = cookie(mvc.perform(refresh(cookie(login))).andReturn().getResponse());

        clock.advance(Duration.ofSeconds(5));
        mvc.perform(refresh(cookie(login))).andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        clock.advance(Duration.ofSeconds(6));
        mvc.perform(refresh(cookie(login))).andExpect(status().isUnauthorized());
        mvc.perform(refresh(next)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_REVOKED"));
    }

    @Test
    @DisplayName("AUTH-01 refresh is refused from another origin")
    void crossSiteRefresh() throws Exception {
        MockHttpServletResponse login = login(accounts.create("EMPLOYEE").username(), PASSWORD)
                .andReturn().getResponse();
        mvc.perform(refresh(cookie(login)).with(request -> {
            request.removeHeader(HttpHeaders.ORIGIN);
            request.addHeader(HttpHeaders.ORIGIN, "https://evil.example");
            return request;
        })).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/refresh").cookie(cookie(login))).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("AUTH-01 an access token expires after 15 minutes")
    void expiredToken() throws Exception {
        String token = token(login(accounts.create("EMPLOYEE").username(), PASSWORD).andReturn().getResponse());
        clock.advance(Duration.ofMinutes(14));
        mvc.perform(get("/api/v1/auth/me").with(withToken(token))).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(1).plusSeconds(1));
        mvc.perform(get("/api/v1/auth/me").with(withToken(token))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("XR-HRMS-01 a session ends 30 minutes after the last activity")
    void inactivity() throws Exception {
        MockHttpServletResponse active = login(accounts.create("EMPLOYEE").username(), PASSWORD)
                .andReturn().getResponse();
        clock.advance(Duration.ofMinutes(14));
        mvc.perform(get("/api/v1/probe/me").with(withToken(token(active)))).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(29));
        MockHttpServletResponse refreshed = mvc.perform(refresh(cookie(active))).andExpect(status().isOk())
                .andReturn().getResponse();

        // The refresh itself was no activity.
        clock.advance(Duration.ofMinutes(1));
        mvc.perform(get("/api/v1/probe/me").with(withToken(token(refreshed)))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_REVOKED"));
        mvc.perform(refresh(cookie(refreshed))).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("XR-HRMS-01 polling the unread count for 31 minutes does not keep a session alive")
    void pollingIsNoActivity() throws Exception {
        MockHttpServletResponse session = login(accounts.create("EMPLOYEE").username(), PASSWORD)
                .andReturn().getResponse();
        for (int minute = 1; minute < 30; minute++) {
            clock.advance(Duration.ofMinutes(1));
            if (minute % 14 == 0) {
                session = mvc.perform(refresh(cookie(session))).andExpect(status().isOk()).andReturn().getResponse();
            }
            // The notification module does not exist yet: past the filter, the path is unknown.
            mvc.perform(get("/api/v1/me/notifications/unread-count").with(withToken(token(session))))
                    .andExpect(status().is(not(401)));
        }
        clock.advance(Duration.ofMinutes(2));
        mvc.perform(refresh(cookie(session))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_REVOKED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"INACTIVE", "SEPARATED"})
    @DisplayName("XR-HRMS-03 an employee who is not active is refused at once, whatever roles they hold")
    void employmentNotActive(String employeeStatus) throws Exception {
        Account account = accounts.create("HR_OFFICER");
        String token = token(login(account.username(), PASSWORD).andReturn().getResponse());
        mvc.perform(get("/api/v1/auth/me").with(withToken(token)))
                .andExpect(jsonPath("$.data.employmentActive").value(true))
                .andExpect(jsonPath("$.data.employee.id").value(account.employeeId().toString()));

        accounts.setStatus(account.employeeId(), employeeStatus);
        mvc.perform(get("/api/v1/probe/me").with(withToken(token))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("EMPLOYMENT_NOT_ACTIVE"));
        mvc.perform(changePassword(PASSWORD, "Another-Password-1").with(withToken(token)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auth/me").with(withToken(token))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employmentActive").value(false))
                .andExpect(jsonPath("$.data.employee").value(nullValue()))
                .andExpect(jsonPath("$.data.displayName").value(account.username()));

        accounts.setStatus(account.employeeId(), "ACTIVE");
        mvc.perform(get("/api/v1/probe/me").with(withToken(token))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("AUTH-02 a temporary password must be changed first, and other sessions end")
    void temporaryPassword() throws Exception {
        Account account = accounts.create("HR_OFFICER");
        String other = token(login(account.username(), PASSWORD).andReturn().getResponse());
        jdbc.sql("update users set must_change_password = true where id = :id").param("id", account.userId()).update();
        String token = token(login(account.username(), PASSWORD)
                .andExpect(jsonPath("$.data.mustChangePassword").value(true)).andReturn().getResponse());

        mvc.perform(get("/api/v1/probe/me").with(withToken(token))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PASSWORD_CHANGE_REQUIRED"));
        mvc.perform(changePassword(PASSWORD, "short").with(withToken(token)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("newPassword"));
        mvc.perform(changePassword(PASSWORD, "Another-Password-1").with(withToken(token)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/probe/me").with(withToken(token))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/me").with(withToken(other))).andExpect(status().isUnauthorized());
        login(account.username(), "Another-Password-1").andExpect(status().isOk());
    }

    @Test
    @DisplayName("AUTH-03 a new role applies on the next request, without a new sign-in")
    void roleChange() throws Exception {
        Account account = accounts.create("HR_OFFICER");
        String token = token(login(account.username(), PASSWORD).andReturn().getResponse());
        mvc.perform(get("/api/v1/auth/me").with(withToken(token)))
                .andExpect(jsonPath("$.data.roles", hasItems("EMPLOYEE", "HR_OFFICER")))
                .andExpect(jsonPath("$.data.permissions", hasItem("employee:write")))
                .andExpect(jsonPath("$.data.permissions", not(hasItem("payroll:manage"))));
        accounts.addRole(account.userId(), "PAYROLL_OFFICER");
        mvc.perform(get("/api/v1/auth/me").with(withToken(token)))
                .andExpect(jsonPath("$.data.permissions", hasItem("payroll:manage")));
    }

    @Test
    @DisplayName("AUTH-05 a valid access token is refused as soon as the account is deactivated")
    void deactivation() throws Exception {
        Account account = accounts.create("EMPLOYEE");
        MockHttpServletResponse login = login(account.username(), PASSWORD).andReturn().getResponse();
        assertThat(userAccounts.hasRole(account.employeeId(), "EMPLOYEE")).isTrue();
        userAccounts.deactivateByEmployeeId(account.employeeId(), "TEST");
        assertThat(userAccounts.hasRole(account.employeeId(), "EMPLOYEE")).isFalse();
        mvc.perform(get("/api/v1/auth/me").with(withToken(token(login)))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_REVOKED"));
        mvc.perform(refresh(cookie(login))).andExpect(status().isUnauthorized());
        login(account.username(), PASSWORD).andExpect(status().isUnauthorized());
    }

    /** Each call comes from its own address, so that the rate limit does not affect other tests. */
    private ResultActions login(String username, String password) throws Exception {
        int number = ADDRESS.incrementAndGet();
        return login(username, password, "10.0." + number / 250 + "." + (number % 250 + 1));
    }

    private ResultActions login(String username, String password, String address) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password))
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                }));
    }

    private static MockHttpServletRequestBuilder refresh(Cookie cookie) {
        return post("/api/v1/auth/refresh").cookie(cookie).header(HttpHeaders.ORIGIN, ORIGIN);
    }

    private static MockHttpServletRequestBuilder changePassword(String current, String next) {
        return post("/api/v1/auth/change-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next));
    }

    private static Cookie cookie(MockHttpServletResponse response) {
        return response.getCookie("hrms_refresh");
    }

    private static String token(MockHttpServletResponse response) throws Exception {
        return JsonPath.read(response.getContentAsString(), "$.data.accessToken");
    }
}
