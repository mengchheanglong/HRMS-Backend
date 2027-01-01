package com.kit.hrms.modules.organization.service;

import com.kit.hrms.modules.organization.api.PublishedUnit;
import com.kit.hrms.modules.organization.api.UnitProjectionSource;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class JdbcUnitProjectionSource implements UnitProjectionSource {

    private final JdbcClient jdbc;

    JdbcUnitProjectionSource(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<PublishedUnit> capture() {
        List<PublishedUnit> units = jdbc.sql("""
                select d.external_id, p.external_id as parent_unit_id, d.code, d.name,
                       d.status as unit_status, d.revision, d.wire_updated_at
                from departments d
                left join departments p on p.id = d.parent_id
                order by d.external_id asc
                """)
                .query((rs, i) -> new PublishedUnit(
                        rs.getString("external_id"),
                        rs.getString("parent_unit_id"),
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getString("unit_status"),
                        rs.getLong("revision"),
                        rs.getObject("wire_updated_at", OffsetDateTime.class).toInstant()))
                .list();

        Map<String, String> parentMap = new HashMap<>(units.size());
        for (PublishedUnit u : units) {
            parentMap.put(u.unitId(), u.parentUnitId());
        }
        for (PublishedUnit u : units) {
            Set<String> seen = new HashSet<>();
            String cur = u.unitId();
            while (cur != null) {
                if (!seen.add(cur)) {
                    throw new IllegalStateException("Unit hierarchy cycle detected at " + cur);
                }
                String parent = parentMap.get(cur);
                if (parent != null && !parentMap.containsKey(parent)) {
                    throw new IllegalStateException("Missing parent unit " + parent + " for " + cur);
                }
                cur = parent;
            }
        }
        return units;
    }
}
