package com.kit.hrms.modules.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.modules.integration.config.IntegrationProperties;
import com.kit.hrms.modules.integration.config.IntegrationProperties.CredentialConfig;
import com.kit.hrms.modules.integration.entity.ServiceConsumer;
import com.kit.hrms.modules.integration.service.ServiceCredentialRegistry;
import com.kit.hrms.modules.integration.service.SnapshotStore;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ServiceApiStatusesIT extends IntegrationTest {

    private static final String ENDPOINT = "/api/v1/hrms/employee-statuses";
    private static final String AMS_TOKEN = "ams-test-opaque-token-0001";
    private static final String LMS_TOKEN = "lms-test-opaque-token-0001";
    private static final String EXPIRED_TOKEN = "expired-opaque-token-0001";
    private static final String REVOKED_TOKEN = "revoked-opaque-token-0001";
    private static final String WRONG_AUD_TOKEN = "wrong-aud-opaque-token-0001";
    private static final String NO_SCOPE_TOKEN = "no-scope-opaque-token-0001";

    @Autowired
    private ServiceCredentialRegistry registry;

    @Autowired
    private SnapshotStore snapshotStore;

    @Autowired
    private JsonMapper json;

    @BeforeEach
    void setUpCredentials() {
        registry.resetTestOverrides();
        jdbc.sql("delete from integration_snapshots").update();

        Instant now = clock.instant();
        registry.registerForTest(new CredentialConfig(
                "svc-ams", ServiceConsumer.AMS, IntegrationProperties.DEFAULT_AUDIENCE, "kit-hrms-registry",
                Set.of("hrms.units.read", "hrms.employees.read", "hrms.employee_statuses.read", "hrms.availability.read"),
                ServiceCredentialRegistry.sha256Hex(AMS_TOKEN),
                now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(30)), false));

        // Even if LMS holds other scopes by mistake, Rule 5 restricts LMS to employee-statuses only.
        registry.registerForTest(new CredentialConfig(
                "svc-lms", ServiceConsumer.LMS, IntegrationProperties.DEFAULT_AUDIENCE, "kit-hrms-registry",
                Set.of("hrms.units.read", "hrms.employees.read", "hrms.employee_statuses.read", "hrms.availability.read"),
                ServiceCredentialRegistry.sha256Hex(LMS_TOKEN),
                now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(30)), false));

        registry.registerForTest(new CredentialConfig(
                "svc-expired", ServiceConsumer.AMS, IntegrationProperties.DEFAULT_AUDIENCE, "kit-hrms-registry",
                Set.of("hrms.employee_statuses.read"),
                ServiceCredentialRegistry.sha256Hex(EXPIRED_TOKEN),
                now.minus(Duration.ofDays(30)), now.minus(Duration.ofMinutes(1)), false));

        registry.registerForTest(new CredentialConfig(
                "svc-revoked", ServiceConsumer.AMS, IntegrationProperties.DEFAULT_AUDIENCE, "kit-hrms-registry",
                Set.of("hrms.employee_statuses.read"),
                ServiceCredentialRegistry.sha256Hex(REVOKED_TOKEN),
                now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(30)), true));

        registry.registerForTest(new CredentialConfig(
                "svc-wrong-aud", ServiceConsumer.AMS, "other-audience", "kit-hrms-registry",
                Set.of("hrms.employee_statuses.read"),
                ServiceCredentialRegistry.sha256Hex(WRONG_AUD_TOKEN),
                now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(30)), false));

        registry.registerForTest(new CredentialConfig(
                "svc-no-scope", ServiceConsumer.AMS, IntegrationProperties.DEFAULT_AUDIENCE, "kit-hrms-registry",
                Set.of("hrms.units.read"),
                ServiceCredentialRegistry.sha256Hex(NO_SCOPE_TOKEN),
                now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(30)), false));
    }

    @AfterEach
    void tearDownCredentials() {
        registry.resetTestOverrides();
    }

    @Test
    @DisplayName("IR-HRMS-01 missing version, unsupported version 2.0.0, and bad correlation ID return 400, 409, and 400")
    void headersAndContractVersionChecks() throws Exception {
        // Missing X-KIT-Contract-Version -> 400 MISSING_CONTRACT_VERSION
        mvc.perform(get(ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-Correlation-ID", "corr-missing-ver"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(header().string("X-Correlation-ID", "corr-missing-ver"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("MISSING_CONTRACT_VERSION"))
                .andExpect(jsonPath("$.correlationId").value("corr-missing-ver"));

        // Unsupported version 2.0.0 -> 409 CONTRACT_VERSION_UNSUPPORTED
        mvc.perform(get(ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "2.0.0")
                        .header("X-Correlation-ID", "corr-bad-ver"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(header().string("X-Correlation-ID", "corr-bad-ver"))
                .andExpect(jsonPath("$.code").value("CONTRACT_VERSION_UNSUPPORTED"));

        // Bad correlation ID -> 400 MALFORMED_REQUEST with new ID and never repeats bad text
        String badCorrelation = "bad header <script>";
        MvcResult result = mvc.perform(get(ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0")
                        .header("X-Correlation-ID", badCorrelation))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
                .andReturn();

        String returnedCorr = result.getResponse().getHeader("X-Correlation-ID");
        assertThat(returnedCorr).isNotBlank().isNotEqualTo(badCorrelation);
        assertThat(result.getResponse().getContentAsString()).doesNotContain(badCorrelation);

        // Unknown path under /hrms -> 404 NOT_FOUND; POST -> 405 METHOD_NOT_ALLOWED
        mvc.perform(get("/api/v1/hrms/unknown")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mvc.perform(post(ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("IR-HRMS-02 authorizes every service request first, blocks human tokens and LMS on non-status paths")
    void authorizationMatrixAndCheckOrder() throws Exception {
        // Missing credential (even with bad version) -> 401 INVALID_CREDENTIAL + WWW-Authenticate: Bearer
        mvc.perform(get(ENDPOINT).header("X-KIT-Contract-Version", "9.9.9"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIAL"));

        // Unknown, expired, revoked, wrong audience -> 401 INVALID_CREDENTIAL
        for (String badToken : new String[] {"unknown-token", EXPIRED_TOKEN, REVOKED_TOKEN, WRONG_AUD_TOKEN}) {
            mvc.perform(get(ENDPOINT)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + badToken)
                            .header("X-KIT-Contract-Version", "1.0.0"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIAL"));
        }

        // Valid human HR token -> 403 FORBIDDEN
        mvc.perform(get(ENDPOINT)
                        .with(accounts.asRole("HR_OFFICER"))
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Service credential on human endpoint -> 401 UNAUTHENTICATED
        mvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));

        // AMS without required scope -> 403 FORBIDDEN
        mvc.perform(get(ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + NO_SCOPE_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // LMS gets 200 on employee-statuses and 403 on the other three operations (even with scopes!)
        mvc.perform(get(ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + LMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isOk());

        for (String forbiddenForLms : new String[] {
                "/api/v1/hrms/directory/units",
                "/api/v1/hrms/directory/employees",
                "/api/v1/hrms/availability"}) {
            mvc.perform(get(forbiddenForLms)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + LMS_TOKEN)
                            .header("X-KIT-Contract-Version", "1.0.0"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        // Credential registry unavailable -> 503 DEPENDENCY_UNAVAILABLE
        registry.setUnavailableForTest(true);
        mvc.perform(get(ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));
    }

    @Test
    @DisplayName("IR-HRMS-03 IR-HRMS-06 IR-HRMS-07 snapshot paging stays stable across updates and enforces exact 5 fields and TTLs")
    void snapshotPagingExactFieldsAndTtl() throws Exception {
        UUID emp1 = insertEmployee("emp_z001", "REGISTERED", "ACTIVE", "2026-12-01", 1);
        UUID emp2 = insertEmployee("emp_z002", "REGISTERED", "INACTIVE", "2026-12-02", 1);
        insertEmployee("emp_z003_draft", "DRAFT", null, null, 1);

        // Page 1 with pageSize=1
        MvcResult page1Result = mvc.perform(get(ENDPOINT)
                        .param("pageSize", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0")
                        .header("X-Correlation-ID", "corr-page-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(header().string("X-Correlation-ID", "corr-page-1"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();

        JsonNode page1 = json.readTree(page1Result.getResponse().getContentAsString());
        assertThat(page1.has("data")).isFalse();
        assertThat(page1.get("snapshotId").asString()).isNotBlank();
        assertThat(page1.get("items")).hasSize(1);
        JsonNode firstItem = page1.get("items").get(0);
        // Exact 5 published fields only
        assertThat(firstItem.propertyNames()).containsExactlyInAnyOrder(
                "employeeId", "employmentStatus", "statusEffectiveDate", "revision", "updatedAt");
        assertThat(firstItem.get("revision").isIntegralNumber()).isTrue();
        String cursor1 = page1.get("nextCursor").asString();
        assertThat(cursor1).isNotBlank();

        // Separate emp2 after page 1 (revision 1 -> 2)
        jdbc.sql("""
                update employees set status = 'SEPARATED', status_effective_date = date '2026-12-23',
                    revision = 2, wire_updated_at = timestamptz '2026-12-23T03:00:00Z'
                where id = :id
                """).param("id", emp2).update();

        // Drain snapshot pages using cursors; verify emp2 still has revision=1 and INACTIVE in this snapshot, and draft is absent
        String nextCursor = cursor1;
        JsonNode emp2InSnapshot = null;
        boolean draftSeen = false;
        while (nextCursor != null) {
            MvcResult nextResult = mvc.perform(get(ENDPOINT)
                            .param("cursor", nextCursor)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                            .header("X-KIT-Contract-Version", "1.0.0"))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode page = json.readTree(nextResult.getResponse().getContentAsString());
            assertThat(page.get("snapshotId").asString()).isEqualTo(page1.get("snapshotId").asString());
            for (JsonNode item : page.get("items")) {
                if ("emp_z002".equals(item.get("employeeId").asString())) {
                    emp2InSnapshot = item;
                }
                if ("emp_z003_draft".equals(item.get("employeeId").asString())) {
                    draftSeen = true;
                }
            }
            nextCursor = page.get("nextCursor").isNull() ? null : page.get("nextCursor").asString();
        }
        assertThat(draftSeen).isFalse();
        assertThat(emp2InSnapshot).isNotNull();
        assertThat(emp2InSnapshot.get("employmentStatus").asString()).isEqualTo("INACTIVE");
        assertThat(emp2InSnapshot.get("revision").asLong()).isEqualTo(1L);

        // Repeating cursor1 returns the exact same page
        MvcResult repeated = mvc.perform(get(ENDPOINT)
                        .param("cursor", cursor1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json.readTree(repeated.getResponse().getContentAsString()).get("snapshotId").asString())
                .isEqualTo(page1.get("snapshotId").asString());

        // Cursor belonging to another caller (LMS using AMS's cursor) -> 400 INVALID_CURSOR
        mvc.perform(get(ENDPOINT)
                        .param("cursor", cursor1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + LMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));

        // Changed pageSize with cursor -> 400 INVALID_QUERY
        mvc.perform(get(ENDPOINT)
                        .param("cursor", cursor1)
                        .param("pageSize", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"));

        // Bad pageSize / unknown query param -> 400 INVALID_QUERY
        mvc.perform(get(ENDPOINT)
                        .param("pageSize", "101")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"));

        mvc.perform(get(ENDPOINT)
                        .param("unknown", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"));

        // New snapshot (without cursor) shows SEPARATED, 2026-12-23, revision 2
        MvcResult freshResult = mvc.perform(get(ENDPOINT)
                        .param("pageSize", "100")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode freshItems = json.readTree(freshResult.getResponse().getContentAsString()).get("items");
        JsonNode emp2Fresh = null;
        for (JsonNode item : freshItems) {
            if ("emp_z002".equals(item.get("employeeId").asString())) {
                emp2Fresh = item;
            }
        }
        assertThat(emp2Fresh).isNotNull();
        assertThat(emp2Fresh.get("employmentStatus").asString()).isEqualTo("SEPARATED");
        assertThat(emp2Fresh.get("statusEffectiveDate").asString()).isEqualTo("2026-12-23");
        assertThat(emp2Fresh.get("revision").asLong()).isEqualTo(2L);

        // At +10 minutes: cursor1 returns 409 SNAPSHOT_EXPIRED
        clock.advance(Duration.ofMinutes(10));
        mvc.perform(get(ENDPOINT)
                        .param("cursor", cursor1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SNAPSHOT_EXPIRED"));

        // At +70 minutes: cursor1 returns 400 INVALID_CURSOR, and purge removes expired snapshots
        clock.advance(Duration.ofMinutes(60));
        mvc.perform(get(ENDPOINT)
                        .param("cursor", cursor1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));

        assertThat(snapshotStore.purgeExpiredSnapshots()).isGreaterThanOrEqualTo(1);

        // Cleanup inserted employees
        jdbc.sql("delete from employees where id in (:a, :b) or external_id = 'emp_z003_draft'")
                .param("a", emp1).param("b", emp2).update();
    }

    @Test
    @DisplayName("IR-HRMS-02 IR-HRMS-03 credential revoked after page 1 is refused on page 2, and >10 live snapshots returns 429")
    void midPaginationRevocationAndRateLimit() throws Exception {
        UUID e1 = insertEmployee("emp_r001", "REGISTERED", "ACTIVE", "2026-12-01", 1);
        UUID e2 = insertEmployee("emp_r002", "REGISTERED", "ACTIVE", "2026-12-01", 1);

        // 10 live snapshots succeed; 11th returns 429 RATE_LIMITED with Retry-After
        String cursorForRevocationTest = null;
        for (int i = 0; i < 10; i++) {
            MvcResult res = mvc.perform(get(ENDPOINT)
                            .param("pageSize", "1")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                            .header("X-KIT-Contract-Version", "1.0.0"))
                    .andExpect(status().isOk())
                    .andReturn();
            if (i == 0) {
                cursorForRevocationTest = json.readTree(res.getResponse().getContentAsString()).get("nextCursor").asString();
            }
        }
        mvc.perform(get(ENDPOINT)
                        .param("pageSize", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        // Revoke credential after page 1 -> page 2 is refused with 401 INVALID_CREDENTIAL
        registry.revokeForTest("svc-ams");
        mvc.perform(get(ENDPOINT)
                        .param("cursor", cursorForRevocationTest)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIAL"));

        jdbc.sql("delete from employees where id in (:a, :b)").param("a", e1).param("b", e2).update();
    }

    @Test
    @DisplayName("IR-HRMS-11 successful and refused requests are logged by correlation ID without secrets, and denials are audited")
    void accessLogAndDeniedAudit() throws Exception {
        String okCorr = "corr-log-ok-" + UUID.randomUUID().toString().substring(0, 8);
        String deniedCorr = "corr-log-deny-" + UUID.randomUUID().toString().substring(0, 8);

        mvc.perform(get(ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + LMS_TOKEN)
                        .header("X-KIT-Contract-Version", "1.0.0")
                        .header("X-Correlation-ID", okCorr))
                .andExpect(status().isOk());

        mvc.perform(get(ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer secret-unknown-token-value")
                        .header("X-KIT-Contract-Version", "1.0.0")
                        .header("X-Correlation-ID", deniedCorr))
                .andExpect(status().isUnauthorized());

        Integer okCount = jdbc.sql("""
                select count(*) from integration_access_log
                where correlation_id = :corr and caller = 'svc-lms'
                  and operation = 'LIST_EMPLOYEE_STATUSES' and http_status = 200 and code is null
                  and snapshot_id is not null
                """).param("corr", okCorr).query(Integer.class).single();
        assertThat(okCount).isEqualTo(1);

        Integer deniedCount = jdbc.sql("""
                select count(*) from integration_access_log
                where correlation_id = :corr and caller is null
                  and operation = 'LIST_EMPLOYEE_STATUSES' and http_status = 401 and code = 'INVALID_CREDENTIAL'
                """).param("corr", deniedCorr).query(Integer.class).single();
        assertThat(deniedCount).isEqualTo(1);

        Integer auditCount = jdbc.sql("""
                select count(*) from audit_events
                where action = 'integration.access_denied' and outcome = 'DENIED'
                  and reason_category = 'INVALID_CREDENTIAL'
                  and changes::text like :corrPattern
                  and changes::text not like '%secret-unknown-token-value%'
                """).param("corrPattern", "%" + deniedCorr + "%").query(Integer.class).single();
        assertThat(auditCount).isEqualTo(1);
    }

    private UUID insertEmployee(String externalId, String recordState, String status, String effectiveDate, long revision) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                insert into employees (id, external_id, staff_no, full_name, record_state, status,
                    status_effective_date, revision, wire_updated_at, created_at, updated_at, version)
                values (:id, :ext, :staffNo, :name, :state, :status, cast(:eff as date), :rev,
                    timestamptz '2026-12-01T01:00:00Z', now(), now(), 0)
                """)
                .param("id", id)
                .param("ext", externalId)
                .param("staffNo", "ST-" + externalId)
                .param("name", "Person " + externalId)
                .param("state", recordState)
                .param("status", status)
                .param("eff", effectiveDate)
                .param("rev", revision)
                .update();
        return id;
    }
}
