package com.kit.hrms.modules.attendance.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.modules.attendance.api.ScheduleDayRef;
import com.kit.hrms.modules.attendance.api.ScheduleKind;
import com.kit.hrms.modules.attendance.api.TimeInterval;
import com.kit.hrms.modules.attendance.api.WorkSchedules;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.BulkScheduleRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CalendarEntryRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CalendarEntryResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CalendarState;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.IntervalDto;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.PatternDayDto;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.PatternStatus;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleAssignmentRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleAssignmentResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleDayResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleExceptionRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleExceptionResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.WorkPatternRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.WorkPatternResponse;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.RecordState;
import com.kit.hrms.security.CurrentUser;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
public class WorkScheduleService implements WorkSchedules {

    public static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Phnom_Penh");
    public static final int MAX_RANGE_DAYS = 92;

    private final JdbcClient jdbc;
    private final EmployeeLookup employeeLookup;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final JsonMapper json;
    private final Clock clock;

    public WorkScheduleService(JdbcClient jdbc, EmployeeLookup employeeLookup, CurrentUser currentUser,
            AuditRecorder audit, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.employeeLookup = employeeLookup;
        this.currentUser = currentUser;
        this.audit = audit;
        this.json = json;
        this.clock = clock;
    }

    // ---- WorkSchedules SPI ----

