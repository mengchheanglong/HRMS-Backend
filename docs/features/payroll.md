# payroll: compensation, payroll runs and payslips

**Owner:** Long Mengchheang · **SRS:** 3.7 (PAY-01 to PAY-09), CON-02, PROM-04, BEN-04 · **Package:** `modules/payroll`

> **Extra, kept from the first scope** (HRMS19, later phase). The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`). **On hold:** it stores salary amounts, and the specification forbids salary data in the required version. Keep the design and existing code, but do not add tables or real screens until that rule is lifted.

## Scope

Effective-dated compensation, monthly runs, calculation, finalization, PDF payslips, and external payment status. Rules are configurable and illustrative. Tax and NSSF are typed in as deductions. No bank transfer, government filing or statutory calculation. **Never present this as certified payroll compliance software.**

## Data

| Table | Columns |
| --- | --- |
| `compensations` | `employee_id`, `contract_id`, `currency`, `base_salary`, `overtime_hourly_rate`, `effective_from`, `effective_to`, `reason`, `promotion_request_id` nullable unique. Date ranges cannot overlap for one employee |
| `compensation_items` | `compensation_id`, `kind` (`ALLOWANCE`, `DEDUCTION`), `name`, `amount`, `benefit_enrollment_id` nullable, `effective_from`, `effective_to`. One enrollment cannot fund two items on the same date |
| `payroll_runs` | `period_month date` (first day) unique, `period_start`, `period_end`, `status`, `finalized_by`, `finalized_at` |
| `payroll_entries` | `payroll_run_id`, `employee_id`, `period_month`, `compensation_id`, `currency`, `base_salary`, `overtime_hourly_rate`, `scheduled_days`, `unpaid_leave_days`, `overtime_hours`, `gross_pay`, `total_deductions`, `net_pay`, `employee_snapshot jsonb`, `payment_status`, `payment_date`, `payment_reference`. Unique by employee and month |
| `payroll_lines` | `payroll_entry_id`, `type`, `effect` (`EARNING`, `DEDUCTION`), `description`, `quantity`, `rate`, `amount` (0 or more), `origin` (`SYSTEM`, `MANUAL`), `reason`, `adjusts_entry_id` nullable |
| `payroll_source_links` | `payroll_line_id`, `payroll_entry_id`, `source_type` (`OVERTIME`, `UNPAID_LEAVE_DAY`), `source_id`. Unique by source type and ID |

| Enum | Values |
| --- | --- |
| `PayrollRunStatus` | `DRAFT`, `FINALIZED` |
| `PayrollLineType` | `BASE`, `ALLOWANCE`, `OVERTIME`, `BONUS`, `CORRECTION`, `RECURRING_DEDUCTION`, `UNPAID_LEAVE`, `OTHER_DEDUCTION` |
| `PaymentStatus` | `UNPAID`, `PAID`, `FAILED` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/compensations` | `compensation:manage` | List. Filters: `employeeId`, `departmentId`, `current`, `missing`. Sort: `employeeName`, `effectiveFrom` | PAY-01 |
| `POST` | `/compensations` | `compensation:manage` | New terms from a date | PAY-01, CON-02, PROM-04 |
| `GET` | `/compensations/{id}` | `compensation:manage` | Detail with items | PAY-01 |
| `PUT` | `/compensations/{id}` | `compensation:manage` | Correct terms that no finalized run has used | PAY-01 |
| `POST` | `/compensations/{id}/items` | `compensation:manage` | Add a recurring allowance or deduction, optionally linked to a benefit | PAY-01, BEN-04 |
| `POST` | `/compensations/{id}/items/{itemId}/end` | `compensation:manage` | End an item on a date | PAY-01 |
| `GET` | `/payroll-runs` | `payroll:manage` | List. Filters: `year`, `status`. Sort: `periodMonth` | PAY-09 |
| `POST` | `/payroll-runs` | `payroll:manage` | Create a draft for a month | PAY-02 |
| `GET` | `/payroll-runs/{id}` | `payroll:manage` | Run with totals per currency and issue counts | PAY-09 |
| `GET` | `/payroll-runs/{id}/eligible-employees` | `payroll:manage` | Who can be added, and why others cannot, not paged | PAY-02 |
| `POST` | `/payroll-runs/{id}/entries` | `payroll:manage` | Add employees to a draft | PAY-02 |
| `GET` | `/payroll-runs/{id}/entries` | `payroll:manage` | List. Filters: `q`, `departmentId`, `currency`, `paymentStatus`, `hasIssues`. Sort: `employeeName`, `netPay` | PAY-07 |
| `POST` | `/payroll-runs/{id}/calculate` | `payroll:manage` | Collect sources and recalculate all entries | PAY-03, PAY-04, PAY-05 |
| `GET` | `/payroll-runs/{id}/issues` | `payroll:manage` | Blocking issues and warnings, not paged | PAY-06 |
| `POST` | `/payroll-runs/{id}/finalize` | `payroll:manage` | Lock the run | PAY-07 |
| `DELETE` | `/payroll-runs/{id}` | `payroll:manage` | Discard a draft and release its sources | PAY-02 |
| `GET` | `/payroll-runs/{id}/export` | `payroll:manage` | CSV of entries | PAY-09 |
| `GET` | `/payroll-entries/{id}` | `payroll:manage` | Entry with lines and issues | PAY-07 |
| `DELETE` | `/payroll-entries/{id}` | `payroll:manage` | Remove an employee from a draft | PAY-02 |
| `POST` | `/payroll-entries/{id}/lines` | `payroll:manage` | Add a bonus, deduction or correction | PAY-06 |
| `PUT` | `/payroll-entries/{id}/lines/{lineId}` | `payroll:manage` | Edit a manual line | PAY-06 |
| `DELETE` | `/payroll-entries/{id}/lines/{lineId}` | `payroll:manage` | Remove a manual line | PAY-06 |
| `POST` | `/payroll-entries/{id}/payment` | `payroll:manage` | Record external payment status and date | PAY-09 |
| `GET` | `/payroll-entries/{id}/payslip` | `payroll:manage` | PDF payslip of a finalized entry | PAY-08 |
| `GET` | `/me/payslips` | Own | Own finalized payslips. Filter: `year` | PAY-08, SELF-04 |
| `GET` | `/me/payslips/{entryId}` | Own | Own payslip detail | PAY-08 |
| `GET` | `/me/payslips/{entryId}/file` | Own | Own payslip PDF | PAY-08 |

