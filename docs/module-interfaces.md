# Module interfaces

A module may use another module only through the types listed here. They live in `com.kit.hrms.modules.<module>.api`.

Rules:

- Interfaces return immutable `record` refs, never entities or DTOs.
- Adding a method is safe. Changing or removing one needs approval from every consumer.
- Implementations are package-private beans that depend on their own repositories, or on other `api` interfaces. They never depend on the module's main service.
- Calls join the caller's transaction, so the whole operation commits or rolls back together.
- A missing record throws `ResourceNotFoundException` unless the return type is `Optional`.
- An interface does not check the user's permission. The calling service does, before it calls.

## 1. Interfaces

### auth

```java
public interface UserAccounts {
    Optional<UserRef> findByEmployeeId(UUID employeeId);
    boolean hasRole(UUID employeeId, String roleCode);        // false for a deactivated account
    Set<UUID> findActiveUserIdsWithPermission(String permission);            // extras: notices to HR or payroll
    void deactivateByEmployeeId(UUID employeeId, String reasonCategory);     // extra: offboarding
}
public record UserRef(UUID id, String externalId, String username, UUID employeeId, boolean active) {}
```

### employee

```java
public interface EmployeeLookup {
    EmployeeRef get(UUID employeeId);
    Map<UUID, EmployeeRef> getAll(Collection<UUID> employeeIds);
    List<EmployeeRef> findRegistered(EmployeeFilter filter);  // unit, status
    List<EmployeeRef> findEmployedBetween(LocalDate from, LocalDate to);     // extras
}
public record EmployeeRef(UUID id, String staffNo, String fullName, String workEmail,
        RecordState recordState, EmployeeStatus status, LocalDate statusEffectiveDate,
        UUID departmentId, String positionTitle, boolean academicScheduling, long revision) {}

/** The only way to change a published field from outside the module. */
public interface EmployeePublication {
    long publish(UUID employeeId, PublishedChange change);    // raises the revision at most once per transaction
    void positionTitleChanged(UUID positionId, String title);
}
public record PublishedChange(EmployeeStatus status, LocalDate statusEffectiveDate,
        UUID departmentId, UUID positionId, String positionTitle, boolean register) {}

public interface EmployeeProjectionSource { List<PublishedEmployee> capture(); }   // registered employees only
```

Used by: `EmployeeLookup` by every module with employee data; `EmployeePublication` by `employment` and `organization` only; `EmployeeProjectionSource` by `integration` only.

### organization

```java
public interface OrganizationLookup {
    DepartmentRef getDepartment(UUID departmentId);
    PositionRef getPosition(UUID positionId);
}
public record DepartmentRef(UUID id, String externalId, String code, String name, UUID parentId, boolean active) {}
public record PositionRef(UUID id, String code, String title, boolean active) {}

public interface ReportingLines {
    Optional<UUID> currentSupervisor(UUID employeeId);
    Set<UUID> currentDirectReports(UUID supervisorEmployeeId);
}

/** Implements security.md, section 6. There is no second implementation anywhere. */
public interface DecisionRouter {
    DecisionRoute route(UUID employeeId, boolean confidential);
    DecisionRoute requireDecisionMaker(UUID employeeId, boolean confidential, String takeoverReason);
}
public record DecisionRoute(RouteTarget target, UUID supervisorEmployeeId, RouteReason reason) {}   // enums: section 2

public interface UnitProjectionSource { List<PublishedUnit> capture(); }           // fails on a cycle or missing parent
```

Used by: `ReportingLines` by `attendance`, `leave`, `selfservice`, and by `security.AccessScope` through a small provider interface; `DecisionRouter` by `attendance` and `leave`.

`requireDecisionMaker` throws `SELF_ACTION_FORBIDDEN` for one's own item and `NOT_DECISION_MAKER` when the item belongs to someone else now. Call it before revealing any result, and inside the saving transaction.

### employment

```java
public interface EmploymentLookup {
    Optional<AppointmentRef> currentAppointment(UUID employeeId);
    AppointmentRef getAppointment(UUID appointmentId);
    boolean departmentHasCurrentAppointments(UUID departmentId);
    boolean positionHasCurrentAppointments(UUID positionId);
}
public record AppointmentRef(UUID id, UUID employeeId, UUID departmentId, UUID positionId,
        LocalDate startDate, LocalDate endDate, LocalDate probationEndDate, AppointmentState state) {}
```

### document

```java
public interface DocumentStore {
    DocumentRef store(StoreDocumentCommand command);
    DocumentRef addVersion(UUID documentId, MultipartFile file);
    DocumentRef get(UUID documentId);
    DocumentContent open(UUID documentId);                    // newest version; writes the audit event for restricted files
}
public record StoreDocumentCommand(UUID employeeId, String title, DocumentCategory category,
        Classification classification, boolean employeeVisible, MultipartFile file) {}
public record DocumentRef(UUID id, UUID employeeId, DocumentCategory category, String fileName,
        String contentType, long sizeBytes, Instant uploadedAt) {}
```

