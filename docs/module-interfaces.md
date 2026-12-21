# Module interfaces

A module may use another module only through the types listed here. They live in `com.kit.hrms.modules.<module>.api` and are created in the foundation step, so every consumer can compile and mock them from the first week.

Rules:

- Interfaces return immutable `record` refs, never entities or DTOs.
- Adding a method is safe. Changing or removing one needs approval from every consumer.
- Implementations are package-private beans that depend on their own repositories, or on other `api` interfaces. They never depend on the module's main service.
- Calls join the caller's transaction, so the whole operation commits or rolls back together.
- A missing record throws `ResourceNotFoundException` unless the return type is `Optional`.
- Enums used in a ref, such as `EmployeeStatus`, live in the same `api` package.

## 1. Interfaces

### auth

```java
public interface UserAccounts {
    Optional<UserRef> findByEmployeeId(UUID employeeId);
    Set<UUID> findActiveUserIdsWithPermission(String permission);
    void deactivateByEmployeeId(UUID employeeId, String reason);   // no effect if already inactive
}
public record UserRef(UUID id, String username, UUID employeeId, boolean active) {}
```

Used by: `employee`, `lifecycle`, and every module that notifies an employee or HR.

### employee

```java
public interface EmployeeLookup {
    EmployeeRef get(UUID employeeId);
    Map<UUID, EmployeeRef> getAll(Collection<UUID> employeeIds);
    List<EmployeeRef> findEmployedBetween(LocalDate from, LocalDate to);
}
public record EmployeeRef(UUID id, String staffNo, String fullName, String workEmail,
        EmployeeStatus status, EmploymentType employmentType,
        LocalDate hireDate, LocalDate departureDate) {}

public interface EmployeeRegistration {
    UUID register(RegisterEmployeeCommand command);    // creates the employee and first assignment
}
public record RegisterEmployeeCommand(String fullName, String khmerName, String personalEmail,
        String phone, LocalDate hireDate, EmploymentType employmentType,
        UUID departmentId, UUID positionId, UUID approverEmployeeId) {}

public interface EmployeeDepartures {
    void recordDeparture(UUID employeeId, LocalDate departureDate, EmployeeStatus status, String reason);
}

public interface EmployeeSelfUpdate {
    EmployeeContact getContact(UUID employeeId);
    EmployeeContact updateContact(UUID employeeId, UpdateContactCommand command);
}
public record EmployeeContact(String personalEmail, String phone, String address,
        List<EmergencyContactRef> emergencyContacts, long version) {}
public record EmergencyContactRef(String name, String relationship, String phone) {}
public record UpdateContactCommand(String personalEmail, String phone, String address,
        List<EmergencyContactRef> emergencyContacts, long version) {}
```

Used by: `EmployeeLookup` by every module with employee data, `EmployeeRegistration` by `recruitment`, `EmployeeDepartures` by `lifecycle`, `EmployeeSelfUpdate` by `selfservice`.

### organization

```java
public interface OrganizationLookup {
    DepartmentRef getDepartment(UUID departmentId);
    PositionRef getPosition(UUID positionId);
    AssignmentRef assignmentOn(UUID employeeId, LocalDate date);
    Set<UUID> departmentIdsManagedBy(UUID employeeId);
    List<UUID> employeeIdsInDepartment(UUID departmentId, LocalDate date);
}
public record DepartmentRef(UUID id, String code, String name, UUID managerEmployeeId, boolean archived) {}
public record PositionRef(UUID id, String title, UUID departmentId, boolean archived) {}
public record AssignmentRef(UUID id, UUID employeeId, UUID departmentId, UUID positionId,
        UUID approverEmployeeId, LocalDate effectiveFrom, LocalDate effectiveTo) {}

public interface ApproverResolver {
    Optional<UUID> resolveApprover(UUID employeeId, LocalDate date);   // empty means HR decides
}

public interface AssignmentCommands {
    UUID changeAssignment(ChangeAssignmentCommand command);    // closes the current one, opens the next
    void endAssignment(UUID employeeId, LocalDate lastDay);    // called when an employee departs
}
public record ChangeAssignmentCommand(UUID employeeId, UUID departmentId, UUID positionId,
        UUID approverEmployeeId, LocalDate effectiveFrom, String reason, UUID promotionRequestId) {}
```

Used by: `employee`, `attendance`, `leave`, `promotion`, `performance`, `recruitment`. `security.AccessScope` calls `departmentIdsManagedBy` through a small `DepartmentScopeProvider` interface that `organization` implements.

**Approver rule.** The approver is `approverEmployeeId` on the assignment, or the department manager when it is empty. The result is empty when that person is the requester, is inactive, or is on approved leave today. HR can always decide a pending request, except their own.

### contract

