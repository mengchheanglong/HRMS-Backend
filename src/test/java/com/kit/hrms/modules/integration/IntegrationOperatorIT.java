package com.kit.hrms.modules.integration;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.modules.integration.config.IntegrationProperties;
import com.kit.hrms.modules.integration.config.IntegrationProperties.CredentialConfig;
import com.kit.hrms.modules.integration.entity.ServiceConsumer;
import com.kit.hrms.modules.integration.service.ServiceCredentialRegistry;
import com.kit.hrms.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

class IntegrationOperatorIT extends IntegrationTest {

    private static final String AMS_TOKEN = "op-test-ams-token";
    private static final String LMS_TOKEN = "op-test-lms-token";

    @Autowired
    private ServiceCredentialRegistry registry;

    @BeforeEach
    void setUp() {
        registry.resetTestOverrides();
        jdbc.sql("delete from integration_access_log").update();
        jdbc.sql("delete from integration_snapshots").update();

        Instant now = clock.instant();
        registry.registerForTest(new CredentialConfig(
                "svc-ams-op", ServiceConsumer.AMS, IntegrationProperties.DEFAULT_AUDIENCE, "kit-hrms-registry",
                Set.of("hrms.employee_statuses.read"),
                ServiceCredentialRegistry.sha256Hex(AMS_TOKEN),
                now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(30)), false));
        registry.registerForTest(new CredentialConfig(
                "svc-lms-op", ServiceConsumer.LMS, IntegrationProperties.DEFAULT_AUDIENCE, "kit-hrms-registry",
                Set.of("hrms.employee_statuses.read"),
                ServiceCredentialRegistry.sha256Hex(LMS_TOKEN),
                now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(30)), false));
    }

    @AfterEach
    void tearDown() {
        registry.resetTestOverrides();
    }

    @Test
    @DisplayName("IR-HRMS-11 operator endpoints enforce authentication and role permissions")
    void enforcesAccessControl() throws Exception {
        // Unauthenticated -> 401
        mvc.perform(get("/api/v1/integration/status")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/integration/access-log")).andExpect(status().isUnauthorized());

        // Service credential on operator endpoint -> 401
        mvc.perform(get("/api/v1/integration/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN))
                .andExpect(status().isUnauthorized());

        // EMPLOYEE has neither permission -> 403
        var employee = accounts.asRole("EMPLOYEE");
        mvc.perform(get("/api/v1/integration/status").with(employee)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/integration/access-log").with(employee)).andExpect(status().isForbidden());

        // HR_OFFICER can read status (200) but not access-log (403)
        var hr = accounts.asRole("HR_OFFICER");
        mvc.perform(get("/api/v1/integration/status").with(hr)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/integration/access-log").with(hr)).andExpect(status().isForbidden());

        // TECH_OPERATOR can read both (200)
        var techOp = accounts.asRole("TECH_OPERATOR");
        mvc.perform(get("/api/v1/integration/status").with(techOp)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/integration/access-log").with(techOp)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("IR-HRMS-11 status reports both AMS and LMS counts and lastSuccessfulReadAt, and access-log filters cleanly")
    void statusAndAccessLogFilters() throws Exception {
        var techOp = accounts.asRole("TECH_OPERATOR");

        // Before any requests, both AMS and LMS appear with 0 counts and null lastSuccessfulReadAt
        mvc.perform(get("/api/v1/integration/status").with(techOp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consumers", hasSize(2)))
                .andExpect(jsonPath("$.data.consumers[*].consumer", containsInAnyOrder("AMS", "LMS")))
                .andExpect(jsonPath("$.data.consumers[0].totalRequests").value(0))
                .andExpect(jsonPath("$.data.consumers[0].lastSuccessfulReadAt").doesNotExist());

        // Perform 1 successful AMS call and 1 failed AMS call (bad version)
        String okCorr = "op-corr-ok-" + UUID.randomUUID().toString().substring(0, 8);
        String failCorr = "op-corr-fail-" + UUID.randomUUID().toString().substring(0, 8);

        mvc.perform(get("/api/v1/hrms/employee-statuses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0")
                        .header("X-Correlation-ID", okCorr))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/hrms/employee-statuses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "2.0.0")
                        .header("X-Correlation-ID", failCorr))
                .andExpect(status().isConflict());

        // Status shows AMS: total=2, successful=1, failed=1, lastSuccessfulReadAt set; LMS: total=0
        mvc.perform(get("/api/v1/integration/status").with(techOp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consumers[0].consumer").value("AMS"))
                .andExpect(jsonPath("$.data.consumers[0].totalRequests").value(2))
                .andExpect(jsonPath("$.data.consumers[0].successfulRequests").value(1))
                .andExpect(jsonPath("$.data.consumers[0].failedRequests").value(1))
                .andExpect(jsonPath("$.data.consumers[0].lastSuccessfulReadAt").isNotEmpty())
                .andExpect(jsonPath("$.data.consumers[1].consumer").value("LMS"))
                .andExpect(jsonPath("$.data.consumers[1].totalRequests").value(0));

        // Access log filtered by correlationId
        mvc.perform(get("/api/v1/integration/access-log")
                        .param("correlationId", failCorr)
                        .with(techOp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].caller").value("svc-ams-op"))
                .andExpect(jsonPath("$.data[0].httpStatus").value(409))
                .andExpect(jsonPath("$.data[0].code").value("CONTRACT_VERSION_UNSUPPORTED"))
                .andExpect(jsonPath("$.meta.totalElements").value(1));

        // Access log filtered by httpStatus=200 and date range
        mvc.perform(get("/api/v1/integration/access-log")
                        .param("httpStatus", "200")
                        .param("from", "2026-12-23")
                        .param("to", "2026-12-23")
                        .param("sort", "occurredAt,asc")
                        .with(techOp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].correlationId").value(okCorr));

        // Unsupported sort field -> 400 MALFORMED_REQUEST
        mvc.perform(get("/api/v1/integration/access-log")
                        .param("sort", "caller,asc")
                        .with(techOp))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }
}
