package com.kit.hrms.modules.selfservice.service;

import com.kit.hrms.common.workflow.AttentionItemRef;
import com.kit.hrms.common.workflow.AttentionKind;
import com.kit.hrms.common.workflow.AttentionQuery;
import com.kit.hrms.common.workflow.AttentionSource;
import com.kit.hrms.security.Permissions;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class SelfServiceAttentionSource implements AttentionSource {

    private final JdbcClient jdbc;

    SelfServiceAttentionSource(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AttentionItemRef> items(AttentionQuery query) {
        if (!query.permissions().contains(Permissions.HR_REQUEST_MANAGE)
                && !query.permissions().contains(Permissions.REPORT_HR)) {
            return List.of();
        }
        return jdbc.sql("""
                select id, employee_id
                from hr_requests
                where state in ('SUBMITTED', 'IN_REVIEW')
                  and (cast(:empId as uuid) is null or employee_id = :empId)
                order by created_at asc
                """)
                .param("empId", query.employeeId())
                .query((rs, i) -> new AttentionItemRef(
                        AttentionKind.OPEN_HR_REQUEST,
                        rs.getObject("employee_id", UUID.class),
                        null,
                        "/hr-requests/" + rs.getObject("id", UUID.class)))
                .list();
    }
}