```java
public interface ContractLookup {
    Optional<ContractRef> activeContract(UUID employeeId, LocalDate date);
    ContractRef get(UUID contractId);
}
public record ContractRef(UUID id, String contractNo, UUID employeeId, ContractType type,
        LocalDate startDate, LocalDate endDate, ContractStatus status) {}
```

Used by: `payroll`, `selfservice`.

### attendance

```java
public interface WorkCalendar {
    List<WorkDay> days(UUID employeeId, LocalDate from, LocalDate to);   // one entry per calendar day
}
public record WorkDay(LocalDate date, DayKind kind, LocalTime start, LocalTime end) {}
public enum DayKind { WORKDAY, HOLIDAY, OFF }

public interface OvertimeFeed {
    List<ApprovedOvertime> approvedBetween(Collection<UUID> employeeIds, LocalDate from, LocalDate to);
}
public record ApprovedOvertime(UUID requestId, UUID employeeId, LocalDate date, BigDecimal hours) {}
```

```java
public interface AttendanceRefresh {
    void recompute(UUID employeeId, Collection<LocalDate> dates);   // leave was approved or cancelled
}
```

`HOLIDAY` is returned only when the date would otherwise be a workday. Used by: `WorkCalendar` by `leave`, `payroll` and `selfservice`; `OvertimeFeed` by `payroll`; `AttendanceRefresh` by `leave`.

### leave

```java
public interface LeaveFeed {
    List<LeaveDay> approvedDays(Collection<UUID> employeeIds, LocalDate from, LocalDate to);
}
public record LeaveDay(UUID leaveRequestDayId, UUID employeeId, LocalDate date,
        BigDecimal fraction, boolean paid) {}          // fraction is 1.0 or 0.5
```

Used by: `attendance`, `organization` (approver absence), `payroll`.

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

### administration

```java
public interface AppSettings {
    String getString(String key);
    int getInt(String key);
    BigDecimal getDecimal(String key);
}
```

Used by: any module with a configurable value. Keys and defaults are listed in [administration](features/administration.md#settings).

### notification

```java
public interface NotificationSender {
    void send(NotificationCommand command);
}
public record NotificationCommand(String eventKey, NotificationType type, Set<UUID> recipientUserIds,
        String title, String body, String linkPath) {}
```

Used by: every module. `eventKey` identifies the event, for example `leave.decided:<requestId>`. The pair `(eventKey, recipient)` is unique, so sending twice delivers once (NOT-03). Notifications are stored after the caller's transaction commits. Never include salary, scores, leave reasons or document contents.

## 2. Notification types

| Type | Sent by | Recipient | Event key |
| --- | --- | --- | --- |
| `LEAVE_SUBMITTED` | leave | Approver, or HR when there is none | `leave.submitted:<id>` |
| `LEAVE_DECIDED` | leave | Requester | `leave.decided:<id>` |
| `LEAVE_CANCELLED` | leave | Approver if the employee cancelled; employee if HR did | `leave.cancelled:<id>` |
| `OVERTIME_SUBMITTED` | attendance | Approver or HR | `overtime.submitted:<id>` |
| `OVERTIME_DECIDED` | attendance | Requester | `overtime.decided:<id>` |
| `CONTRACT_EXPIRING` | contract | HR | `contract.expiring:<id>:<days>` |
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
| `DOCUMENT_REQUEST_SUBMITTED` | selfservice | HR | `docreq.submitted:<id>` |
| `DOCUMENT_REQUEST_DECIDED` | selfservice | Requester | `docreq.decided:<id>:<status>` |
| `ANNOUNCEMENT` | notification | Selected staff | `announcement:<id>` |

"HR" and "payroll officers" are resolved with `findActiveUserIdsWithPermission` and the permission needed for the next action, for example `leave:decide:all`.

## 3. Shared services in `common`

```java
public interface AuditRecorder { void record(AuditEntry entry); }
public record AuditEntry(String action, String recordType, UUID recordId, UUID subjectEmployeeId,
        Map<String, Object> before, Map<String, Object> after, String reason) {}

public interface FileStorage {
    StoredFile store(FileCategory category, MultipartFile file);   // validates, then stores under a random key
    StoredFile store(FileCategory category, String fileName, String contentType, byte[] content);
    InputStream open(String storageKey);
    void delete(String storageKey);
}
public record StoredFile(String storageKey, String fileName, String contentType, long sizeBytes, String sha256) {}
```

Modules save the `StoredFile` values in their own table and expose their own download endpoint, because only they know who may read the file. If the database transaction rolls back, the stored file is deleted.

Audit action names are `<module>.<verb>`, for example `leave.approved`. For `compensation.*` and `payroll.*`, `before` and `after` hold changed field names only, because system administrators can read the audit log but not salaries.