    @Override
    @Transactional(readOnly = true)
    public List<ScheduleDayRef> resolve(UUID employeeId, LocalDate from, LocalDate to) {
        return resolveDetailed(employeeId, from, to, false).stream()
                .map(d -> new ScheduleDayRef(d.date(), d.kind(), d.intervals()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ScheduleDayResponse> resolveDetailed(UUID employeeId, LocalDate from, LocalDate to,
            boolean includeExceptionReason) {
        validateRange(from, to);

        Map<LocalDate, ExceptionRow> exceptions = new HashMap<>();
        jdbc.sql("""
                select id, employee_id, exception_date, intervals::text as intervals_json, reason, active
                from schedule_exceptions
                where employee_id = :empId and active = true and exception_date between :from and :to
                """)
                .param("empId", employeeId)
                .param("from", from)
                .param("to", to)
                .query((rs, i) -> {
                    LocalDate date = rs.getDate("exception_date").toLocalDate();
                    exceptions.put(date, new ExceptionRow(
                            rs.getObject("id", UUID.class),
                            employeeId,
                            date,
                            parseIntervals(rs.getString("intervals_json")),
                            rs.getString("reason"),
                            rs.getBoolean("active")));
                    return null;
                }).list();

        Map<LocalDate, String> calendarNames = new HashMap<>();
        jdbc.sql("""
                select entry_date, name
                from calendar_entries
                where state = 'ACTIVE' and entry_date between :from and :to
                """)
                .param("from", from)
                .param("to", to)
                .query((rs, i) -> {
                    calendarNames.put(rs.getDate("entry_date").toLocalDate(), rs.getString("name"));
                    return null;
                }).list();

        List<AssignmentSpan> assignments = jdbc.sql("""
                select work_pattern_id, valid_from, valid_to
                from schedule_assignments
                where employee_id = :empId
                  and valid_from <= :to
                  and (valid_to is null or valid_to >= :from)
                order by valid_from asc
                """)
                .param("empId", employeeId)
                .param("from", from)
                .param("to", to)
                .query((rs, i) -> new AssignmentSpan(
                        rs.getObject("work_pattern_id", UUID.class),
                        rs.getDate("valid_from").toLocalDate(),
                        rs.getDate("valid_to") == null ? null : rs.getDate("valid_to").toLocalDate()))
                .list();

        Set<UUID> patternIds = new HashSet<>();
        for (AssignmentSpan a : assignments) {
            patternIds.add(a.patternId());
        }
        Map<UUID, Map<Integer, List<TimeInterval>>> patternDays = loadPatternIntervals(patternIds);

        List<ScheduleDayResponse> result = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            ExceptionRow ex = exceptions.get(d);
            if (ex != null) {
                ScheduleKind kind = ex.intervals().isEmpty() ? ScheduleKind.NON_WORKING : ScheduleKind.WORKDAY;
                result.add(new ScheduleDayResponse(d, kind, ex.intervals(), "EXCEPTION", null,
                        includeExceptionReason ? ex.reason() : null));
                continue;
            }
            String calName = calendarNames.get(d);
            if (calName != null) {
                result.add(new ScheduleDayResponse(d, ScheduleKind.NON_WORKING, List.of(), "CALENDAR", calName, null));
                continue;
            }
            UUID matchedPattern = null;
            for (AssignmentSpan span : assignments) {
                if (!d.isBefore(span.validFrom()) && (span.validTo() == null || !d.isAfter(span.validTo()))) {
                    matchedPattern = span.patternId();
                    break;
                }
            }
            if (matchedPattern == null) {
                result.add(new ScheduleDayResponse(d, ScheduleKind.NOT_SCHEDULED, List.of(), null, null, null));
                continue;
            }
            List<TimeInterval> intervals = patternDays
                    .getOrDefault(matchedPattern, Map.of())
                    .getOrDefault(d.getDayOfWeek().getValue(), List.of());
            ScheduleKind kind = intervals.isEmpty() ? ScheduleKind.NON_WORKING : ScheduleKind.WORKDAY;
            result.add(new ScheduleDayResponse(d, kind, intervals, "PATTERN", null, null));
        }
        return result;
    }

    // ---- Work patterns ----

    @Transactional(readOnly = true)
    public List<WorkPatternResponse> listPatterns(PatternStatus status) {
        String sql = "select id, name, weekly_minutes, status, version from work_patterns"
                + (status != null ? " where status = :status" : "")
                + " order by name asc";
        var q = jdbc.sql(sql);
        if (status != null) {
            q = q.param("status", status.name());
        }
        List<PatternRow> rows = q.query((rs, i) -> new PatternRow(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getInt("weekly_minutes"),
                PatternStatus.valueOf(rs.getString("status")),
                rs.getLong("version"))).list();

        Set<UUID> assignedIds = new HashSet<>(jdbc.sql("select distinct work_pattern_id from schedule_assignments")
                .query(UUID.class).list());
        Map<UUID, Map<Integer, List<TimeInterval>>> intervals = loadPatternIntervals(
                rows.stream().map(PatternRow::id).collect(java.util.stream.Collectors.toSet()));

        return rows.stream().map(r -> toPatternResponse(r, assignedIds.contains(r.id()),
                intervals.getOrDefault(r.id(), Map.of()))).toList();
    }

    @Transactional
    public WorkPatternResponse createPattern(WorkPatternRequest request) {
        int weeklyMinutes = validatePatternDays(request.days());
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        try {
            jdbc.sql("""
                    insert into work_patterns (id, name, weekly_minutes, status, created_at, updated_at, version)
                    values (:id, :name, :weeklyMinutes, 'ACTIVE', :now, :now, 0)
                    """)
                    .param("id", id)
                    .param("name", request.name().strip())
                    .param("weeklyMinutes", weeklyMinutes)
                    .param("now", Timestamp.from(now))
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(CommonErrorCode.DUPLICATE, "A work pattern with this name already exists.");
        }
        insertPatternIntervals(id, request.days());
        audit.record(AuditEntry.business("schedule.pattern.create", "WorkPattern", id, null,
                new FieldChange("name", null, request.name().strip()),
                new FieldChange("weeklyMinutes", null, weeklyMinutes)));
        return getPattern(id);
    }

    @Transactional
    public WorkPatternResponse updatePattern(UUID id, WorkPatternRequest request) {
        PatternRow existing = findPatternOrThrow(id);
        if (request.version() == null) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Version is required.");
        }
        boolean assigned = jdbc.sql("select exists(select 1 from schedule_assignments where work_pattern_id = :id)")
                .param("id", id).query(Boolean.class).single();
        if (assigned) {
            throw new AppException(AttendanceErrorCode.PATTERN_IN_USE);
        }
        int weeklyMinutes = validatePatternDays(request.days());
        int updated;
        try {
            updated = jdbc.sql("""
                    update work_patterns
                    set name = :name, weekly_minutes = :weeklyMinutes, updated_at = :now, version = version + 1
                    where id = :id and version = :version
                    """)
                    .param("name", request.name().strip())
                    .param("weeklyMinutes", weeklyMinutes)
                    .param("now", Timestamp.from(clock.instant()))
                    .param("id", id)
                    .param("version", request.version())
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(CommonErrorCode.DUPLICATE, "A work pattern with this name already exists.");
        }
        if (updated == 0) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        jdbc.sql("delete from work_pattern_intervals where work_pattern_id = :id").param("id", id).update();
        insertPatternIntervals(id, request.days());
        audit.record(AuditEntry.business("schedule.pattern.update", "WorkPattern", id, null,
                new FieldChange("name", existing.name(), request.name().strip()),
                new FieldChange("weeklyMinutes", existing.weeklyMinutes(), weeklyMinutes)));
        return getPattern(id);
    }

    @Transactional
    public WorkPatternResponse deactivatePattern(UUID id) {
        PatternRow existing = findPatternOrThrow(id);
        if (existing.status() == PatternStatus.INACTIVE) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This work pattern is already inactive.");
        }
        jdbc.sql("update work_patterns set status = 'INACTIVE', updated_at = :now, version = version + 1 where id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .update();
        audit.record(AuditEntry.business("schedule.pattern.deactivate", "WorkPattern", id, null,
                new FieldChange("status", "ACTIVE", "INACTIVE")));
        return getPattern(id);
    }

    // ---- Assignments ----

    @Transactional(readOnly = true)
    public List<ScheduleAssignmentResponse> listAssignments(UUID employeeId) {
        employeeLookup.get(employeeId);
        return jdbc.sql("""
                select sa.id, sa.employee_id, sa.work_pattern_id, wp.name as pattern_name, sa.valid_from, sa.valid_to
                from schedule_assignments sa
                join work_patterns wp on wp.id = sa.work_pattern_id
                where sa.employee_id = :empId
                order by sa.valid_from desc
                """)
                .param("empId", employeeId)
                .query((rs, i) -> new ScheduleAssignmentResponse(
                        rs.getObject("id", UUID.class),
                        rs.getObject("employee_id", UUID.class),
                        new Ref(rs.getObject("work_pattern_id", UUID.class), rs.getString("pattern_name")),
                        rs.getDate("valid_from").toLocalDate(),
                        rs.getDate("valid_to") == null ? null : rs.getDate("valid_to").toLocalDate()))
                .list();
    }

    @Transactional
    public ScheduleAssignmentResponse assignSchedule(ScheduleAssignmentRequest request) {
        EmployeeRef emp = employeeLookup.get(request.employeeId());
        if (emp.recordState() != RecordState.REGISTERED || emp.status() == EmployeeStatus.SEPARATED) {
            throw new AppException(CommonErrorCode.INVALID_STATE,
                    "Schedules can only be assigned to registered, non-separated employees.");
        }
        PatternRow pattern = findPatternOrThrow(request.workPatternId());
        if (pattern.status() != PatternStatus.ACTIVE) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Cannot assign an inactive work pattern.");
        }
        if (request.validTo() != null && request.validTo().isBefore(request.validFrom())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "validTo must be on or after validFrom.");
        }

