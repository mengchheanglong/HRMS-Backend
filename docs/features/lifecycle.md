# lifecycle: onboarding and offboarding

**Owner:** Mom Sothireak · **SRS:** 3.9 (LIFE-01 to LIFE-05) · **Package:** `modules/lifecycle`

> **Extra, kept from the first scope** (HRMS07 and HRMS21, optional). The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`).

## Scope

Checklist templates, checklists and tasks, departures, exit clearance and equipment issued to staff.

## Data

| Table | Columns |
| --- | --- |
| `checklist_templates` | `name`, `type`, `is_default bool`, `active bool`. One default per type |
| `checklist_template_items` | `template_id`, `position int`, `title`, `category`, `default_assignee`, `due_offset_days int` |
| `checklists` | `employee_id`, `type`, `template_id`, `start_date`, `status`, `completed_at`. One `IN_PROGRESS` checklist per employee and type |
| `checklist_tasks` | `checklist_id`, `position`, `title`, `category`, `assignee_user_id` nullable, `due_date`, `status`, `completed_by`, `completed_at`, `waive_reason`, `note` |
| `departures` | `employee_id`, `departure_date`, `type`, `reason`, `status`, `clearance_status`, `cleared_by`, `cleared_at`, `checklist_id`, `access_ended_at`. One `PLANNED` departure per employee |
| `equipment_issues` | `employee_id`, `item_name`, `serial_no`, `issued_on`, `returned_on`, `return_condition`, `note` |

| Enum | Values |
| --- | --- |
| `ChecklistType` | `ONBOARDING`, `OFFBOARDING` |
| `TaskCategory` | `DOCUMENT`, `ORIENTATION`, `EQUIPMENT`, `ACCESS`, `CLEARANCE`, `OTHER` |
| `DefaultAssignee` | `EMPLOYEE`, `MANAGER`, `HR`, `SYSTEM_ADMIN` |
| `ChecklistStatus` | `IN_PROGRESS`, `COMPLETED`, `CANCELLED` |
| `TaskStatus` | `PENDING`, `COMPLETED`, `WAIVED` |
| `DepartureType` | `RESIGNATION`, `TERMINATION`, `CONTRACT_END` |
| `DepartureStatus` | `PLANNED`, `COMPLETED`, `CANCELLED` |
| `ClearanceStatus` | `PENDING`, `CLEARED` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/checklist-templates` | `lifecycle:manage` | List, not paged. Filters: `type`, `active` | LIFE-01 |
| `POST` | `/checklist-templates` | `lifecycle:manage` | Create with items | LIFE-01 |
| `GET` | `/checklist-templates/{id}` | `lifecycle:manage` | Detail | LIFE-01 |
| `PUT` | `/checklist-templates/{id}` | `lifecycle:manage` | Replace details and items | LIFE-01 |
| `GET` | `/checklists` | `lifecycle:manage` | Progress list. Filters: `type`, `status`, `departmentId`, `employeeId`, `overdue`. Sort: `startDate`, `employeeName` | LIFE-03 |
| `POST` | `/checklists` | `lifecycle:manage` | Start onboarding by hand | LIFE-02 |
| `GET` | `/checklists/{id}` | `lifecycle:manage` | Detail with tasks | LIFE-03 |
| `POST` | `/checklists/{id}/tasks` | `lifecycle:manage` | Add a task | LIFE-02 |
| `PUT` | `/checklist-tasks/{id}` | `lifecycle:manage` | Change title, assignee or due date | LIFE-02 |
| `POST` | `/checklist-tasks/{id}/complete` | `lifecycle:manage` or assignee | Mark complete | LIFE-03, LIFE-05 |
| `POST` | `/checklist-tasks/{id}/reopen` | `lifecycle:manage` | Undo completion; reason required | LIFE-03 |
| `POST` | `/checklist-tasks/{id}/waive` | `lifecycle:manage` | Waive; reason required | LIFE-04 |
| `GET` | `/me/checklists` | Own | Own onboarding or offboarding checklists | SELF-04 |
| `GET` | `/me/checklist-tasks` | Signed in | Tasks assigned to me, for any employee. Filter: `status` | LIFE-03 |
| `GET` | `/departures` | `lifecycle:manage` | List. Filters: `status`, `clearanceStatus`, `type`, `from`, `to`. Sort: `departureDate` | LIFE-04 |
| `POST` | `/departures` | `lifecycle:manage` | Record a departure and start offboarding | LIFE-02, LIFE-04 |
| `GET` | `/departures/{id}` | `lifecycle:manage` | Detail with checklist and equipment | LIFE-05 |
| `PUT` | `/departures/{id}` | `lifecycle:manage` | Change date, type or reason while planned | LIFE-04 |
| `POST` | `/departures/{id}/clear` | `lifecycle:manage` | Confirm exit clearance | LIFE-05 |
| `POST` | `/departures/{id}/cancel` | `lifecycle:manage` | Employee stays; reason required | LIFE-04 |
| `GET` | `/equipment` | `lifecycle:manage` | List. Filters: `employeeId`, `returned`, `q` | LIFE-05 |
| `POST` | `/equipment` | `lifecycle:manage` | Record issued equipment | LIFE-05 |
| `POST` | `/equipment/{id}/return` | `lifecycle:manage` | Record a return | LIFE-05 |

