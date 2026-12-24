# leave: leave types, ledger, requests and availability (HRMS10)

**Owner:** Hong Thanbrathna · **Requirements:** FR-HRMS-10-01 to 10-08, IR-HRMS-08, 09 · **Package:** `modules/leave`

> The ledger, approval and availability code needs a second reviewer besides the owner. See [module-ownership.md](../module-ownership.md#6-shared-files).

## Scope

Leave types, an exact balance ledger, requests, one decision, cancellation, and the availability window that AMS reads. All types and quantities are fictional; every screen that shows a type says "Demonstration policy, not an official entitlement". Accrual, carry-over, partial cancellation, hourly leave and two-level approval are out of scope.

The leave calendar and bulk openings are extras: [calendar](leave-calendar.md).

## Data

| Table | Columns |
| --- | --- |
| `leave_types` | `code varchar(40)` unique, `name`, `balance_tracked`, `confidential`, `status` (`ACTIVE`, `INACTIVE`) |
| `leave_ledger_entries` | `employee_id`, `leave_type_id`, `leave_year`, `kind`, `quantity numeric(6,2)` signed, `leave_request_id` nullable, `reason`. Append-only. Unique: one `OPENING` per employee, type and year; one `DEBIT` and one `REVERSAL` per request |
| `leave_balance_locks` | `employee_id`, `leave_type_id`, `leave_year`. One row to lock per balance; it holds no quantity |
| `leave_requests` | `external_id` unique (`lve_...`), `request_key` unique with the employee, `employee_id`, `leave_type_id`, `start_date`, `end_date`, `day_part`, `quantity`, `approver_note`, `private_reason`, `state`, `decided_by`, `decided_at`, `decision_reason`, `takeover_reason` |
| `leave_request_halves` | `leave_request_id`, `employee_id`, `leave_date`, `half` (1 or 2), `active`. Partial unique index on employee, date and half where active: the final guard against overlap |
| `leave_cancellations` | `leave_request_id`, `requested_by`, `direct bool`, `reason`, `state`, `decided_by`, `decided_at`, `decision_reason`, `takeover_reason`. Partial unique index: one pending per request |
| `availability_windows` | `external_id` unique (`avl_...`), `leave_request_id` unique, `employee_id`, `start_at`, `end_at`, `status`, `revision`, `wire_updated_at`, `shared bool` |

| Enum | Values |
| --- | --- |
| `DayPart` | `FULL`, `FIRST_HALF`, `SECOND_HALF` |
| `LeaveState` | `PENDING`, `APPROVED`, `REJECTED`, `WITHDRAWN`, `CANCELLED` |
| `LedgerKind` | `OPENING`, `ADJUSTMENT`, `DEBIT`, `REVERSAL` |
| `CancellationState` | `PENDING`, `ACCEPTED`, `DECLINED` |
| `AvailabilityStatus` | `UNAVAILABLE`, `CANCELLED` |

```mermaid
stateDiagram-v2
  [*] --> PENDING : balance and availability unchanged
  PENDING --> APPROVED : debit and window
  PENDING --> REJECTED : reason
  PENDING --> WITHDRAWN : by the employee
  APPROVED --> CANCELLED : reversal, window cancelled
```

| Demonstration type | Tracked | Opening per year | Confidential |
| --- | --- | --- | --- |
| `DEMO-ANNUAL` | Yes | 10.00 | No |
| `DEMO-PERSONAL` | Yes | 3.00 | No |
| `DEMO-PRIVATE` | Yes | 5.00 | Yes |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/leave-types` | Signed in | List, not paged. Employees get active types; supervisors get no confidential ones except as an employee | 10-01 |
| `POST` | `/leave-types` | `leave-type:manage` | Create | 10-01 |
| `PUT` | `/leave-types/{id}` | `leave-type:manage` | Update | 10-01 |
| `POST` | `/leave-types/{id}/deactivate` | `leave-type:manage` | Stop new requests | 10-01 |
| `GET` | `/leave-balances` | `leave:read:all` | Balances. Filters: `year`*, `employeeId`, `departmentId`, `leaveTypeId`. Sort: `employeeName` | 10-02, 10-08 |
| `GET` | `/leave-ledger` | `leave:read:all` | Entries of `employeeId`*, `leaveTypeId`*, `year`*, not paged | 10-02 |
| `POST` | `/leave-ledger/openings` | `leave-balance:adjust` | Record an opening | 10-02 |
| `POST` | `/leave-ledger/adjustments` | `leave-balance:adjust` | Add or subtract; reason required | 10-02 |
| `GET` | `/me/leave-balances` | Own | Own balances of a `year` | 10-08, 12-03 |
| `GET` | `/me/leave-ledger` | Own | Own entries. `leaveTypeId`*, `year`* | 10-08 |
| `POST` | `/me/leave-requests/preview` | Own | Quantity and problems, nothing saved | 10-03 |
| `GET` | `/me/leave-requests` | Own | Own requests. Filters: `year`, `state` | 10-08, 12-03 |
| `POST` | `/me/leave-requests` | Own | Submit | 10-03 |
| `GET` | `/me/leave-requests/{id}` | Own | Own detail | 10-08 |
| `POST` | `/me/leave-requests/{id}/withdraw` | Own | Withdraw a pending one | 10-06 |
| `POST` | `/me/leave-requests/{id}/cancellation` | Own | Ask to cancel approved leave before it starts | 10-07 |
| `GET` | `/leave-requests` | `leave:read:all` or `:team` | Requests in scope. Filters: `state`, `employeeId`, `departmentId` (HR), `leaveTypeId`, `from`, `to`, `assignedToMe`. Sort: `startDate`, `submittedAt` | 10-04, 10-08 |
| `GET` | `/leave-requests/{id}` | `leave:read:all` or `:team` | Detail for a decision | 10-04 |
| `POST` | `/leave-requests/{id}/approve` | Decision maker | Approve with the quantity shown | 10-05 |
| `POST` | `/leave-requests/{id}/reject` | Decision maker | Reject; reason required | 10-06 |
| `POST` | `/leave-requests/{id}/cancel` | `leave:cancel-approved` | HR cancels directly, also after the start; reason required | 10-07 |
| `GET` | `/leave-cancellations` | `leave:read:all` or `:team` | Cancellation requests in scope. Filters: `state`, `assignedToMe` | 10-07 |
| `POST` | `/leave-cancellations/{id}/accept` | Decision maker | Accept | 10-07 |
| `POST` | `/leave-cancellations/{id}/decline` | Decision maker | Decline; reason required | 10-07 |

"Decision maker" is defined in [security.md](../security.md#6-who-decides).

## Requests and responses

**`LeaveTypeRequest`**: `code`*, `name`*, `balanceTracked`*, `confidential`*; `version`* on update

**`LedgerEntryRequest`**: `employeeId`*, `leaveTypeId`*, `year`*, `quantity`* (decimal string, two places), `reason`*

**`CreateLeaveRequest`**: `requestKey`* (UUID, one per form), `leaveTypeId`*, `startDate`*, `endDate`*, `dayPart`*, `approverNote` (up to 500), `privateReason` (up to 500). The preview takes the same fields without the key and the texts

**`LeavePreviewResponse`**: `quantity`, `days[]` (`date`, `kind`, `quantity`), `balance`, `balanceAfter`, `problems[]` (error codes)

**`ApproveLeaveRequest`**: `version`*, `expectedQuantity`*, `takeoverReason`

**`LeaveRequestResponse`**: `id`, `employee`, `leaveType` (`Ref`; null and `confidential: true` when hidden), `startDate`, `endDate`, `dayPart`, `quantity`, `approverNote`, `state`, `decision`, `cancellation`, `submittedAt`, `routedTo` (`SUPERVISOR` or `HR`), `routeReason`, `canDecide`, `canWithdraw`, `canRequestCancellation`, `version`. `privateReason` only for the employee and officers with `leave:confidential`. The detail for a decision adds `currentQuantity`, `balanceSufficient` and `teamLeave[]` (name and dates only)

**`LeaveBalanceResponse`**: `id`, `employee`, `leaveType`, `year`, `availableDays` (the balance), `requested`, `used`, `opening`, `adjusted`

**`LedgerEntryResponse`**: `id`, `kind`, `quantity`, `leaveRequestId`, `actor`, `reason`, `createdAt`

## Quantity and window

Each scheduled work date counts `1.00`. A half day counts `0.50`, needs a single date with two scheduled intervals, and means the first or the second interval. Other dates count 0. Nothing is rounded.

| Approved leave | Window starts (inclusive) | Window ends (exclusive) |
| --- | --- | --- |
| Full days A to B | A, 00:00 campus time | The day after B, 00:00 campus time |
| First half of A | First interval start | First interval end |
| Second half of A | Second interval start | Second interval end |

One request gives one window, also across a weekend. The times are fixed at approval.

## Rules

1. The balance is the sum of the ledger. It is never stored as a number and never negative for a tracked type. A mistake is corrected with a new entry.
2. `balance_tracked` and `confidential` cannot change after the first request of a type. A used type is deactivated, not deleted.
3. A request stays in one calendar year, starts at most 30 days back, has a schedule for every date, a quantity above 0, and for a tracked type an opening and enough balance. `PENDING` requests reserve nothing.
4. Overlap is checked by half days across all types against `PENDING` and `APPROVED` requests, under a lock on the employee.
5. **Approval** is one transaction. Lock the employee, then the balance. Check again: the request is `PENDING` with the same version, the employee is `ACTIVE`, the actor is the decision maker now, there is no overlap, and the balance is enough. Recalculate the quantity; if it differs from `expectedQuantity`, save nothing. Then save the state, one `DEBIT`, one window (`UNAVAILABLE`, revision 1) and the audit event together.
6. **Cancellation** is one transaction: `CANCELLED`, one `REVERSAL` equal to the debit, the same window as `CANCELLED` with the next revision and unchanged times, and the audit event. Only whole requests can be cancelled. Until then the leave, debit and window stay.
7. The employee asks for a cancellation until the day before the start. Once the leave has started, HR decides.
8. A window is `shared` when the employee's scheduling flag is on at approval. Turning the flag on later shares windows that have not ended, without a new revision. A shared window stays shared, so AMS sees the cancellation.
9. A confidential request or cancellation is visible before the decision only to officers with `leave:confidential`, also in counts. Without any such officer it waits. After approval others see "On leave" and the dates.
10. A repeated decision by the same authorized person returns the result already reached, with no second effect. The access checks run first, so nobody else learns the result.
11. Nobody decides, adjusts or cancels for themselves.
12. A failed notice never undoes a decision.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `LEAVE_OVERLAP` | Rule 4 |
| 409 | `INSUFFICIENT_BALANCE` | Also for an adjustment below zero |
| 409 | `LEAVE_QUANTITY_CHANGED` | Rule 5; the answer has the new quantity |
| 409 | `NOT_DECISION_MAKER` | The item moved after the page was opened |
| 409 | `EMPLOYEE_NOT_ACTIVE` | Approval for an employee who is not `ACTIVE` |
| 409 | `LEAVE_ALREADY_STARTED` | Rule 7 |
| 409 | `CANCELLATION_PENDING`, `OPENING_EXISTS`, `LEAVE_TYPE_IN_USE` | |
| 422 | `NO_WORKING_DAYS`, `NO_WORK_SCHEDULE`, `NO_OPENING_BALANCE` | Rule 3 |
| 422 | `LEAVE_CROSSES_YEAR`, `LEAVE_TOO_LATE`, `HALF_DAY_NOT_POSSIBLE` | Rule 3 |

## Integration

- **Provides:** `ApprovedLeave`, `AvailabilitySharing`, `AvailabilityProjectionSource`, a `DecisionSource` and an `AttentionSource`.
- **Uses:** `WorkSchedules`, `EmployeeLookup`, `ReportingLines`, `DecisionRouter`, `AppSettings`, `NotificationSender`.
- **Notifies:** `LEAVE_SUBMITTED`, `LEAVE_DECIDED`, `LEAVE_CANCELLATION_SUBMITTED`, `LEAVE_CANCELLATION_DECIDED`. Never the type, reason or balance.
- **Audits:** types, ledger entries, submissions, decisions, cancellations.

## Acceptance tests

- FR-HRMS-10-03: Friday 8 to Monday 11 January 2027 counts 2.00; a weekend only is refused.
- FR-HRMS-10-03: two overlapping requests of different types sent in parallel: one is saved.
- FR-HRMS-10-05: 3.00 days and two requests of 2.00 approved in parallel: one is approved, the balance is 1.00, one window exists.
- FR-HRMS-10-05: a forced failure while saving the window leaves no approval and no debit.
- FR-HRMS-10-07: accepting a cancellation twice in parallel gives one reversal and window revision 2.
- FR-HRMS-10-08: AMS receives seven fields; the supervisor sees "On leave".
- IR-HRMS-09: 4 to 5 January 2027 gives `2027-01-03T17:00:00Z` to `2027-01-05T17:00:00Z`.
