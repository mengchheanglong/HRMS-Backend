# training: programs, participation and development

**Owner:** Mom Sothireak · **SRS:** 3.11 (TRN-01 to TRN-04) · **Package:** `modules/training`

> **Extra, kept from the first scope** (HRMS16, optional). The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`).

## Data

| Table | Columns |
| --- | --- |
| `training_programs` | `title`, `description`, `trainer`, `location`, `start_date`, `end_date`, `application_deadline`, `capacity int`, `status` |
| `training_participations` | `training_program_id`, `employee_id`, `status`, `applied_at`, `decided_by`, `decided_at`, `decision_reason`, `attended bool`, `completed_on`, certificate file columns nullable. Unique by program and employee |
| `development_activities` | `employee_id`, `title`, `description`, `due_date`, `status`, `training_program_id` nullable, `completed_on`, `note` |

| Enum | Values |
| --- | --- |
| `ProgramStatus` | `DRAFT`, `OPEN`, `CLOSED`, `COMPLETED`, `CANCELLED` |
| `ParticipationStatus` | `APPLIED`, `APPROVED`, `REJECTED`, `WITHDRAWN`, `COMPLETED`, `NOT_COMPLETED` |
| `ActivityStatus` | `ASSIGNED`, `COMPLETED`, `CANCELLED` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/training-programs` | Signed in | List. Employees never see `DRAFT`. Filters: `q`, `status`, `from`, `to`. Sort: `startDate`, `title` | TRN-01, TRN-02 |
| `POST` | `/training-programs` | `training:manage` | Create a draft | TRN-01 |
| `GET` | `/training-programs/{id}` | Signed in | Detail with free places and my participation | TRN-01 |
| `PUT` | `/training-programs/{id}` | `training:manage` | Update | TRN-01 |
| `POST` | `/training-programs/{id}/status` | `training:manage` | Open, close, complete or cancel | TRN-01 |
| `POST` | `/training-programs/{id}/applications` | Own | Apply | TRN-02 |
| `POST` | `/training-programs/{id}/participants` | `training:manage` | Add employees directly as approved | TRN-02 |
| `GET` | `/training-participations` | `training:manage` | List. Filters: `programId`, `employeeId`, `departmentId`, `status`, `from`, `to`. Sort: `appliedAt`, `employeeName` | TRN-04 |
| `POST` | `/training-participations/{id}/approve` | `training:manage` | Approve | TRN-02 |
| `POST` | `/training-participations/{id}/reject` | `training:manage` | Reject; reason required | TRN-02 |
| `POST` | `/training-participations/{id}/result` | `training:manage` | Record attendance and completion | TRN-03 |
| `PUT` | `/training-participations/{id}/certificate` | `training:manage` | Upload a certificate (multipart) | TRN-03 |
| `GET` | `/training-participations/{id}/certificate` | `training:manage` or own | Download the certificate | TRN-03 |
| `GET` | `/me/training` | Own | Own training history | TRN-03 |
| `POST` | `/me/training/{participationId}/withdraw` | Own | Withdraw before the start date | TRN-02 |
| `GET` | `/development-activities` | `training:manage` | List. Filters: `employeeId`, `departmentId`, `status`. Sort: `dueDate` | TRN-04 |
| `POST` | `/development-activities` | `training:manage` | Assign an activity | TRN-04 |
| `PUT` | `/development-activities/{id}` | `training:manage` | Update, complete or cancel | TRN-04 |
| `GET` | `/me/development-activities` | Own | Own activities, not paged | TRN-04 |

## Requests and responses

**`TrainingProgramRequest`**: `title`*, `description`*, `trainer`, `location`, `startDate`*, `endDate`*, `applicationDeadline`, `capacity`* (1-1000); `version`* on update

**`ProgramStatusRequest`**: `status`*, `reason` (required for `CANCELLED`)

**`TrainingProgramResponse`**: request fields plus `id`, `status`, `approvedCount`, `placesLeft`, `myParticipation` (`id`, `status`), `canApply`, `version`

**`AddParticipantsRequest`**: `employeeIds`* (1-200)

**`ParticipationResultRequest`**: `attended`*, `completed`*, `completedOn` (required when completed)

**`ParticipationResponse`**: `id`, `program` (`Ref`), `startDate`, `endDate`, `employee`, `status`, `appliedAt`, `decision`, `attended`, `completedOn`, `certificate` (`FileInfo`)

**`DevelopmentActivityRequest`**: `employeeId`*, `title`*, `description`, `dueDate`*, `trainingProgramId`; update adds `status`*, `completedOn`, `note`, `version`*

## Rules

1. Status moves `DRAFT` → `OPEN` → `CLOSED` → `COMPLETED`. `CLOSED` can go back to `OPEN`. Any status before `COMPLETED` can be cancelled.
2. Employees can apply while the program is `OPEN` and the deadline has not passed.
3. Capacity counts approved participants. Approval locks the program, so the last place is given once. Applications above capacity are allowed and wait.
4. Capacity cannot go below the approved count.
5. A withdrawn or rejected employee may apply again; the same row returns to `APPLIED`.
6. Results can be recorded from the start date. Only a completed participation can have a certificate.
7. HR staff cannot approve their own application.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `PROGRAM_FULL` | No places left at approval |
| 409 | `APPLICATIONS_CLOSED` | Rule 2 |
| 409 | `ALREADY_APPLIED` | |
| 409 | `CAPACITY_TOO_LOW` | Rule 4 |
| 409 | `NOT_COMPLETED` | Certificate for an unfinished participation |

## Integration

- **Uses:** `EmployeeLookup`, `OrganizationLookup`, `UserAccounts`, `AppSettings`, `FileStorage`, `NotificationSender`.
- **Provides:** nothing.
- **Notifies:** `TRAINING_DECIDED`, `TRAINING_REMINDER`, `DEVELOPMENT_ASSIGNED`.

## Acceptance tests

- TRN-02: with one place left, two simultaneous approvals approve one person.
- TRN-03: an employee downloads their own certificate and gets `404` for someone else's.
- TRN-04: filter completed participation by department and period.
