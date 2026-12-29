package com.kit.hrms.modules.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

class HeadcountReportIT extends IntegrationTest {

    @Test
    @DisplayName("FR-HRMS-24-01 FR-HRMS-24-04 enforces authentication and role permissions on report endpoints")
    void enforcesPermissions() throws Exception {
        // Unauthenticated -> 401
        mvc.perform(get("/api/v1/reports/headcount")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/reports/headcount/export")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/reports/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/reports/attention")).andExpect(status().isUnauthorized());

        // EMPLOYEE and SUPERVISOR have no report permission -> 403
        var employee = accounts.asRole("EMPLOYEE");
        mvc.perform(get("/api/v1/reports/headcount").with(employee)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/reports/dashboard").with(employee)).andExpect(status().isForbidden());

        // LEADERSHIP_VIEWER can access headcount, export, dashboard, but NOT attention
        var leadership = accounts.asRole("LEADERSHIP_VIEWER");
        mvc.perform(get("/api/v1/reports/headcount").with(leadership)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/reports/headcount/export").with(leadership)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/reports/dashboard").with(leadership)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/reports/attention").with(leadership)).andExpect(status().isForbidden());

        // HR_OFFICER can access all four
        var hr = accounts.asRole("HR_OFFICER");
        mvc.perform(get("/api/v1/reports/headcount").with(hr)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/reports/dashboard").with(hr)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/reports/attention").with(hr)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("FR-HRMS-24-01 HR headcount counts registered employees by unit and status, excluding drafts")
    void hrHeadcountExcludesDraftsAndFiltersByUnit() throws Exception {
        UUID unitId = createUnit("RPT-U1", "Report Unit Alpha");
        List<UUID> empIds = new ArrayList<>();
        empIds.add(insertEmployee(unitId, "REGISTERED", "ACTIVE"));
        empIds.add(insertEmployee(unitId, "REGISTERED", "ACTIVE"));
        empIds.add(insertEmployee(unitId, "REGISTERED", "INACTIVE"));
        empIds.add(insertEmployee(unitId, "REGISTERED", "SEPARATED"));
        empIds.add(insertEmployee(unitId, "DRAFT", null));

        try {
            var hr = accounts.asRole("HR_OFFICER");
            mvc.perform(get("/api/v1/reports/headcount")
                            .param("departmentId", unitId.toString())
                            .with(hr))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.label").value("Synthetic demonstration data"))
                    .andExpect(jsonPath("$.data.rows.length()").value(1))
                    .andExpect(jsonPath("$.data.rows[0].groupLabel").value("Report Unit Alpha"))
                    .andExpect(jsonPath("$.data.rows[0].active").value(2))
                    .andExpect(jsonPath("$.data.rows[0].inactive").value(1))
                    .andExpect(jsonPath("$.data.rows[0].separated").value(1))
                    .andExpect(jsonPath("$.data.rows[0].total").value(4))
                    .andExpect(jsonPath("$.data.totals.active").value(2))
                    .andExpect(jsonPath("$.data.totals.total").value(4));
        } finally {
            cleanup(empIds, List.of(unitId));
        }
    }

    @Test
    @DisplayName("FR-HRMS-24-05 CSV export escapes formula-starting unit names, includes UTF-8 BOM, and is audited")
    void csvExportFormulaProtectionAndAudit() throws Exception {
        UUID formulaUnit = createUnit("RPT-EQ", "=SUM(A1:A2)");
        List<UUID> empIds = List.of(insertEmployee(formulaUnit, "REGISTERED", "ACTIVE"));

        try {
            var hr = accounts.asRole("HR_OFFICER");
            MvcResult hrExport = mvc.perform(get("/api/v1/reports/headcount/export")
                            .param("departmentId", formulaUnit.toString())
                            .with(hr))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"headcount-report.csv\""))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andReturn();

            byte[] bytes = hrExport.getResponse().getContentAsByteArray();
            // UTF-8 BOM
            assertThat(bytes).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
            String csv = new String(bytes, StandardCharsets.UTF_8);
            assertThat(csv).contains("'=SUM(A1:A2),1,0,0,1");

            // Leadership export has only Unit,Active columns and no individual names
            var leadership = accounts.asRole("LEADERSHIP_VIEWER");
            MvcResult leaderExport = mvc.perform(get("/api/v1/reports/headcount/export").with(leadership))
                    .andExpect(status().isOk())
                    .andReturn();
            String leaderCsv = new String(leaderExport.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
            assertThat(leaderCsv).startsWith("\uFEFFUnit,Active\r\n");
            assertThat(leaderCsv).doesNotContain("Inactive");
            assertThat(leaderCsv).doesNotContain("Separated");

            // Audited
            Integer auditCount = jdbc.sql("""
                    select count(*) from audit_events
                    where action = 'report.exported' and record_type = 'HEADCOUNT_REPORT'
                    """).query(Integer.class).single();
            assertThat(auditCount).isGreaterThanOrEqualTo(2);
        } finally {
            cleanup(empIds, List.of(formulaUnit));
        }
    }

    private UUID createUnit(String code, String name) {
        UUID id = UUID.randomUUID();
        String suffix = id.toString().substring(0, 8);
        jdbc.sql("""
                insert into departments (id, external_id, code, name, status, revision, wire_updated_at,
                    created_at, updated_at, version)
                values (:id, :ext, :code, :name, 'ACTIVE', 1, now(), now(), now(), 0)
                """)
                .param("id", id)
                .param("ext", "org_rpt_" + suffix)
                .param("code", code + "-" + suffix)
                .param("name", name)
                .update();
        return id;
    }

    private UUID insertEmployee(UUID departmentId, String recordState, String status) {
        UUID id = UUID.randomUUID();
        String suffix = id.toString().substring(0, 8);
        jdbc.sql("""
                insert into employees (id, external_id, staff_no, full_name, record_state, department_id,
                    position_title, status, status_effective_date, revision, wire_updated_at,
                    created_at, updated_at, version)
                values (:id, :ext, :staffNo, :name, :state, :dept, 'Lecturer', :status,
                    case when :state = 'REGISTERED' then date '2026-12-01' else null end,
                    1, now(), now(), now(), 0)
                """)
                .param("id", id)
                .param("ext", "emp_rpt_" + suffix)
                .param("staffNo", "RPT-" + suffix)
                .param("name", "Report Person " + suffix)
                .param("state", recordState)
                .param("dept", departmentId)
                .param("status", status)
                .update();
        return id;
    }

    private void cleanup(List<UUID> employeeIds, List<UUID> unitIds) {
        if (!employeeIds.isEmpty()) {
            jdbc.sql("delete from employees where id in (:ids)").param("ids", employeeIds).update();
        }
        if (!unitIds.isEmpty()) {
            jdbc.sql("delete from departments where id in (:ids)").param("ids", unitIds).update();
        }
    }
}