        Instant now = clock.instant();
        // Close an open assignment that started before validFrom
        jdbc.sql("""
                update schedule_assignments
                set valid_to = :closeDate, updated_at = :now, version = version + 1
                where employee_id = :empId
                  and valid_to is null
                  and valid_from < :validFrom
                """)
                .param("closeDate", request.validFrom().minusDays(1))
                .param("now", Timestamp.from(now))
                .param("empId", request.employeeId())
                .param("validFrom", request.validFrom())
                .update();

        UUID id = UUID.randomUUID();
        try {
            jdbc.sql("""
                    insert into schedule_assignments (id, employee_id, work_pattern_id, valid_from, valid_to,
                        created_at, updated_at, version)
                    values (:id, :empId, :patternId, :validFrom, :validTo, :now, :now, 0)
                    """)
                    .param("id", id)
                    .param("empId", request.employeeId())
                    .param("patternId", request.workPatternId())
                    .param("validFrom", request.validFrom())
                    .param("validTo", request.validTo())
                    .param("now", Timestamp.from(now))
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(AttendanceErrorCode.SCHEDULE_CONFLICT);
        }

        audit.record(AuditEntry.business("schedule.assign", "ScheduleAssignment", id, request.employeeId(),
                new FieldChange("workPatternId", null, request.workPatternId().toString()),
                new FieldChange("validFrom", null, request.validFrom().toString())));

