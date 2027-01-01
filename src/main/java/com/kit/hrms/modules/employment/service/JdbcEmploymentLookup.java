package com.kit.hrms.modules.employment.service;

import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.modules.employment.api.AppointmentRef;
import com.kit.hrms.modules.employment.api.AppointmentState;
import com.kit.hrms.modules.employment.api.EmploymentLookup;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class JdbcEmploymentLookup implements EmploymentLookup {

    private static final String SELECT = """
            select id, employee_id, department_id, position_id, start_date, end_date, probation_end_date, state
            from appointments
            """;

    private final JdbcClient jdbc;

    JdbcEmploymentLookup(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<AppointmentRef> currentAppointment(UUID employeeId) {
        return jdbc.sql(SELECT + "where employee_id = :empId and state = 'CURRENT'")
                .param("empId", employeeId)
                .query(JdbcEmploymentLookup::mapRef)
                .optional();
    }

    @Override
    public AppointmentRef getAppointment(UUID appointmentId) {
        return jdbc.sql(SELECT + "where id = :id")
                .param("id", appointmentId)
                .query(JdbcEmploymentLookup::mapRef)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public boolean departmentHasCurrentAppointments(UUID departmentId) {
        return jdbc.sql("""
                select count(*) from appointments a
                join employees e on e.id = a.employee_id
                where a.department_id = :deptId and a.state = 'CURRENT' and e.status in ('ACTIVE', 'INACTIVE')
                """).param("deptId", departmentId).query(Long.class).single() > 0;
    }

    @Override
    public boolean positionHasCurrentAppointments(UUID positionId) {
        return jdbc.sql("""
                select count(*) from appointments a
                join employees e on e.id = a.employee_id
                where a.position_id = :posId and a.state = 'CURRENT' and e.status in ('ACTIVE', 'INACTIVE')
                """).param("posId", positionId).query(Long.class).single() > 0;
    }

    private static AppointmentRef mapRef(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new AppointmentRef(
                rs.getObject("id", UUID.class),
                rs.getObject("employee_id", UUID.class),
                rs.getObject("department_id", UUID.class),
                rs.getObject("position_id", UUID.class),
                rs.getDate("start_date").toLocalDate(),
                rs.getDate("end_date") == null ? null : rs.getDate("end_date").toLocalDate(),
                rs.getDate("probation_end_date") == null ? null : rs.getDate("probation_end_date").toLocalDate(),
                AppointmentState.valueOf(rs.getString("state")));
    }
}
