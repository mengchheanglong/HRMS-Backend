# leave: leave types, balances and requests

**Owner:** Hong Thanbrathna · **SRS:** 3.6 (LV-01 to LV-07) · **Package:** `modules/leave`

## Scope

Leave types and entitlements, balances with reservations, requests, decisions, cancellation and a department calendar. Accrual and automatic carry-over are out of scope. No statutory values are assumed.

## Data

| Table | Columns |
| --- | --- |
| `leave_types` | `code` unique, `name`, `category`, `paid bool`, `requires_balance bool`, `default_entitlement_days`, `requires_attachment bool`, `active bool` |
| `leave_balances` | `employee_id`, `leave_type_id`, `year`, `entitled_days`, `reserved_days`, `used_days`. Unique by employee, type and year. Check: `entitled - reserved - used >= 0` and none negative |
| `leave_balance_entries` | `leave_balance_id`, `entry_type`, `days`, `leave_request_id` nullable, `reason`. Append-only. Unique by request, balance and entry type |
| `leave_requests` | `employee_id`, `leave_type_id`, `start_date`, `end_date`, `day_part`, `total_days`, `reason`, `status`, `approver_employee_id` nullable, `decided_by`, `decided_at`, `decision_reason`, `cancelled_by`, `cancelled_at`, `cancel_reason`, attachment file columns nullable |
| `leave_request_days` | `leave_request_id`, `employee_id`, `leave_date`, `covers_am bool`, `covers_pm bool`, `days` (1.00 or 0.50), `active bool`. Partial unique indexes on employee and date for active mornings and for active afternoons |

| Enum | Values |
| --- | --- |
| `LeaveCategory` | `ANNUAL`, `SICK`, `PERSONAL`, `MATERNITY`, `PATERNITY`, `OTHER` |
| `DayPart` | `FULL`, `MORNING`, `AFTERNOON` |
| `LeaveStatus` | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED` |
| `BalanceEntryType` | `GRANT`, `ADJUST`, `RESERVE`, `RELEASE`, `USE`, `RESTORE` |

```mermaid
stateDiagram-v2
  [*] --> PENDING : reserve days
  PENDING --> APPROVED : reserved becomes used
  PENDING --> REJECTED : release
  PENDING --> CANCELLED : employee cancels, release
  APPROVED --> CANCELLED : HR cancels future leave, restore
```

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/leave-types` | Signed in | List, not paged. Filter: `active` | LV-01 |
| `POST` | `/leave-types` | `leave-type:manage` | Create | LV-01 |
| `PUT` | `/leave-types/{id}` | `leave-type:manage` | Update or deactivate | LV-01 |
| `GET` | `/leave-balances` | `leave:read:all` | List. Filters: `year`*, `departmentId`, `employeeId`, `leaveTypeId`. Sort: `employeeName` | LV-01, LV-07 |
| `POST` | `/leave-balances/grant` | `leave-balance:adjust` | Create missing balances for a year from the default entitlements | LV-01 |
| `POST` | `/leave-balances/{id}/adjust` | `leave-balance:adjust` | Change the entitlement; reason required | LV-01 |
| `GET` | `/leave-balances/{id}/entries` | `leave:read:all` | Balance history, not paged | LV-01 |
| `GET` | `/me/leave-balances` | Own | Own balances for a `year` | LV-07, SELF-03 |
| `GET` | `/me/leave-requests` | Own | Own requests. Filters: `status`, `year` | LV-07, SELF-03 |
| `POST` | `/me/leave-requests/preview` | Own | Count days and check rules without saving | LV-03, LV-04 |
| `POST` | `/me/leave-requests` | Own | Submit (multipart, attachment optional) | LV-02 |
| `GET` | `/me/leave-requests/{id}` | Own | Own request detail | LV-07 |
| `POST` | `/me/leave-requests/{id}/cancel` | Own | Cancel a pending request | LV-06 |
| `GET` | `/leave-requests` | `leave:read:all`, `:department` or approver | List. Filters: `status`, `departmentId`, `employeeId`, `leaveTypeId`, `from`, `to`, `assignedToMe`. Sort: `startDate`, `createdAt` | LV-05, LV-07 |
| `GET` | `/leave-requests/{id}` | `leave:read:all`, approver or own | Detail with balance after approval | LV-05 |
| `GET` | `/leave-requests/{id}/attachment` | `leave:read:all`, approver or own | Download the attachment | LV-02 |
| `POST` | `/leave-requests/{id}/approve` | `leave:decide:all` or approver | Approve | LV-05, LV-06 |
| `POST` | `/leave-requests/{id}/reject` | `leave:decide:all` or approver | Reject; reason required | LV-05, LV-06 |
| `POST` | `/leave-requests/{id}/cancel` | `leave:cancel-approved` | Cancel approved future leave; reason required | LV-06 |
| `GET` | `/leave-calendar` | `leave:read:all` or `:department` | Pending and approved leave, not paged. `from`*, `to`* (up to 62 days), `departmentId` | LV-07 |

