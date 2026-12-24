# organization: units, positions and reporting lines (HRMS02)

**Owner:** Khemrak Pasey · **Requirements:** FR-HRMS-02-01 to 02-05, IR-HRMS-04 · **Package:** `modules/organization`

## Scope

The unit tree, the position list and the direct reporting lines. The reporting line, not the unit, decides whom a supervisor sees and who decides a request. The code and the API say `department`; the screens say "Unit".

## Data

| Table | Columns |
| --- | --- |
| `departments` | `external_id` unique (`org_...`), `code varchar(40)` unique ignoring case, `name varchar(160)`, `parent_id` nullable, `status` (`ACTIVE`, `INACTIVE`), `revision`, `wire_updated_at` |
| `positions` | `code varchar(40)` unique ignoring case, `title varchar(160)`, `status` (`ACTIVE`, `INACTIVE`). A position does not belong to a unit |
| `reporting_lines` | `employee_id`, `supervisor_employee_id`, `started_on`, `ended_on` nullable, `reason`. Partial unique index: one open line per employee |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/departments` | Signed in | Units for lists and pickers. Filters: `status`, `q`. Not paged | 02-01 |
| `GET` | `/organization-tree` | `organization:write` | The tree with employee counts | 02-01 |
| `POST` | `/departments` | `organization:write` | Create a unit | 02-01 |
| `PUT` | `/departments/{id}` | `organization:write` | Rename, recode or move | 02-01, 02-02 |
| `GET` | `/departments/{id}/usage` | `organization:write` | What blocks deactivation: active child units, current appointments | 02-02 |
| `POST` | `/departments/{id}/deactivate` | `organization:write` | Deactivate an unused unit | 02-02 |
| `POST` | `/departments/{id}/activate` | `organization:write` | Activate again | 02-01 |
| `GET` | `/positions` | Signed in | Positions. Filters: `status`, `q`. Not paged | 02-03 |
| `POST` | `/positions` | `organization:write` | Create a position | 02-03 |
| `PUT` | `/positions/{id}` | `organization:write` | Change code or title | 02-03 |
| `POST` | `/positions/{id}/deactivate` | `organization:write` | Deactivate an unused position | 02-03 |
| `POST` | `/positions/{id}/activate` | `organization:write` | Activate again | 02-03 |
| `GET` | `/reporting-lines` | `organization:write` | Current lines. Filters: `employeeId`, `supervisorEmployeeId`, `includeEnded` | 02-04 |
| `POST` | `/reporting-lines` | `organization:write` | Assign or replace the supervisor | 02-04, 02-05 |
| `POST` | `/reporting-lines/{id}/end` | `organization:write` | End a line without a successor | 02-04, 02-05 |

## Requests and responses

**`DepartmentRequest`**: `code`* (1-40), `name`* (1-160), `parentId`; `version`* on update · **`DepartmentResponse`**: `id`, `externalId`, `code`, `name`, `parentId`, `status`, `revision`, `version`

**`PositionRequest`**: `code`*, `title`*; `version`* on update · **`PositionResponse`**: `id`, `code`, `title`, `status`, `version`

**`ReportingLineRequest`**: `employeeId`*, `supervisorEmployeeId`*, `startedOn`* (not in the future), `reason`* · **`EndReportingLineRequest`**: `endedOn`*, `reason`*

**`ReportingLineResponse`**: `id`, `employee`, `supervisor` (`EmployeeSummary`), `supervisorEligible`, `startedOn`, `endedOn`, `reason`, `movedItems` (number of pending items that changed hands; only in the answer to a change)

## Rules

1. A change of a unit's code, name, parent or status raises the revision of that unit only.
2. The parent must exist, be active, and be neither the unit itself nor one of its descendants. Moves lock the tree and check again before saving, so two moves at once cannot build a cycle.
3. A unit is in use when it has an active child unit, or a current appointment of an `ACTIVE` or `INACTIVE` employee. A `SEPARATED` employee does not block it.
4. A code stays taken when its unit or position is inactive. Nothing is deleted.
5. A new position title raises the revision of every employee whose published title changes, in one transaction, through `EmployeePublication`.
6. A position grants no role and no permission.
7. Both people on a line are registered, and the supervisor is `ACTIVE`. Nobody supervises themselves, directly or through a chain.
8. A replacement ends the old line and starts the new one in one transaction.
9. A line does not create the `SUPERVISOR` role. A supervisor without the role is listed for HR attention, and the items go to HR.
10. Pending items are never copied to a person. The decision maker is derived from the current line when a list is read and again when a decision is saved, so a new line moves the items at once. See [security.md](../security.md#6-who-decides).

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `DUPLICATE` | The code exists |
| 409 | `UNIT_IN_USE`, `POSITION_IN_USE` | Rule 3; the answer lists what blocks |
| 422 | `HIERARCHY_CYCLE`, `REPORTING_CYCLE` | Rules 2 and 7 |
| 422 | `SUPERVISOR_NOT_ELIGIBLE` | The supervisor is not `ACTIVE` |

## Integration

- **Provides:** `OrganizationLookup`, `ReportingLines`, `DecisionRouter`, `UnitProjectionSource`, and an `AttentionSource`.
- **Uses:** `EmployeeLookup`, `EmployeePublication`, `EmploymentLookup`, `UserAccounts`.
- **Audits:** units, positions and reporting lines.

## Acceptance tests

- FR-HRMS-02-01: renaming the child unit gives it revision 2 and leaves the parent at 1.
- FR-HRMS-02-02: two parallel moves that would form a cycle: only one is saved.
- FR-HRMS-02-03: a changed title appears in the directory with a higher revision; a position called "HR Officer" gives no access.
- FR-HRMS-02-04: a replacement leaves one open line and keeps the old one.
- FR-HRMS-02-05: when the supervisor becomes `INACTIVE`, the pending request is refused to them and appears in the HR queue.
