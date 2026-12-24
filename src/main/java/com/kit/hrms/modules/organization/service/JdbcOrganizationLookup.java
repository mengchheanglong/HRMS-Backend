package com.kit.hrms.modules.organization.service;

import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.modules.organization.api.DepartmentRef;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.modules.organization.api.PositionRef;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class JdbcOrganizationLookup implements OrganizationLookup {

    private final JdbcClient jdbc;

    JdbcOrganizationLookup(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public DepartmentRef getDepartment(UUID departmentId) {
        return jdbc.sql("""
                select id, external_id, code, name, parent_id, status = 'ACTIVE' as active
                from departments where id = :id
                """).param("id", departmentId).query(DepartmentRef.class).optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public PositionRef getPosition(UUID positionId) {
        return jdbc.sql("select id, code, title, status = 'ACTIVE' as active from positions where id = :id")
                .param("id", positionId).query(PositionRef.class).optional()
                .orElseThrow(ResourceNotFoundException::new);
    }
}