Used by: `contract` and `selfservice`. The caller checks access first, because only it knows the rule of its record.

### attendance

```java
public interface WorkSchedules {
    List<ScheduleDayRef> resolve(UUID employeeId, LocalDate from, LocalDate to);   // one entry per date
}
public record ScheduleDayRef(LocalDate date, ScheduleKind kind, List<TimeInterval> intervals) {}
public enum ScheduleKind { WORKDAY, NON_WORKING, NOT_SCHEDULED }

public interface AttendanceDays {
    List<AttendanceDayRef> days(Collection<UUID> employeeIds, LocalDate from, LocalDate to);
}
public record AttendanceDayRef(UUID employeeId, LocalDate date, DayStatus status, Set<DayFlag> flags,
        Instant effectiveIn, Instant effectiveOut, Integer workMinutes) {}
```

Used by: `WorkSchedules` by `leave`; `AttendanceDays` by `selfservice` and `report`.

### leave

```java
public interface ApprovedLeave {
    List<LeaveHalfRef> approved(Collection<UUID> employeeIds, LocalDate from, LocalDate to);
    List<LeavePeriodRef> periods(Collection<UUID> employeeIds, LocalDate from, LocalDate to);
}
public record LeaveHalfRef(UUID employeeId, LocalDate date, boolean firstHalf, boolean secondHalf) {}
public record LeavePeriodRef(UUID employeeId, LocalDate startDate, LocalDate endDate,
        BigDecimal quantity, String leaveTypeName) {}         // the type is null when it is confidential

public interface LeaveFigures { List<LeaveFigure> forYear(LeaveFigureFilter filter); }  // for reports

public interface AvailabilitySharing { void shareOpenWindows(UUID employeeId); }
public interface AvailabilityProjectionSource { List<PublishedAvailability> capture(); }  // shared windows only
```

### administration

```java
public interface AppSettings {
    String getString(String key);
    int getInt(String key);
    BigDecimal getDecimal(String key);
}
```

### notification

```java
public interface NotificationSender {
    void send(NotificationCommand command);
}
public record NotificationCommand(String eventKey, NotificationType type, Set<UUID> recipientUserIds,
        String title, String body, String linkPath) {}
```

The pair `(eventKey, recipient)` is unique, so sending twice delivers once. Notices are stored after the caller's transaction commits. Types, recipients and keys are in [notification](features/notification.md#requests-and-responses).

## 2. Interfaces that several modules implement

These live in `common/workflow`. Spring injects all implementations as a list, so a new source needs no change in the consumer.

```java
public interface DecisionSource {
    List<PendingDecisionRef> pendingFor(UUID supervisorEmployeeId, boolean hr, boolean confidentialAllowed);
}                                                             // the supervisor may be null
public record PendingDecisionRef(DecisionType type, UUID id, UUID employeeId, LocalDate from, LocalDate to,
        Instant submittedAt, RouteTarget routedTo, RouteReason routeReason) {}
public enum DecisionType { LEAVE, LEAVE_CANCELLATION, ATTENDANCE_CORRECTION }
public enum RouteTarget { SUPERVISOR, HR }
public enum RouteReason { REPORTING_LINE, NO_ELIGIBLE_SUPERVISOR, CONFIDENTIAL, TAKEOVER }

public interface AttentionSource {
    List<AttentionItemRef> items(AttentionQuery query);
}
public record AttentionQuery(UUID employeeId, Set<String> permissions) {}    // no employee means everyone
public record AttentionItemRef(AttentionKind kind, UUID employeeId, LocalDate date, String linkPath) {}
```

| Interface | Implemented by | Used by |
| --- | --- | --- |
| `DecisionSource` | `leave`, `attendance` | `selfservice` for `/decisions` |
| `AttentionSource` | `organization`, `employment`, `contract`, `attendance`, `leave`, `selfservice` | `employment` (open matters), `notification` (reminders), `report` (dashboard) |

A source returns nothing for what the caller may not see. The contract source, for example, returns an empty list without `contract:manage`.

## 3. Shared services in `common`

```java
public interface AuditRecorder { void record(AuditEntry entry); }
public record AuditEntry(AuditCategory category, String action, String recordType, UUID recordId,
        Long recordRevision, UUID subjectEmployeeId, AuditOutcome outcome,
        List<FieldChange> changes, String reasonCategory) {}  // AuditEntry.business(...) and technical(...) shorten it
public record FieldChange(String field, Object before, Object after) {}      // nameOnly(field) for restricted fields

public interface FileStorage {
    StoredFile store(FileCategory category, MultipartFile file);     // validates, then stores under a random key
    InputStream open(String storageKey);
    void delete(String storageKey);
}

public class ExternalIds { String next(ExternalIdType type); }       // emp_, org_, avl_, lve_, hrr_, usr_
```

