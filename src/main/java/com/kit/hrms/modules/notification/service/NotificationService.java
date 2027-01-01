package com.kit.hrms.modules.notification.service;

import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.workflow.AttentionItemRef;
import com.kit.hrms.common.workflow.AttentionKind;
import com.kit.hrms.common.workflow.AttentionQuery;
import com.kit.hrms.common.workflow.AttentionSource;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.notification.dto.NotificationDtos.NotificationResponse;
import com.kit.hrms.modules.notification.dto.NotificationDtos.ReminderResponse;
import com.kit.hrms.modules.notification.dto.NotificationDtos.UnreadCountResponse;
import com.kit.hrms.security.CurrentUser;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final List<AttentionSource> attentionSources;
    private final EmployeeLookup employeeLookup;
    private final Clock clock;

    public NotificationService(JdbcClient jdbc, CurrentUser currentUser, List<AttentionSource> attentionSources,
            EmployeeLookup employeeLookup, Clock clock) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.attentionSources = attentionSources;
        this.employeeLookup = employeeLookup;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PagedResponse<NotificationResponse> listMine(Boolean unread, List<String> types, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        UUID userId = currentUser.userId();
        StringBuilder where = new StringBuilder(" where user_id = :userId");
        Map<String, Object> params = new HashMap<>();
        params.put("userId", userId);
        if (Boolean.TRUE.equals(unread)) {
            where.append(" and read_at is null");
        } else if (Boolean.FALSE.equals(unread)) {
            where.append(" and read_at is not null");
        }
        if (types != null && !types.isEmpty()) {
            where.append(" and type in (:types)");
            params.put("types", types);
        }

        var countQ = jdbc.sql("select count(*) from notifications" + where);
        var listQ = jdbc.sql("""
                select id, type, title, body, link_path, read_at, created_at
                from notifications
                """ + where + " order by created_at desc, id desc limit :limit offset :offset");
        for (var e : params.entrySet()) {
            countQ = countQ.param(e.getKey(), e.getValue());
            listQ = listQ.param(e.getKey(), e.getValue());
        }
        long total = countQ.query(Long.class).single();
        List<NotificationResponse> items = listQ
                .param("limit", safeSize)
                .param("offset", safePage * safeSize)
                .query(this::mapNotification)
                .list();

        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(items, new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse unreadCount() {
        long count = jdbc.sql("select count(*) from notifications where user_id = :userId and read_at is null")
                .param("userId", currentUser.userId())
                .query(Long.class)
                .single();
        return new UnreadCountResponse(count);
    }

    @Transactional
    public void markRead(UUID id) {
        int updated = jdbc.sql("""
                update notifications
                set read_at = coalesce(read_at, :now)
                where id = :id and user_id = :userId
                """)
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .param("userId", currentUser.userId())
                .update();
        if (updated == 0) {
            throw new ResourceNotFoundException();
        }
    }

    @Transactional
    public void markAllRead() {
        Instant now = clock.instant();
        jdbc.sql("update notifications set read_at = :now where user_id = :userId and read_at is null")
                .param("now", Timestamp.from(now))
                .param("userId", currentUser.userId())
                .update();
    }

    @Transactional(readOnly = true)
    public List<ReminderResponse> reminders(AttentionKind kind) {
        AttentionQuery query = new AttentionQuery(null, currentUser.get().permissions());
        List<AttentionItemRef> datedItems = new ArrayList<>();
        for (AttentionSource source : attentionSources) {
            for (AttentionItemRef item : source.items(query)) {
                if (item.date() == null) {
                    continue;
                }
                if (kind != null && item.kind() != kind) {
                    continue;
                }
                datedItems.add(item);
            }
        }
        datedItems.sort(Comparator.comparing(AttentionItemRef::date).thenComparing(i -> i.kind().name()));

        Set<UUID> empIds = datedItems.stream()
                .map(AttentionItemRef::employeeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, EmployeeRef> employees = employeeLookup.getAll(empIds);
        Set<UUID> deptIds = employees.values().stream()
                .map(EmployeeRef::departmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> deptNames = loadDepartmentNames(deptIds);
        LocalDate today = LocalDate.now(clock);

        return datedItems.stream()
                .map(item -> {
                    EmployeeRef emp = item.employeeId() == null ? null : employees.get(item.employeeId());
                    EmployeeSummary summary = emp == null ? null
                            : new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(),
                                    emp.departmentId() == null ? null : deptNames.get(emp.departmentId()),
                                    emp.positionTitle());
                    long daysLeft = ChronoUnit.DAYS.between(today, item.date());
                    return new ReminderResponse(item.kind(), summary, item.date(), daysLeft, item.linkPath());
                })
                .toList();
    }

    private Map<UUID, String> loadDepartmentNames(Set<UUID> deptIds) {
        if (deptIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> map = new HashMap<>();
        jdbc.sql("select id, name from departments where id in (:ids)")
                .param("ids", deptIds)
                .query((rs, i) -> {
                    map.put(rs.getObject("id", UUID.class), rs.getString("name"));
                    return null;
                }).list();
        return map;
    }

    private NotificationResponse mapNotification(ResultSet rs, int rowNum) throws SQLException {
        return new NotificationResponse(
                rs.getObject("id", UUID.class),
                rs.getString("type"),
                rs.getString("title"),
                rs.getString("body"),
                rs.getString("link_path"),
                rs.getTimestamp("read_at") != null,
                rs.getTimestamp("created_at").toInstant());
    }
}
