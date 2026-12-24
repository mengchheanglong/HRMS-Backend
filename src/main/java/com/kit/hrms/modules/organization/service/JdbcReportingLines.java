package com.kit.hrms.modules.organization.service;

import com.kit.hrms.modules.organization.api.ReportingLines;
import com.kit.hrms.security.TeamScopeProvider;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The open line is the current one; the database allows one per employee. */
@Component
class JdbcReportingLines implements ReportingLines, TeamScopeProvider {

    private final JdbcClient jdbc;

    JdbcReportingLines(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<UUID> currentSupervisor(UUID employeeId) {
        return jdbc.sql("""
                select supervisor_employee_id from reporting_lines where employee_id = :employeeId and ended_on is null
                """).param("employeeId", employeeId).query(UUID.class).optional();
    }

    @Override
    public Set<UUID> currentDirectReports(UUID supervisorEmployeeId) {
        return jdbc.sql("""
                select employee_id from reporting_lines where supervisor_employee_id = :supervisorId and ended_on is null
                """).param("supervisorId", supervisorEmployeeId).query(UUID.class).set();
    }
}
