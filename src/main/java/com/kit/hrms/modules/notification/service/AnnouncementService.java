package com.kit.hrms.modules.notification.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.modules.notification.api.NotificationCommand;
import com.kit.hrms.modules.notification.api.NotificationSender;
import com.kit.hrms.modules.notification.api.NotificationType;
import com.kit.hrms.modules.notification.dto.NotificationDtos.AnnouncementAudience;
import com.kit.hrms.modules.notification.dto.NotificationDtos.AnnouncementRequest;
import com.kit.hrms.modules.notification.dto.NotificationDtos.AnnouncementResponse;
import com.kit.hrms.modules.notification.dto.NotificationDtos.AnnouncementStatus;
import com.kit.hrms.modules.notification.dto.NotificationDtos.MyAnnouncementResponse;
import com.kit.hrms.security.CurrentUser;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Announcements (NOT-04, kept extra #1). */
@Service
public class AnnouncementService {

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final NotificationSender notificationSender;
    private final AuditRecorder audit;
    private final Clock clock;

    public AnnouncementService(JdbcClient jdbc, CurrentUser currentUser, NotificationSender notificationSender,
            AuditRecorder audit, Clock clock) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.notificationSender = notificationSender;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PagedResponse<MyAnnouncementResponse> listMine(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        UUID userId = currentUser.userId();
        LocalDate today = LocalDate.now(clock);
        long total = jdbc.sql("""
                select count(*)
                from announcements a
                join announcement_recipients r on r.announcement_id = a.id
                where r.user_id = :userId
                  and a.status = 'PUBLISHED'
                  and (a.expires_on is null or a.expires_on >= :today)
                """)
                .param("userId", userId)
                .param("today", today)
                .query(Long.class)
                .single();

        List<MyAnnouncementResponse> items = jdbc.sql("""
                select a.id, a.title, a.body, a.published_at
                from announcements a
                join announcement_recipients r on r.announcement_id = a.id
                where r.user_id = :userId
                  and a.status = 'PUBLISHED'
                  and (a.expires_on is null or a.expires_on >= :today)
                order by a.published_at desc, a.id desc
                limit :limit offset :offset
                """)
                .param("userId", userId)
                .param("today", today)
                .param("limit", safeSize)
                .param("offset", safePage * safeSize)
                .query((rs, i) -> new MyAnnouncementResponse(
                        rs.getObject("id", UUID.class),
                        rs.getString("title"),
                        rs.getString("body"),
                        rs.getTimestamp("published_at").toInstant()))
                .list();

        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(items, new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional(readOnly = true)
    public PagedResponse<AnnouncementResponse> list(AnnouncementStatus status, String q, int page, int size,
            String sort) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        StringBuilder where = new StringBuilder(" where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (status != null) {
            where.append(" and a.status = :status");
            params.put("status", status.name());
        }
        if (q != null && !q.isBlank()) {
            where.append(" and (lower(a.title) like :q or lower(a.body) like :q)");
            params.put("q", "%" + q.strip().toLowerCase() + "%");
        }
        String orderBy = "publishedAt,asc".equals(sort)
                ? " order by a.published_at asc nulls first, a.created_at asc"
                : " order by a.published_at desc nulls first, a.created_at desc";

        var countQ = jdbc.sql("select count(*) from announcements a" + where);
        var listQ = jdbc.sql(SELECT_WITH_COUNTS + where + orderBy + " limit :limit offset :offset");
        for (var e : params.entrySet()) {
            countQ = countQ.param(e.getKey(), e.getValue());
            listQ = listQ.param(e.getKey(), e.getValue());
        }
        long total = countQ.query(Long.class).single();
        List<AnnouncementResponse> items = listQ
                .param("limit", safeSize)
                .param("offset", safePage * safeSize)
                .query(this::mapResponse)
                .list();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(items, new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional(readOnly = true)
    public AnnouncementResponse get(UUID id) {
        return jdbc.sql(SELECT_WITH_COUNTS + " where a.id = :id")
                .param("id", id)
                .query(this::mapResponse)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional
    public AnnouncementResponse create(AnnouncementRequest request) {
        List<UUID> deptIds = normalize(request.departmentIds());
        List<UUID> empIds = normalize(request.employeeIds());
        validateAudience(request.audience(), deptIds, empIds);

        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.sql("""
                insert into announcements (id, title, body, audience, department_ids, employee_ids,
                    status, expires_on, created_by, created_at, updated_at, version)
                values (:id, :title, :body, :audience, cast(:deptIds as uuid[]), cast(:empIds as uuid[]),
                    'DRAFT', :expiresOn, :createdBy, :now, :now, 0)
                """)
                .param("id", id)
                .param("title", request.title().strip())
                .param("body", request.body().strip())
                .param("audience", request.audience().name())
                .param("deptIds", toUuidArrayLiteral(request.audience() == AnnouncementAudience.DEPARTMENTS ? deptIds : List.of()))
                .param("empIds", toUuidArrayLiteral(request.audience() == AnnouncementAudience.EMPLOYEES ? empIds : List.of()))
                .param("expiresOn", request.expiresOn())
                .param("createdBy", currentUser.userId())
                .param("now", Timestamp.from(now))
                .update();

        return get(id);
    }

    @Transactional
    public AnnouncementResponse update(UUID id, AnnouncementRequest request) {
        AnnouncementResponse existing = get(id);
        if (existing.status() != AnnouncementStatus.DRAFT) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a draft announcement can be edited.");
        }
        if (request.version() == null) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Version is required.");
        }
        List<UUID> deptIds = normalize(request.departmentIds());
        List<UUID> empIds = normalize(request.employeeIds());
        validateAudience(request.audience(), deptIds, empIds);

        Instant now = clock.instant();
        int updated = jdbc.sql("""
                update announcements
                set title = :title, body = :body, audience = :audience,
                    department_ids = cast(:deptIds as uuid[]), employee_ids = cast(:empIds as uuid[]),
                    expires_on = :expiresOn, updated_at = :now, version = version + 1
                where id = :id and version = :version
                """)
                .param("title", request.title().strip())
                .param("body", request.body().strip())
                .param("audience", request.audience().name())
                .param("deptIds", toUuidArrayLiteral(request.audience() == AnnouncementAudience.DEPARTMENTS ? deptIds : List.of()))
                .param("empIds", toUuidArrayLiteral(request.audience() == AnnouncementAudience.EMPLOYEES ? empIds : List.of()))
                .param("expiresOn", request.expiresOn())
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", request.version())
                .update();
        if (updated == 0) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        return get(id);
    }

    @Transactional
    public AnnouncementResponse publish(UUID id) {
        AnnouncementResponse existing = get(id);
        if (existing.status() != AnnouncementStatus.DRAFT) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a draft announcement can be published.");
        }

        Set<UUID> recipientUserIds = resolveRecipients(existing);
        Instant now = clock.instant();
        jdbc.sql("""
                update announcements
                set status = 'PUBLISHED', published_at = :now, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();

        for (UUID userId : recipientUserIds) {
            jdbc.sql("""
                    insert into announcement_recipients (announcement_id, user_id)
                    values (:announcementId, :userId)
                    on conflict do nothing
                    """)
                    .param("announcementId", id)
                    .param("userId", userId)
                    .update();
        }

        audit.record(AuditEntry.business("announcement.publish", "Announcement", id, null,
                new FieldChange("status", "DRAFT", "PUBLISHED"),
                new FieldChange("recipientCount", 0, recipientUserIds.size())));

        notificationSender.send(new NotificationCommand(
                "announcement:" + id,
                NotificationType.ANNOUNCEMENT,
                recipientUserIds,
                existing.title(),
                "A new announcement was published.",
                "/announcements"));

        return get(id);
    }

    @Transactional
    public AnnouncementResponse withdraw(UUID id) {
        AnnouncementResponse existing = get(id);
        if (existing.status() != AnnouncementStatus.PUBLISHED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a published announcement can be withdrawn.");
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update announcements
                set status = 'WITHDRAWN', updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();

        audit.record(AuditEntry.business("announcement.withdraw", "Announcement", id, null,
                new FieldChange("status", "PUBLISHED", "WITHDRAWN")));
        return get(id);
    }

    private Set<UUID> resolveRecipients(AnnouncementResponse a) {
        List<UUID> ids = switch (a.audience()) {
            case ALL -> jdbc.sql("""
                    select u.id
                    from users u
                    left join employees e on e.id = u.employee_id
                    where u.status = 'ACTIVE'
                      and (e.id is null or e.status = 'ACTIVE')
                    """).query(UUID.class).list();
            case DEPARTMENTS -> jdbc.sql("""
                    select u.id
                    from users u
                    join employees e on e.id = u.employee_id
                    where u.status = 'ACTIVE'
                      and e.status = 'ACTIVE'
                      and e.department_id = any(cast(:deptIds as uuid[]))
                    """)
                    .param("deptIds", toUuidArrayLiteral(a.departmentIds()))
                    .query(UUID.class)
                    .list();
            case EMPLOYEES -> jdbc.sql("""
                    select u.id
                    from users u
                    join employees e on e.id = u.employee_id
                    where u.status = 'ACTIVE'
                      and e.status = 'ACTIVE'
                      and e.id = any(cast(:empIds as uuid[]))
                    """)
                    .param("empIds", toUuidArrayLiteral(a.employeeIds()))
                    .query(UUID.class)
                    .list();
        };
        return new LinkedHashSet<>(ids);
    }

    private static void validateAudience(AnnouncementAudience audience, List<UUID> deptIds, List<UUID> empIds) {
        if (audience == AnnouncementAudience.DEPARTMENTS && deptIds.isEmpty()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Select at least one department.");
        }
        if (audience == AnnouncementAudience.EMPLOYEES && empIds.isEmpty()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Select at least one employee.");
        }
    }

    private static List<UUID> normalize(List<UUID> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream().filter(id -> id != null).distinct().toList();
    }

    private static String toUuidArrayLiteral(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return "{}";
        }
        return "{" + ids.stream().map(UUID::toString).collect(Collectors.joining(",")) + "}";
    }

    private static final String SELECT_WITH_COUNTS = """
            select a.id, a.title, a.body, a.audience, a.department_ids, a.employee_ids,
                   a.expires_on, a.status, a.published_at, a.version,
                   (select count(*) from announcement_recipients r where r.announcement_id = a.id) as recipient_count,
                   (select count(*) from notifications n
                    where n.event_key = 'announcement:' || a.id::text and n.read_at is not null) as read_count
            from announcements a
            """;

    private AnnouncementResponse mapResponse(ResultSet rs, int rowNum) throws SQLException {
        return new AnnouncementResponse(
                rs.getObject("id", UUID.class),
                rs.getString("title"),
                rs.getString("body"),
                AnnouncementAudience.valueOf(rs.getString("audience")),
                readUuidArray(rs.getArray("department_ids")),
                readUuidArray(rs.getArray("employee_ids")),
                rs.getDate("expires_on") == null ? null : rs.getDate("expires_on").toLocalDate(),
                AnnouncementStatus.valueOf(rs.getString("status")),
                rs.getTimestamp("published_at") == null ? null : rs.getTimestamp("published_at").toInstant(),
                rs.getInt("recipient_count"),
                rs.getInt("read_count"),
                rs.getLong("version"));
    }

    private static List<UUID> readUuidArray(Array array) throws SQLException {
        if (array == null) {
            return List.of();
        }
        Object raw = array.getArray();
        if (raw instanceof UUID[] uuids) {
            return Arrays.asList(uuids);
        }
        if (raw instanceof Object[] objs) {
            return Arrays.stream(objs).map(o -> o instanceof UUID u ? u : UUID.fromString(o.toString())).toList();
        }
        return List.of();
    }
}
