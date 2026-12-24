# attendance: overtime and bulk schedules

**Owner:** Hong Thanbrathna · **SRS v0.4:** ATT-06 · **Specification:** HRMS11, optional · **Package:** `modules/attendance`

> **Extra, kept from the first scope.** The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`).

## Scope

Request and approve overtime. The required attendance day never labels work outside the schedule as overtime; only an approved request here does. This file also keeps the action that gives one schedule to several employees.

## Data

| Table | Columns |
| --- | --- |
| `overtime_requests` | `employee_id`, `work_date`, `start_time`, `end_time`, `hours`, `reason`, `status`, `approver_employee_id` nullable, `decided_by`, `decided_at`, `decision_reason` |

| Enum | Values |
| --- | --- |
| `OvertimeStatus` | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/me/overtime-requests` | Own | Own requests. Filters: `status`, `from`, `to` | ATT-07, SELF-03 |
| `POST` | `/me/overtime-requests` | Own | Request overtime | ATT-06 |
| `POST` | `/me/overtime-requests/{id}/cancel` | Own | Cancel a pending request | ATT-06 |
| `GET` | `/overtime-requests` | `overtime:decide:all`, `:department` or approver | List. Filters: `status`, `departmentId`, `employeeId`, `from`, `to`, `assignedToMe`. Sort: `workDate`, `createdAt` | ATT-06, ATT-07 |
| `POST` | `/overtime-requests/{id}/approve` | `overtime:decide:all` or approver | Approve | ATT-06 |
| `POST` | `/overtime-requests/{id}/reject` | `overtime:decide:all` or approver | Reject; reason required | ATT-06 |
| `POST` | `/schedule-assignments/bulk` | `schedule:manage` | Assign one work pattern to several employees. Replaces `/work-schedules/bulk` | ATT-01 |

## Requests and responses

**`CreateOvertimeRequest`**: `workDate`*, `startTime`*, `endTime`*, `reason`*

**`OvertimeResponse`**: `id`, `employee`, `workDate`, `startTime`, `endTime`, `hours`, `reason`, `status`, `approver` (`Ref`), `decision`, `canDecide`

**`BulkScheduleRequest`**: `employeeIds`* (1-200), `workPatternId`*, `effectiveFrom`*. All succeed or none; errors name the employee.

## Rules

1. Overtime on a workday must be outside scheduled hours. It must not overlap another pending or approved request. Hours are computed by the server, and are more than 0 and at most 12.
2. Overtime can be requested up to 30 days ahead and 7 days back.
3. Only `APPROVED` overtime reaches payroll. An approved request cannot be changed.
4. The decision maker is the same as for leave; use `DecisionRouter`, not a stored approver.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `OVERTIME_OVERLAP` | Overlaps another request |
| 422 | `OVERTIME_DURING_SCHEDULE` | Rule 1 |
| 422 | `OVERTIME_DATE_OUT_OF_RANGE` | Rule 2 |

## Integration

- **Provides:** `OvertimeFeed`, and a `DecisionSource`, so overtime appears in `/decisions`.
- **Notifies:** `OVERTIME_SUBMITTED`, `OVERTIME_DECIDED`.
- **Audits:** decisions.

## Acceptance tests

- ATT-06: an approver cannot approve their own overtime; approving twice returns `INVALID_STATE`.