## Requests and responses

**`LeaveTypeRequest`**: `code`*, `name`*, `category`*, `paid`*, `requiresBalance`*, `defaultEntitlementDays`* (0-366, steps of 0.5), `requiresAttachment`; `version`* and `active`* on update

**`CreateLeaveRequest`** (part `data`; optional part `file`): `leaveTypeId`*, `startDate`*, `endDate`*, `dayPart`* (a half-day needs one date), `reason`* (up to 500)

**`LeavePreviewResponse`**: `totalDays`, `days[]` (`date`, `kind`, `days`), `balances[]` (`year`, `available`, `afterRequest`), `problems[]` (error codes)

**`LeaveRequestResponse`**: `id`, `employee`, `leaveType` (`id`, `name`, `paid`), `startDate`, `endDate`, `dayPart`, `totalDays`, `reason`, `status`, `approver`, `decision`, `cancellation` (`Decision`), `attachment` (`FileInfo`), `submittedAt`, `canDecide`, `canCancel`. The detail also has `balances[]` (`year`, `available`, `afterApproval`) and `departmentAbsences[]` (`LeaveCalendarItem` for the same dates), so an approver without the manager role can decide

**`LeaveBalanceResponse`**: `id`, `employee`, `leaveType`, `year`, `entitledDays`, `reservedDays`, `usedDays`, `availableDays`

**`GrantBalancesRequest`**: `year`*. Returns `{ "created": 12, "skipped": 88 }`.

**`AdjustBalanceRequest`**: `entitledDays`*, `reason`*

**`LeaveCalendarItem`**: `requestId`, `employee`, `startDate`, `endDate`, `dayPart`, `status`. It has no leave type or reason.

## Rules

1. Only `WORKDAY` dates from `WorkCalendar` count. Holidays and days off add 0. A request with 0 days is refused.
2. A request cannot overlap a pending or approved one. A morning and an afternoon on one date do not overlap.
3. Available days are `entitled - reserved - used`. When the type requires a balance, the request must fit.
4. A request across two years reserves days in each year's balance.
5. Leave can start up to `leave.max-backdate-days` in the past.
6. Submitting, deciding and cancelling lock the request, then its balances in a fixed order, and write a balance entry in the same transaction. The unique entry per request is the final guard for "exactly once".
7. Approval re-checks that the days are still workdays. If the count has changed, it returns `LEAVE_DAYS_CHANGED`, and the employee submits again.
8. Approval marks reserved days as used. Rejection or cancellation releases them. HR cancellation of approved leave restores them and is allowed only while the start date is in the future.
9. Nobody decides or cancels their own request as an approver or as HR.
10. An entitlement cannot go below reserved plus used days.
11. A type that is in use can be deactivated, but its `paid` and `requiresBalance` values cannot change.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `LEAVE_OVERLAP` | Rule 2 |
| 409 | `INSUFFICIENT_BALANCE` | Rule 3; the error includes the available days |
| 409 | `LEAVE_ALREADY_STARTED` | HR cancels leave that has started |
| 409 | `LEAVE_DAYS_CHANGED` | Rule 7 |
| 409 | `LEAVE_TYPE_IN_USE` | Rule 11 |
| 422 | `NO_WORKING_DAYS` | Rule 1 |
| 422 | `NO_WORK_SCHEDULE` | The employee has no schedule for these dates |
| 422 | `ATTACHMENT_REQUIRED` | The type needs a document |
| 422 | `HALF_DAY_SINGLE_DATE` | A half-day over several dates |

## Integration

- **Provides:** `LeaveFeed`.
- **Uses:** `EmployeeLookup`, `OrganizationLookup`, `ApproverResolver`, `WorkCalendar`, `AttendanceRefresh`, `AppSettings`, `UserAccounts`, `FileStorage`, `NotificationSender`.
- **Notifies:** `LEAVE_SUBMITTED`, `LEAVE_DECIDED`, `LEAVE_CANCELLED`. The text never includes the leave type or reason.
- **Audits:** types, entitlement changes, decisions, cancellations.

## Acceptance tests

- LV-03: Friday to Tuesday with a Monday holiday and a Monday-to-Friday schedule counts 2 days.
- LV-04: with 5 days available and 4 pending, a request for 2 is refused.
- LV-06: 5 available, submit 2, approve: 3 remain. Two simultaneous approvals deduct once.
- LV-06: cancelling approved future leave returns the days once.
- LV-05: the approver on leave falls back to HR; self-approval returns `403`.
- LV-07: a manager's calendar shows no reasons and no other department.
