package com.kit.hrms.modules.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.modules.integration.TestEmployeeProjectionSource.TestAvailabilityStore;
import com.kit.hrms.modules.integration.config.IntegrationProperties;
import com.kit.hrms.modules.integration.config.IntegrationProperties.CredentialConfig;
import com.kit.hrms.modules.integration.entity.ServiceConsumer;
import com.kit.hrms.modules.integration.service.ServiceCredentialRegistry;
import com.kit.hrms.modules.leave.api.PublishedAvailability;
import com.kit.hrms.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ServiceApiOperationsIT extends IntegrationTest {

    private static final String AMS_TOKEN = "ams-all-ops-token-0001";

    @Autowired
    private ServiceCredentialRegistry registry;

    @Autowired
    private TestAvailabilityStore availabilityStore;

    @Autowired
    private JsonMapper json;

    @BeforeEach
    void setUp() {
        registry.resetTestOverrides();
        availabilityStore.clear();
        jdbc.sql("delete from integration_snapshots").update();
        jdbc.sql("update employees set position_title = 'Staff' where record_state = 'REGISTERED' and position_title is null").update();

        Instant now = clock.instant();
        registry.registerForTest(new CredentialConfig(
                "svc-ams-all", ServiceConsumer.AMS, IntegrationProperties.DEFAULT_AUDIENCE, "kit-hrms-registry",
                Set.of("hrms.units.read", "hrms.employees.read", "hrms.employee_statuses.read", "hrms.availability.read"),
                ServiceCredentialRegistry.sha256Hex(AMS_TOKEN),
                now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(30)), false));
    }

    @AfterEach
    void tearDown() {
        registry.resetTestOverrides();
        availabilityStore.clear();
    }

    @Test
    @DisplayName("IR-HRMS-04 lists organizational units including inactive ones with exact 7 fields")
    void listOrgUnitsExactFields() throws Exception {
        UUID parentId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        jdbc.sql("""
                insert into departments (id, external_id, code, name, parent_id, status, revision, wire_updated_at,
                    created_at, updated_at, version)
                values (:pId, 'org_it_001', 'IT-U1', 'IT Root Unit', null, 'ACTIVE', 1, timestamptz '2026-12-01T01:00:00Z',
                    now(), now(), 0),
                       (:cId, 'org_it_002', 'IT-U2', 'IT Inactive Sub', :pId, 'INACTIVE', 2, timestamptz '2026-12-02T01:00:00Z',
                    now(), now(), 0)
                """).param("pId", parentId).param("cId", childId).update();

        try {
            MvcResult res = mvc.perform(get("/api/v1/hrms/directory/units")
                            .param("pageSize", "100")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                            .header("X-KIT-Contract-Version", "1.0.0"))
                    .andExpect(status().isOk())
                    .andReturn();

            JsonNode root = json.readTree(res.getResponse().getContentAsString());
            assertThat(root.has("data")).isFalse();
            JsonNode child = findByField(root.get("items"), "unitId", "org_it_002");
            assertThat(child).isNotNull();
            assertThat(child.propertyNames()).containsExactlyInAnyOrder(
                    "unitId", "parentUnitId", "unitCode", "unitName", "unitStatus", "revision", "updatedAt");
            assertThat(child.get("parentUnitId").asString()).isEqualTo("org_it_001");
            assertThat(child.get("unitStatus").asString()).isEqualTo("INACTIVE");
            assertThat(child.get("revision").asLong()).isEqualTo(2L);
        } finally {
            jdbc.sql("delete from departments where id in (:c, :p)").param("c", childId).param("p", parentId).update();
        }
    }

    @Test
    @DisplayName("IR-HRMS-05 IR-HRMS-07 employee directory has exact 9 fields and shares revision with employee-statuses")
    void employeeDirectoryExactNineFieldsAndSharedRevision() throws Exception {
        UUID empId = UUID.randomUUID();
        jdbc.sql("""
                insert into employees (id, external_id, staff_no, full_name, work_email, record_state,
                    position_title, status, status_effective_date, revision, wire_updated_at,
                    created_at, updated_at, version)
                values (:id, 'emp_dir_001', 'DIR-001', 'Directory Person', 'dir@test.example', 'REGISTERED',
                    'Lecturer', 'ACTIVE', date '2026-12-01', 1, timestamptz '2026-12-01T01:00:00Z',
                    now(), now(), 0)
                """).param("id", empId).update();

        try {
            // Separate employee -> revision 2
            jdbc.sql("""
                    update employees set status = 'SEPARATED', status_effective_date = date '2026-12-23',
                        revision = 2, wire_updated_at = timestamptz '2026-12-23T03:00:00Z'
                    where id = :id
                    """).param("id", empId).update();

            MvcResult dirRes = mvc.perform(get("/api/v1/hrms/directory/employees")
                            .param("pageSize", "100")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                            .header("X-KIT-Contract-Version", "1.0.0"))
                    .andExpect(status().isOk())
                    .andReturn();

            MvcResult statusRes = mvc.perform(get("/api/v1/hrms/employee-statuses")
                            .param("pageSize", "100")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                            .header("X-KIT-Contract-Version", "1.0.0"))
                    .andExpect(status().isOk())
                    .andReturn();

            JsonNode dirItem = findByField(json.readTree(dirRes.getResponse().getContentAsString()).get("items"),
                    "employeeId", "emp_dir_001");
            JsonNode statusItem = findByField(json.readTree(statusRes.getResponse().getContentAsString()).get("items"),
                    "employeeId", "emp_dir_001");

            assertThat(dirItem).isNotNull();
            assertThat(dirItem.propertyNames()).containsExactlyInAnyOrder(
                    "employeeId", "displayName", "workEmail", "unitId", "positionTitle",
                    "employmentStatus", "statusEffectiveDate", "revision", "updatedAt");
            assertThat(dirItem.get("employmentStatus").asString()).isEqualTo("SEPARATED");
            assertThat(dirItem.get("statusEffectiveDate").asString()).isEqualTo("2026-12-23");
            assertThat(dirItem.get("revision").asLong()).isEqualTo(2L);

            assertThat(statusItem).isNotNull();
            assertThat(statusItem.get("employmentStatus").asString()).isEqualTo("SEPARATED");
            assertThat(statusItem.get("statusEffectiveDate").asString()).isEqualTo("2026-12-23");
            assertThat(statusItem.get("revision").asLong()).isEqualTo(2L);
        } finally {
            jdbc.sql("delete from employees where id = :id").param("id", empId).update();
        }
    }

    @Test
    @DisplayName("IR-HRMS-08 IR-HRMS-03 lists availability windows with exact 7 fields and rejects cross-operation cursors")
    void availabilityExactFieldsAndCrossOperationCursorRejected() throws Exception {
        UUID empId = accounts.createEmployee();
        UUID w1 = UUID.randomUUID();
        UUID w2 = UUID.randomUUID();
        jdbc.sql("""
                insert into availability_windows (id, external_id, employee_id, start_at, end_at, status, revision, wire_updated_at, shared)
                values (:w2, 'avl_it_002', :empId, timestamptz '2026-12-26T01:00:00Z', timestamptz '2026-12-26T10:00:00Z',
                        'CANCELLED', 2, timestamptz '2026-12-23T02:00:00Z', true),
                       (:w1, 'avl_it_001', :empId, timestamptz '2026-12-24T01:00:00Z', timestamptz '2026-12-24T10:00:00Z',
                        'UNAVAILABLE', 1, timestamptz '2026-12-23T01:00:00Z', true)
                """).param("w1", w1).param("w2", w2).param("empId", empId).update();

        try {
            MvcResult page1Res = mvc.perform(get("/api/v1/hrms/availability")
                            .param("pageSize", "1")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                            .header("X-KIT-Contract-Version", "1.0.0"))
                    .andExpect(status().isOk())
                    .andReturn();

            JsonNode page1 = json.readTree(page1Res.getResponse().getContentAsString());
            assertThat(page1.get("items")).hasSize(1);
            JsonNode item1 = page1.get("items").get(0);
            assertThat(item1.propertyNames()).containsExactlyInAnyOrder(
                    "availabilityId", "employeeId", "startAt", "endAt", "availabilityStatus", "revision", "updatedAt");
            assertThat(item1.get("availabilityId").asString()).isEqualTo("avl_it_001");
            assertThat(item1.get("availabilityStatus").asString()).isEqualTo("UNAVAILABLE");

            String availCursor = page1.get("nextCursor").asString();
            assertThat(availCursor).isNotBlank();

            // Using availability cursor on another operation -> 400 INVALID_CURSOR
            mvc.perform(get("/api/v1/hrms/employee-statuses")
                            .param("cursor", availCursor)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                            .header("X-KIT-Contract-Version", "1.0.0"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));

            // Page 2 returns avl_it_002 (CANCELLED)
            MvcResult page2Res = mvc.perform(get("/api/v1/hrms/availability")
                            .param("cursor", availCursor)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + AMS_TOKEN)
                            .header("X-KIT-Contract-Version", "1.0.0"))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode page2 = json.readTree(page2Res.getResponse().getContentAsString());
            assertThat(page2.get("items").get(0).get("availabilityId").asString()).isEqualTo("avl_it_002");
            assertThat(page2.get("items").get(0).get("availabilityStatus").asString()).isEqualTo("CANCELLED");
            assertThat(page2.get("nextCursor").isNull()).isTrue();
        } finally {
            jdbc.sql("delete from availability_windows where id in (:w1, :w2)").param("w1", w1).param("w2", w2).update();
            jdbc.sql("delete from employees where id = :id").param("id", empId).update();
        }
    }

    private static JsonNode findByField(JsonNode items, String field, String expected) {
        for (JsonNode item : items) {
            if (expected.equals(item.get(field).asString())) {
                return item;
            }
        }
        return null;
    }
}
