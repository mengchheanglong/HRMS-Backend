# promotion: promotions and transfers

**Owner:** Khemrak Pasey · **SRS:** 3.12 (PROM-01 to PROM-04) · **Package:** `modules/promotion`

> **Extra, kept from the first scope** (not named in the specification; a plain change of position is an [appointment](employment.md)). The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`). Its links to salary are on hold together with [payroll](payroll.md).

## Scope

Request, decision, application on the effective date and history. Salary changes are recorded by payroll, never here.

## Data

| Table | Columns |
| --- | --- |
| `promotion_requests` | `employee_id`, `type`, `from_department_id`, `from_position_id`, `to_department_id`, `to_position_id`, `to_approver_employee_id` nullable, `effective_date`, `reason`, `status`, `requested_by`, `decided_by`, `decided_at`, `decision_reason`, `applied_by`, `applied_at`, `salary_review_status`, `salary_reviewed_by`, `salary_reviewed_at`. At most one `PENDING` or `APPROVED` request per employee (partial unique index) |

| Enum | Values |
| --- | --- |
| `PromotionType` | `PROMOTION`, `TRANSFER` |
| `PromotionStatus` | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`, `APPLIED` |
| `SalaryReviewStatus` | `NOT_STARTED`, `ADJUSTED`, `NO_CHANGE` |

```mermaid
stateDiagram-v2
  [*] --> PENDING
  PENDING --> APPROVED : HR approves
  PENDING --> REJECTED : HR rejects
  PENDING --> CANCELLED : requester or HR cancels
  APPROVED --> CANCELLED : HR cancels
  APPROVED --> APPLIED : HR applies on or after the effective date
```

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/promotion-requests` | `promotion:request:all` or `:department` | List. Filters: `employeeId`, `departmentId`, `type`, `status`, `from`, `to`. Sort: `effectiveDate`, `createdAt` | PROM-03 |
| `POST` | `/promotion-requests` | `promotion:request:all` or `:department` | Submit | PROM-01 |
| `GET` | `/promotion-requests/{id}` | `promotion:request:all` or `:department` | Detail | PROM-01 |
| `POST` | `/promotion-requests/{id}/approve` | `promotion:decide` | Approve | PROM-02 |
| `POST` | `/promotion-requests/{id}/reject` | `promotion:decide` | Reject; reason required | PROM-02 |
| `POST` | `/promotion-requests/{id}/cancel` | Requester or `promotion:decide` | Cancel before it is applied; reason required | PROM-02 |
| `POST` | `/promotion-requests/{id}/apply` | `promotion:decide` | Change the assignment, once | PROM-03 |
| `GET` | `/promotion-requests/salary-reviews` | `promotion:salary-review` | Approved or applied requests that need a salary decision | PROM-04 |
| `POST` | `/promotion-requests/{id}/salary-review/no-change` | `promotion:salary-review` | Record that no salary change is needed | PROM-04 |

## Requests and responses

**`CreatePromotionRequest`**: `employeeId`*, `type`*, `toDepartmentId`*, `toPositionId`*, `toApproverEmployeeId`, `effectiveDate`*, `reason`* (10-1000)

**`PromotionResponse`**: `id`, `employee`, `type`, `from` and `to` (each `department`, `position`), `effectiveDate`, `reason`, `status`, `requestedBy`, `decision` (`Decision`), `appliedBy`, `appliedAt`, `canApply`, `salaryReviewStatus`

**`SalaryReviewItem`**: `promotionRequestId`, `employee`, `type`, `effectiveDate`, `status`

## Rules

1. A manager may submit only for employees in a department they manage.
2. Neither the subject nor the requester may approve or reject the request.
3. The target must differ from the current assignment and must not be archived. This is checked again on apply.
4. Apply is allowed from the effective date onward. It locks the request, plans and applies the new appointment in `employment` with the request ID and sets `APPLIED`, in one transaction. The unique `promotion_request_id` is the final guard.
5. The new assignment starts on the effective date, even when HR applies it later.
6. Payroll records an adjustment through `POST /compensations` with `promotionRequestId`, which sets `ADJUSTED`. Finalized pay never changes.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `OPEN_REQUEST_EXISTS` | The employee already has a pending or approved request |
| 409 | `NOT_YET_EFFECTIVE` | Apply before the effective date |
| 409 | `INVALID_STATE` | For example, applying twice |
| 422 | `NO_CHANGE` | The target equals the current assignment |

## Integration

- **Provides:** `PromotionLookup`, `PromotionSalaryReview`.
- **Uses:** `EmployeeLookup`, `OrganizationLookup`, appointments of `employment`, `UserAccounts`, `NotificationSender`.
- **Notifies:** `PROMOTION_SUBMITTED`, `PROMOTION_DECIDED`, `PROMOTION_DUE`, `SALARY_REVIEW_NEEDED`.
- **Audits:** submit, decide, cancel, apply, salary review outcome without amounts.

## Acceptance tests

- PROM-02: HR cannot approve a request about themselves or one they submitted.
- PROM-03: two simultaneous applies create one new assignment.
- PROM-04: a linked salary change leaves finalized payslips unchanged.
