# organization: departments, positions and assignments

**Owner:** Khemrak Pasey · **SRS:** 3.3 (ORG-01 to ORG-04) · **Package:** `modules/organization`

## Scope

Departments, positions with job descriptions, department managers, effective-dated employee assignments and the organization tree. It also decides who approves an employee's requests.

## Data

| Table | Columns |
| --- | --- |
| `departments` | `code varchar(20)` unique, `name`, `description`, `parent_id` nullable, `manager_employee_id` nullable, `archived_at` |
| `positions` | `department_id`, `title`, `job_description text`, `archived_at`; title unique within a department |
| `employee_assignments` | `employee_id`, `department_id`, `position_id`, `approver_employee_id` nullable, `effective_from`, `effective_to`, `reason`, `promotion_request_id` nullable unique. Date ranges cannot overlap for one employee |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/departments` | Signed in | List, not paged. Filters: `q`, `archived` (default false) | ORG-01 |
| `POST` | `/departments` | `organization:write` | Create | ORG-01 |
| `GET` | `/departments/{id}` | Signed in | Detail with manager and active staff count | ORG-01 |
| `PUT` | `/departments/{id}` | `organization:write` | Update, including manager and parent | ORG-01 |
| `POST` | `/departments/{id}/archive` | `organization:write` | Archive | ORG-01, ORG-04 |
| `POST` | `/departments/{id}/restore` | `organization:write` | Undo archive | ORG-01 |
| `GET` | `/positions` | Signed in | List, not paged. Filters: `departmentId`, `q`, `archived` | ORG-01 |
| `POST` | `/positions` | `organization:write` | Create | ORG-01 |
| `GET` | `/positions/{id}` | Signed in | Detail with job description | ORG-01 |
| `PUT` | `/positions/{id}` | `organization:write` | Update | ORG-01 |
| `POST` | `/positions/{id}/archive` | `organization:write` | Archive | ORG-01, ORG-04 |
| `POST` | `/positions/{id}/restore` | `organization:write` | Undo archive | ORG-01 |
| `GET` | `/employee-assignments` | `employee:read:all` or `:department` | History of one employee, newest first. `employeeId`* | ORG-02 |
| `POST` | `/employee-assignments` | `organization:write` | Reassign directly, for corrections and reorganizations | ORG-02 |
| `GET` | `/organization-tree` | Signed in | Department tree with managers; `includePositions` | ORG-03 |

## Requests and responses

**`DepartmentRequest`**: `code`* (2-20, uppercase letters, digits, `-`), `name`* (up to 160), `description`, `parentId`, `managerEmployeeId`; `version`* on update

**`DepartmentResponse`**: request fields plus `id`, `manager` (`Ref`), `parent` (`Ref`), `activeStaffCount`, `archived`, `version`

**`PositionRequest`**: `departmentId`*, `title`* (up to 160), `jobDescription`; `version`* on update. The department cannot change after creation.

**`AssignmentRequest`**: `employeeId`*, `departmentId`*, `positionId`*, `approverEmployeeId`, `effectiveFrom`*, `reason`*

**`AssignmentResponse`**: `id`, `employee`, `department`, `position`, `approver`, `effectiveFrom`, `effectiveTo`, `reason`, `promotionRequestId`

**`DepartmentNode`**: `id`, `code`, `name`, `manager`, `staffCount`, `positions[]`, `children[]`

## Rules

1. A new assignment closes the current one the day before it starts. Past assignments are never edited.
2. `effectiveFrom` must be after the current assignment's start and cannot be before the hire date.
3. A department cannot be its own ancestor.
4. Archiving is blocked while a department has active assignments, active positions or active child departments, or a position has active assignments. The error returns the counts.
5. A department manager must be an active employee. Setting one does not grant the `DEPARTMENT_MANAGER` role; an administrator does that. The response includes `managerHasRole` so the screen can warn HR.
6. Use a promotion request for promotions and transfers. The direct endpoint is for setup and corrections, and it is audited.
7. The approver rule is in [module-interfaces.md](../module-interfaces.md#organization).

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `HAS_ACTIVE_ASSIGNMENTS` | Archive is blocked by staff |
| 409 | `HAS_ACTIVE_CHILDREN` | Archive is blocked by positions or child departments |
| 409 | `ASSIGNMENT_OVERLAP` | Dates clash with an existing assignment |
| 422 | `DEPARTMENT_CYCLE` | Rule 3 |
| 422 | `POSITION_NOT_IN_DEPARTMENT` | |

## Integration

- **Provides:** `OrganizationLookup`, `ApproverResolver`, `AssignmentCommands`, `DepartmentScopeProvider`.
- **Uses:** `EmployeeLookup`, `LeaveFeed` (approver on leave).
- **Audits:** department and position changes, manager changes, every assignment.

## Acceptance tests

- ORG-02: a new assignment closes the old one with no gap or overlap; two at once leave exactly one.
- ORG-03: the tree shows three levels, and an archived department is hidden.
- ORG-04: archiving with one active employee fails; after reassignment it succeeds.
- The approver falls back to the department manager, then to HR.