## Requests and responses

**`ChecklistTemplateRequest`**: `name`*, `type`*, `isDefault`, `active`, `items`* (1-50: `title`*, `category`*, `defaultAssignee`*, `dueOffsetDays`*); `version`* on update

**`StartChecklistRequest`**: `employeeId`*, `templateId`, `startDate`*

**`TaskRequest`**: `title`*, `category`*, `assigneeUserId`, `dueDate`*; `version`* on update

**`CompleteTaskRequest`**: `note`

**`ChecklistResponse`**: `id`, `employee`, `type`, `startDate`, `status`, `progress` (`total`, `completed`, `waived`, `overdue`), `tasks[]`

**`TaskResponse`**: `id`, `checklistId`, `employee`, `title`, `category`, `assignee` (`Ref`), `dueDate`, `status`, `overdue`, `completedBy`, `completedAt`, `waiveReason`, `note`, `version`

**`DepartureRequest`**: `employeeId`*, `departureDate`* (last day of work), `type`*, `reason`*, `templateId`; update adds `version`* and has no `employeeId`

**`DepartureResponse`**: `id`, `employee`, `departureDate`, `type`, `reason`, `status`, `clearanceStatus`, `clearedBy`, `clearedAt`, `accessEndedAt`, `checklist`, `equipmentOutstanding`, `version`

**`EquipmentRequest`**: `employeeId`*, `itemName`*, `serialNo`, `issuedOn`*, `note` · **`ReturnEquipmentRequest`**: `returnedOn`*, `returnCondition`*

## Rules

1. Tasks are copied from the template, so later template changes do not affect them. For offboarding, a negative offset means days before the departure date.
2. Default assignees resolve to accounts. If there is none, such as a new hire without an account, the task stays unassigned and HR sees a warning.
3. A checklist completes automatically when every task is completed or waived.
4. The job at 23:55 handles planned departures whose date is today or earlier: it records the departure on the employee, ends the assignment, deactivates the account, and sets `access_ended_at` and `COMPLETED`. Unfinished tasks do **not** delay the end of access.
5. HR can still finish tasks and clear the exit after access has ended.
6. Clearance needs every task completed or waived and all equipment returned.
7. `RESIGNATION` maps to status `RESIGNED`, `TERMINATION` to `TERMINATED` and `CONTRACT_END` to `CONTRACT_ENDED`.
8. A departure can be recorded for a past date. Access then ends in the same request.
9. The `ACCESS` task reminds an administrator to create the account during onboarding.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `CHECKLIST_IN_PROGRESS` | One of this type is already open |
| 409 | `DEPARTURE_EXISTS` | One is already planned |
| 409 | `CLEARANCE_BLOCKED` | Rule 6; the error lists what is missing |
| 409 | `EQUIPMENT_RETURNED` | Already returned |
| 422 | `NO_DEFAULT_TEMPLATE` | No template given and no default exists |

## Integration

- **Provides:** `OnboardingStarter`.
- **Uses:** `EmployeeLookup`, `EmployeeDepartures`, `AssignmentCommands`, `ApproverResolver`, `UserAccounts`, `AppSettings`, `NotificationSender`.
- **Notifies:** `TASK_ASSIGNED`, `TASK_DUE`.
- **Audits:** departures, waivers, clearance, equipment.

## Acceptance tests

- LIFE-02: a hire creates a checklist with due dates counted from the hire date.
- LIFE-03: a person cannot complete a task assigned to someone else.
- LIFE-04: after the job runs, the account is refused at once; running it twice changes nothing.
- LIFE-05: clearance fails with one laptop outstanding and succeeds after its return.