## Requests and responses

**`CreateCompensationRequest`**: `employeeId`*, `contractId`*, `currency`*, `baseSalary`* (0 or more), `overtimeHourlyRate`* (0 or more), `effectiveFrom`*, `reason`*, `promotionRequestId`, `items[]`. Amounts are strings in the compensation currency.

**`UpdateCompensationRequest`**: `baseSalary`*, `overtimeHourlyRate`*, `reason`*, `version`*

**`CompensationItemRequest`**: `kind`*, `name`*, `amount`* (above 0), `effectiveFrom`*, `effectiveTo`, `benefitEnrollmentId`

**`CreatePayrollRunRequest`**: `periodMonth`* (`2027-01`), `employeeIds[]` (empty means everyone eligible)

**`PayrollRunResponse`**: `id`, `periodMonth`, `periodStart`, `periodEnd`, `status`, `entryCount`, `blockingIssueCount`, `warningCount`, `totals[]` (`currency`, `gross`, `deductions`, `net`), `finalizedBy`, `finalizedAt`

**`PayrollEntryResponse`**: `id`, `runId`, `employee`, `currency`, `baseSalary`, `scheduledDays`, `unpaidLeaveDays`, `overtimeHours`, `grossPay`, `totalDeductions`, `netPay`, `paymentStatus`, `paymentDate`, `lines[]`, `issues[]`

**`PayrollLineRequest`**: `type`* (`BONUS`, `CORRECTION`, `OTHER_DEDUCTION`), `effect` (required for `CORRECTION`), `description`*, `amount`* (above 0), `reason`*, `adjustsEntryId`, `source` (`type`, `id`)

**`PaymentRequest`**: `status`*, `paymentDate` (required for `PAID`), `reference`

**`PayslipResponse`**: `id`, `periodMonth`, `currency`, `earnings[]`, `deductions[]`, `grossPay`, `totalDeductions`, `netPay`, `paymentStatus`, `paymentDate`

## Calculation

All arithmetic is `BigDecimal`. Each line is rounded with `MoneyRounding`, then totals add the rounded lines, so a payslip always adds up.

| Step | Formula |
| --- | --- |
| Terms | The compensation in force on the last day of the period, or on the departure date if earlier |
| Base | `baseSalary` |
| Allowances and deductions | Items in force on that same day, full amount |
| Overtime | `approved hours × overtimeHourlyRate` |
| Scheduled days | Workdays in the whole month for the employee, without holidays |
| Unpaid leave | `baseSalary ÷ scheduledDays × unpaidLeaveDays`, divided last to avoid rounding twice |
| Gross | Base + allowances + bonuses + overtime + earning corrections |
| Deductions | Recurring + unpaid leave + other + deduction corrections |
| Net | Gross - deductions |