Among the required modules only `document` uses `FileStorage`; the extras use it for CVs and certificates. If the database transaction rolls back, the stored file is deleted.

Audit action names are `<module>.<verb>`, for example `leave.approved`. Restricted and contract fields appear as names without values.

## 4. Interfaces of the extras

These are on `main` and stay. `OvertimeFeed` in `attendance.api` and `ContractLookup` in `contract.api` stay as well, for payroll.

### benefit

```java
public interface BenefitEnrollmentLookup {
    BenefitEnrollmentRef get(UUID enrollmentId);
}
public record BenefitEnrollmentRef(UUID id, UUID employeeId, String benefitName, BenefitCategory category,
        LocalDate effectiveFrom, LocalDate effectiveTo, EnrollmentStatus status) {}
```

Used by: `payroll`.

### promotion

```java
public interface PromotionLookup {
    PromotionRef get(UUID promotionRequestId);
}
public record PromotionRef(UUID id, UUID employeeId, PromotionType type, PromotionStatus status,
        LocalDate effectiveDate) {}

public interface PromotionSalaryReview {
    void markAdjusted(UUID promotionRequestId);    // called when payroll saves a linked compensation
}
```

Used by: `payroll`, to link a salary change to a promotion (PROM-04).

### lifecycle

```java
public interface OnboardingStarter {
    UUID startOnboarding(UUID employeeId, UUID templateId, LocalDate startDate);  // null template uses the default
}
```

Used by: `recruitment`.

### Notification types of the extras

| Type | Sent by | Recipient | Event key |
| --- | --- | --- | --- |
| `OVERTIME_SUBMITTED` | attendance | Approver or HR | `overtime.submitted:<id>` |
| `OVERTIME_DECIDED` | attendance | Requester | `overtime.decided:<id>` |
| `PROMOTION_SUBMITTED` | promotion | HR | `promotion.submitted:<id>` |
| `PROMOTION_DECIDED` | promotion | Requester | `promotion.decided:<id>` |
| `PROMOTION_DUE` | promotion | HR | `promotion.due:<id>` |
| `SALARY_REVIEW_NEEDED` | promotion | Payroll officers | `promotion.salary:<id>` |
| `TASK_ASSIGNED` | lifecycle | Assignee | `task.assigned:<id>:<assigneeUserId>` |
| `TASK_DUE` | lifecycle | Assignee | `task.due:<id>` |
| `PAYSLIP_AVAILABLE` | payroll | Employee | `payslip.available:<entryId>` |
| `REVIEW_OPEN` | performance | Employee and reviewer | `review.open:<id>` |
| `REVIEW_DUE` | performance | Whoever has not submitted | `review.due:<id>:<phase>` |
| `REVIEW_FINALIZED` | performance | Employee | `review.finalized:<id>` |
| `TRAINING_DECIDED` | training | Applicant | `training.decided:<id>` |
| `TRAINING_REMINDER` | training | Participants | `training.reminder:<participationId>` |
| `DEVELOPMENT_ASSIGNED` | training | Employee | `development.assigned:<id>` |
| `APPLICATION_RECEIVED` | recruitment | HR | `application.received:<id>` |
| `APPLICANT_STAGE_CHANGED` | recruitment | HR | `applicant.stage:<historyId>` |
| `ANNOUNCEMENT` | notification | Selected staff | `announcement:<id>` |

### Replaced by the required modules

The interfaces of the first scope that an extra still names stay in the code, marked `@Deprecated`, until that extra is built or changed. `assignmentOn` and `departmentIdsManagedBy` are gone, because their tables are. Do not use any of them in a required module.

| Before | Now |
| --- | --- |
| `AssignmentCommands`, `OrganizationLookup.assignmentOn` | Appointments in `employment`; `EmploymentLookup` |
| `ApproverResolver` | `DecisionRouter` |
| `OrganizationLookup.departmentIdsManagedBy` | `ReportingLines.currentDirectReports` |
| `EmployeeRegistration` (used by `recruitment`) | Create a draft, then apply its first appointment |
| `EmployeeDepartures` (used by `lifecycle`) | A status change to `SEPARATED` in `employment` |
| `EmployeeSelfUpdate` | None. Employees send a profile correction request |
| `WorkCalendar` | `WorkSchedules` |
| `LeaveFeed` | `ApprovedLeave` |
| `AttendanceRefresh` | None. Day statuses are calculated when read |