        return new ScheduleAssignmentResponse(id, request.employeeId(),
                new Ref(pattern.id(), pattern.name()), request.validFrom(), request.validTo());
    }

    @Transactional
    public List<ScheduleAssignmentResponse> bulkAssign(BulkScheduleRequest request) {
        List<ScheduleAssignmentResponse> out = new ArrayList<>();
        for (UUID empId : request.employeeIds()) {
            out.add(assignSchedule(new ScheduleAssignmentRequest(empId, request.workPatternId(),
                    request.effectiveFrom(), null)));
        }
        return out;
    }

    // ---- Calendar entries ----

    @Transactional(readOnly = true)
    public List<CalendarEntryResponse> listCalendarEntries(int year) {
        return jdbc.sql("""
                select id, entry_date, name, state
                from calendar_entries
                where extract(year from entry_date) = :year
                order by entry_date asc, created_at desc
                """)
                .param("year", year)
                .query((rs, i) -> new CalendarEntryResponse(
                        rs.getObject("id", UUID.class),
                        rs.getDate("entry_date").toLocalDate(),
                        rs.getString("name"),
                        CalendarState.valueOf(rs.getString("state"))))
                .list();
    }

    @Transactional
    public CalendarEntryResponse createCalendarEntry(CalendarEntryRequest request) {
        LocalDate today = LocalDate.now(clock);
        if (request.date().isBefore(today)) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                    "Calendar entries can only be added for today or future dates.");
        }
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        try {
            jdbc.sql("""
                    insert into calendar_entries (id, entry_date, name, state, created_at, updated_at, version)
                    values (:id, :date, :name, 'ACTIVE', :now, :now, 0)
                    """)
                    .param("id", id)
                    .param("date", request.date())
                    .param("name", request.name().strip())
                    .param("now", Timestamp.from(now))
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(CommonErrorCode.DUPLICATE, "An active calendar entry already exists for this date.");
        }
        audit.record(AuditEntry.business("schedule.calendar.create", "CalendarEntry", id, null,
                new FieldChange("date", null, request.date().toString()),
                new FieldChange("name", null, request.name().strip())));
        return new CalendarEntryResponse(id, request.date(), request.name().strip(), CalendarState.ACTIVE);
    }

    @Transactional
    public CalendarEntryResponse withdrawCalendarEntry(UUID id) {
        CalendarEntryResponse existing = jdbc.sql("select id, entry_date, name, state from calendar_entries where id = :id")
                .param("id", id)
                .query((rs, i) -> new CalendarEntryResponse(
                        rs.getObject("id", UUID.class),
                        rs.getDate("entry_date").toLocalDate(),
                        rs.getString("name"),
                        CalendarState.valueOf(rs.getString("state"))))
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
        if (existing.state() == CalendarState.WITHDRAWN) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This calendar entry is already withdrawn.");
        }
        if (existing.date().isBefore(LocalDate.now(clock))) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                    "Past calendar entries cannot be withdrawn.");
        }
        jdbc.sql("update calendar_entries set state = 'WITHDRAWN', updated_at = :now, version = version + 1 where id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .update();
        audit.record(AuditEntry.business("schedule.calendar.withdraw", "CalendarEntry", id, null,
                new FieldChange("state", "ACTIVE", "WITHDRAWN")));
        return new CalendarEntryResponse(existing.id(), existing.date(), existing.name(), CalendarState.WITHDRAWN);
    }

    // ---- Schedule exceptions ----

    @Transactional(readOnly = true)
    public List<ScheduleExceptionResponse> listExceptions(UUID employeeId, LocalDate from, LocalDate to) {
        employeeLookup.get(employeeId);
        validateRange(from, to);
        return jdbc.sql("""
                select id, employee_id, exception_date, intervals::text as intervals_json, reason, active
                from schedule_exceptions
                where employee_id = :empId and exception_date between :from and :to
                order by exception_date asc, created_at desc
                """)
                .param("empId", employeeId)
                .param("from", from)
                .param("to", to)
                .query((rs, i) -> new ScheduleExceptionResponse(
                        rs.getObject("id", UUID.class),
                        rs.getObject("employee_id", UUID.class),
                        rs.getDate("exception_date").toLocalDate(),
                        parseIntervals(rs.getString("intervals_json")),
                        rs.getString("reason"),
                        rs.getBoolean("active")))
                .list();
    }

    @Transactional
    public ScheduleExceptionResponse putException(ScheduleExceptionRequest request) {
        employeeLookup.get(request.employeeId());
        validateIntervals(request.intervals());
        Instant now = clock.instant();
        jdbc.sql("""
                update schedule_exceptions
                set active = false, updated_at = :now
                where employee_id = :empId and exception_date = :date and active = true
                """)
                .param("now", Timestamp.from(now))
                .param("empId", request.employeeId())
                .param("date", request.date())
                .update();

        UUID id = UUID.randomUUID();
        String intervalsJson = writeIntervalsJson(request.intervals());
        jdbc.sql("""
                insert into schedule_exceptions (id, employee_id, exception_date, intervals, reason, active,
                    created_by, created_at, updated_at)
                values (:id, :empId, :date, cast(:intervals as jsonb), :reason, true, :actor, :now, :now)
                """)
                .param("id", id)
                .param("empId", request.employeeId())
                .param("date", request.date())
                .param("intervals", intervalsJson)
                .param("reason", request.reason().strip())
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .update();

        audit.record(AuditEntry.business("schedule.exception.set", "ScheduleException", id, request.employeeId(),
                new FieldChange("date", null, request.date().toString()),
                new FieldChange("intervals", null, intervalsJson)));

        List<TimeInterval> parsed = request.intervals().stream()
                .map(i -> new TimeInterval(i.start(), i.end())).toList();
        return new ScheduleExceptionResponse(id, request.employeeId(), request.date(), parsed,
                request.reason().strip(), true);
    }

    // ---- Helpers ----

    public static void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Invalid date range.");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_RANGE_DAYS) {
            throw new AppException(AttendanceErrorCode.DATE_RANGE_TOO_LONG);
        }
    }

    private int validatePatternDays(List<PatternDayDto> days) {
        int totalMinutes = 0;
        Set<Integer> seenDays = new HashSet<>();
        for (PatternDayDto day : days) {
            if (day.dayOfWeek() < 1 || day.dayOfWeek() > 7 || !seenDays.add(day.dayOfWeek())) {
                throw new AppException(AttendanceErrorCode.INTERVALS_INVALID);
            }
            totalMinutes += validateIntervals(day.intervals());
        }
        return totalMinutes;
    }

    private int validateIntervals(List<IntervalDto> intervals) {
        if (intervals.size() > 2) {
            throw new AppException(AttendanceErrorCode.INTERVALS_INVALID);
        }
        int minutes = 0;
        LocalTime prevEnd = null;
        for (IntervalDto interval : intervals) {
            if (interval.start() == null || interval.end() == null || !interval.start().isBefore(interval.end())) {
                throw new AppException(AttendanceErrorCode.INTERVALS_INVALID);
            }
            if (prevEnd != null && interval.start().isBefore(prevEnd)) {
                throw new AppException(AttendanceErrorCode.INTERVALS_INVALID);
            }
            minutes += (int) Duration.between(interval.start(), interval.end()).toMinutes();
            prevEnd = interval.end();
        }
        return minutes;
    }

    private void insertPatternIntervals(UUID patternId, List<PatternDayDto> days) {
        for (PatternDayDto day : days) {
            int pos = 1;
            for (IntervalDto interval : day.intervals()) {
                jdbc.sql("""
                        insert into work_pattern_intervals (id, work_pattern_id, day_of_week, position, start_time, end_time)
                        values (:id, :patternId, :dow, :pos, :start, :end)
                        """)
                        .param("id", UUID.randomUUID())
                        .param("patternId", patternId)
                        .param("dow", day.dayOfWeek())
                        .param("pos", pos++)
                        .param("start", interval.start())
                        .param("end", interval.end())
                        .update();
            }
        }
    }

    private WorkPatternResponse getPattern(UUID id) {
        PatternRow r = findPatternOrThrow(id);
        boolean assigned = jdbc.sql("select exists(select 1 from schedule_assignments where work_pattern_id = :id)")
                .param("id", id).query(Boolean.class).single();
        Map<Integer, List<TimeInterval>> days = loadPatternIntervals(Set.of(id)).getOrDefault(id, Map.of());
        return toPatternResponse(r, assigned, days);
    }

    private PatternRow findPatternOrThrow(UUID id) {
        return jdbc.sql("select id, name, weekly_minutes, status, version from work_patterns where id = :id")
                .param("id", id)
                .query((rs, i) -> new PatternRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("name"),
                        rs.getInt("weekly_minutes"),
                        PatternStatus.valueOf(rs.getString("status")),
                        rs.getLong("version")))
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private Map<UUID, Map<Integer, List<TimeInterval>>> loadPatternIntervals(Set<UUID> patternIds) {
        if (patternIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Map<Integer, List<TimeInterval>>> out = new HashMap<>();
        jdbc.sql("""
                select work_pattern_id, day_of_week, position, start_time, end_time
                from work_pattern_intervals
                where work_pattern_id in (:ids)
                order by work_pattern_id, day_of_week asc, position asc
                """)
                .param("ids", patternIds)
                .query((rs, i) -> {
                    UUID pid = rs.getObject("work_pattern_id", UUID.class);
                    int dow = rs.getInt("day_of_week");
                    TimeInterval ti = new TimeInterval(
                            rs.getTime("start_time").toLocalTime(),
                            rs.getTime("end_time").toLocalTime());
                    out.computeIfAbsent(pid, k -> new HashMap<>())
                            .computeIfAbsent(dow, k -> new ArrayList<>())
                            .add(ti);
                    return null;
                }).list();
        return out;
    }

    private WorkPatternResponse toPatternResponse(PatternRow r, boolean assigned,
            Map<Integer, List<TimeInterval>> dayMap) {
        List<PatternDayDto> days = new ArrayList<>();
        for (int dow = 1; dow <= 7; dow++) {
            List<IntervalDto> list = dayMap.getOrDefault(dow, List.of()).stream()
                    .map(t -> new IntervalDto(t.start(), t.end()))
                    .toList();
            days.add(new PatternDayDto(dow, list));
        }
        days.sort(Comparator.comparingInt(PatternDayDto::dayOfWeek));
        return new WorkPatternResponse(r.id(), r.name(), r.weeklyMinutes(), r.status(), assigned, days, r.version());
    }

    private String writeIntervalsJson(List<IntervalDto> intervals) {
        List<Map<String, String>> raw = intervals.stream()
                .map(i -> Map.of("start", i.start().toString(), "end", i.end().toString()))
                .toList();
        return json.writeValueAsString(raw);
    }

    private List<TimeInterval> parseIntervals(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return List.of();
        }
        JsonNode root = json.readTree(rawJson);
        List<TimeInterval> out = new ArrayList<>();
        if (root.isArray()) {
            for (JsonNode n : root) {
                out.add(new TimeInterval(
                        LocalTime.parse(n.get("start").asString()),
                        LocalTime.parse(n.get("end").asString())));
            }
        }
        return out;
    }

    private record PatternRow(UUID id, String name, int weeklyMinutes, PatternStatus status, long version) {}
    private record AssignmentSpan(UUID patternId, LocalDate validFrom, LocalDate validTo) {}
    private record ExceptionRow(UUID id, UUID employeeId, LocalDate date, List<TimeInterval> intervals, String reason,
            boolean active) {}
}
