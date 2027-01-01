package com.kit.hrms.modules.contract.service;

import com.kit.hrms.common.workflow.AttentionItemRef;
import com.kit.hrms.common.workflow.AttentionKind;
import com.kit.hrms.common.workflow.AttentionQuery;
import com.kit.hrms.common.workflow.AttentionSource;
import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.security.Permissions;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Exposes expiring contracts only when the caller holds contract:manage (FR-HRMS-04-04). */
@Component
class ContractAttentionSource implements AttentionSource {

    private final JdbcClient jdbc;
    private final AppSettings appSettings;
    private final Clock clock;

    ContractAttentionSource(JdbcClient jdbc, AppSettings appSettings, Clock clock) {
        this.jdbc = jdbc;
        this.appSettings = appSettings;
        this.clock = clock;
    }

    @Override
    public List<AttentionItemRef> items(AttentionQuery query) {
        if (!query.permissions().contains(Permissions.CONTRACT_MANAGE)) {
            return List.of();
        }
        int leadDays = appSettings.getInt("contract.reminder-lead-days");
        LocalDate horizon = LocalDate.now(clock).plusDays(leadDays);
        return jdbc.sql("""
                select c.id, c.employee_id, c.end_date
                from contracts c
                where c.state = 'CURRENT'
                  and c.end_date is not null
                  and c.end_date <= :horizon
                  and (cast(:empId as uuid) is null or c.employee_id = :empId)
                order by c.end_date asc, c.id asc
                """)
                .param("horizon", horizon)
                .param("empId", query.employeeId())
                .query((rs, i) -> new AttentionItemRef(
                        AttentionKind.CONTRACT_EXPIRY,
                        rs.getObject("employee_id", UUID.class),
                        rs.getDate("end_date").toLocalDate(),
                        "/contracts/" + rs.getObject("id", UUID.class)))
                .list();
    }
}
