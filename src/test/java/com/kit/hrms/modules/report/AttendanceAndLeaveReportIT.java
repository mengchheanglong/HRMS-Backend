package com.kit.hrms.modules.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

class AttendanceAndLeaveReportIT extends IntegrationTest {

    @Test
    @DisplayName("FR-HRMS-24-02 FR-HRMS-24-03 enforces permissions and period validation on attendance and leave reports")
    void permissionsAndValidation() throws Exception {
        // Unauthenticated -> 401
        mvc.perform(get("/api/v1/reports/attendance").param("from", "2026-12-07").param("to", "2026-12-18"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/reports/leave").param("year", "2026"))
                .andExpect(status().isUnauthorized());

        // EMPLOYEE -> 403
        var employee = accounts.asRole("EMPLOYEE");
        mvc.perform(get("/api/v1/reports/attendance")
                        .param("from", "2026-12-07").param("to", "2026-12-18").with(employee))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/reports/leave").param("year", "2026").with(employee))
                .andExpect(status().isForbidden());

        // HR: 93 days -> 422 DATE_RANGE_TOO_LONG; ending today (2026-12-23) -> 422 PERIOD_NOT_CLOSED
        var hr = accounts.asRole("HR_OFFICER");
        mvc.perform(get("/api/v1/reports/attendance")
                        .param("from", "2026-09-01").param("to", "2026-12-02").with(hr))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("DATE_RANGE_TOO_LONG"));

        mvc.perform(get("/api/v1/reports/attendance")
                        .param("from", "2026-12-01").param("to", "2026-12-23").with(hr))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("PERIOD_NOT_CLOSED"));

        // Valid period (ends yesterday 2026-12-22) -> 200
        mvc.perform(get("/api/v1/reports/attendance")
                        .param("from", "2026-12-07").param("to", "2026-12-18").with(hr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.label").value("Synthetic demonstration data"));

        mvc.perform(get("/api/v1/reports/leave").param("year", "2026").with(hr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.label").value("Synthetic demonstration data"));
    }

    @Test
    @DisplayName("FR-HRMS-24-05 attendance and leave CSV exports include UTF-8 BOM, omit names for leadership, and are audited")
    void attendanceAndLeaveExports() throws Exception {
        var leadership = accounts.asRole("LEADERSHIP_VIEWER");

        MvcResult attRes = mvc.perform(get("/api/v1/reports/attendance/export")
                        .param("from", "2026-12-07").param("to", "2026-12-18").with(leadership))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"attendance-report.csv\""))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn();
        String attCsv = new String(attRes.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(attCsv).startsWith("\uFEFFUnit,Scheduled Days,");
        assertThat(attCsv).doesNotContain("Staff No");

        MvcResult leaveRes = mvc.perform(get("/api/v1/reports/leave/export")
                        .param("year", "2026").with(leadership))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"leave-report.csv\""))
                .andReturn();
        String leaveCsv = new String(leaveRes.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(leaveCsv).startsWith("\uFEFFUnit,Used Days,Cancelled Requests\r\n");
        assertThat(leaveCsv).doesNotContain("Leave Type");

        Integer audited = jdbc.sql("""
                select count(*) from audit_events
                where action = 'report.exported' and record_type in ('ATTENDANCE_REPORT', 'LEAVE_REPORT')
                """).query(Integer.class).single();
        assertThat(audited).isGreaterThanOrEqualTo(2);
    }
}