Example (PAY-04): base 800, overtime 100, bonus 50, allowance 30 gives gross 980. Deductions of 95 give net 885.

## Issues

| Code | Level | Meaning |
| --- | --- | --- |
| `NO_COMPENSATION` | Blocking | No terms in force |
| `NO_ACTIVE_CONTRACT` | Blocking | No contract in force |
| `ZERO_SCHEDULED_DAYS` | Blocking | No workdays, so unpaid leave cannot be prorated. Remove the entry, or fix the schedule |
| `NEGATIVE_NET` | Blocking | Net is below zero |
| `NOT_CALCULATED` | Blocking | Inputs changed since the last calculation |
| `COMPENSATION_CHANGED_MID_PERIOD` | Warning | More than one set of terms in the month |
| `PARTIAL_MONTH` | Warning | Joined or left during the month; adjust by hand |
| `PENDING_REQUESTS` | Warning | Overtime in this period is still pending |
| `LATE_SOURCE` | Warning | Overtime or unpaid leave approved after its month was finalized. Add a correction line that names the source |

## Rules

1. One run per month, and one entry per employee per month, for drafts and finalized runs alike.
2. Eligible: employed on at least one day of the month and has compensation.
3. Calculating replaces `SYSTEM` lines and their source links, and keeps `MANUAL` lines. It gives the same result each time.
4. A source belongs to one entry at a time. Removing an entry or a draft releases its sources.
5. A correction for a late source passes `source`, which creates the link so it cannot be used again.
6. Finalizing locks the run, recalculates and compares, refuses if there are blocking issues or a different result, saves the employee snapshot, and sets `FINALIZED`. All in one transaction.
7. A finalized run, entry or line cannot be changed. A mistake is corrected by a `CORRECTION` line in a later run with `adjustsEntryId`.
8. Payment status can change after finalization and never changes amounts.
9. New compensation closes the previous terms the day before. It cannot start inside or before a finalized month of that employee.
10. An allowance linked to a benefit needs an active enrollment of the same employee.
11. Currencies are never added together or converted.
12. The payslip PDF is built from the stored lines each time, so nothing needs to be regenerated or kept in sync.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `RUN_EXISTS` | The month already has a run |
| 409 | `ENTRY_EXISTS` | The employee is already in the month |
| 409 | `RUN_FINALIZED` | Any change to a finalized run |
| 409 | `RUN_HAS_BLOCKING_ISSUES` | Finalize refused; read `/issues` |
| 409 | `RUN_OUTDATED` | Inputs changed; calculate and review again |
| 409 | `SOURCE_ALREADY_USED` | Overtime or leave day already paid |
| 409 | `BENEFIT_ALREADY_LINKED` | Another item uses the enrollment on those dates |
| 409 | `COMPENSATION_LOCKED` | Used by a finalized run |
| 422 | `EMPLOYEE_NOT_ELIGIBLE` | Rule 2 |

## Integration

- **Uses:** `EmployeeLookup`, `OrganizationLookup`, `ContractLookup`, `WorkCalendar`, `OvertimeFeed`, `LeaveFeed`, `BenefitEnrollmentLookup`, `PromotionLookup`, `PromotionSalaryReview`, `UserAccounts`, `NotificationSender`.
- **Provides:** nothing. Payroll data does not leave this module, except totals through the `report` views.
- **Notifies:** `PAYSLIP_AVAILABLE`, without amounts.
- **Audits:** compensation, lines, finalize, payment status. Field names only, never amounts.
- **PDF:** PDFBox with an embedded font. PDFBox does not fully shape Khmer script, so test Khmer names early (open question Q5).

## Acceptance tests

- PAY-04: the example above gives 980 and 885.
- PAY-05: base 660, 22 scheduled days and 1.5 unpaid days deduct 45.00.
- PAY-03: calculating twice, or in two runs, uses each overtime request once.
- PAY-07: two simultaneous finalize calls succeed once; every later edit returns `RUN_FINALIZED`.
- PAY-08: HR, managers and system administrators cannot open a payslip; another employee gets `404`.
- NFR-05: KHR amounts have no decimals; a run with USD and KHR shows two totals.
- BEN-04: linking the same enrollment twice returns `BENEFIT_ALREADY_LINKED`.
