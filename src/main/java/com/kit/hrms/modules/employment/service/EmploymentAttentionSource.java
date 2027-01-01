package com.kit.hrms.modules.employment.service;

import com.kit.hrms.common.workflow.AttentionItemRef;
import com.kit.hrms.common.workflow.AttentionKind;
import com.kit.hrms.common.workflow.AttentionQuery;
import com.kit.hrms.common.workflow.AttentionSource;
import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.security.Permissions;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Surfaces PROBATION_END and APPOINTMENT_END reminders within employment.reminder-lead-days (POL-HRMS-27). */
@Component
class EmploymentAttentionSource implements AttentionSource {

    private final JdbcClient jdbc;
    private final AppSettings appSettings;
    private final Clock clock;

    EmploymentAttentionSource(JdbcClient jdbc, AppSettings appSettings, Clock clock) {
        this.jdbc = jdbc;
        this.appSettings = appSettings;
        this.clock = clock;
    }

    @Override
    public List<AttentionItemRef> items(AttentionQuery query) {
        if (!query.permissions().contains(Permissions.REPORT_HR)
                && !query.permissions().contains(Permissions.EMPLOYMENT_WRITE)
                && !query.permissions().contains(Permissions.REMINDER_READ)) {
            return List.of();
        }
        int leadDays = appSettings.getInt("employment.reminder-lead-days");
        LocalDate horizon = LocalDate.now(clock).plusDays(leadDays);

        List<AttentionItemRef> out = new ArrayList<>();
        jdbc.sql("""
                select a.id, a.employee_id, a.probation_end_date, a.end_date
                from appointments a
                join employees e on e.id = a.employee_id
                where a.state = 'CURRENT' and e.status = 'ACTIVE'
                  and (cast(:empId as uuid) is null or a.employee_id = :empId)
                  and ((a.probation_end_date is not null and a.probation_end_date <= :horizon)
                    or (a.end_date is not null and a.end_date <= :horizon))
                """)
                .param("empId", query.employeeId())
                .param("horizon", horizon)
                .query((rs, i) -> {
                    UUID apptId = rs.getObject("id", UUID.class);
                    UUID empId = rs.getObject("employee_id", UUID.class);
                    LocalDate prob = rs.getDate("probation_end_date") == null ? null
                            : rs.getDate("probation_end_date").toLocalDate();
                    LocalDate end = rs.getDate("end_date") == null ? null
                            : rs.getDate("end_date").toLocalDate();
                    if (prob != null && !prob.isAfter(horizon)) {
                        out.add(new AttentionItemRef(AttentionKind.PROBATION_END, empId, prob,
                                "/appointments/" + apptId));
                    }
                    if (end != null && !end.isAfter(horizon)) {
                        out.add(new AttentionItemRef(AttentionKind.APPOINTMENT_END, empId, end,
                                "/appointments/" + apptId));
                    }
                    return null;
                }).list();
        return out;
    }
}
