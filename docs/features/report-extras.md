# report: reports of the extras

**Owner:** Long Mengchheang · **SRS v0.4:** REP-02, REP-03, REP-05, BEN-04 · **Package:** `modules/report`

> **Extra, kept from the first scope.** The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`).

## Scope

Reports about the other extras. Each one follows when its module exists. The payroll report is on hold together with payroll.

## Data

| View | Reads |
| --- | --- |
| `rpt_overtime` | `overtime_requests`, `appointments` |
| `rpt_payroll_totals` | `payroll_runs`, `payroll_entries`. Totals only, no employee columns |
| `rpt_movements` | `employees`, `departures` |
| `rpt_recruitment` | `job_openings`, `applicants` |
| `rpt_training` | `training_programs`, `training_participations` |
| `rpt_benefits` | `benefit_types`, `benefit_enrollments` |
| `rpt_performance` | `review_cycles`, `reviews` |

## API

Every report also has `/export` with the same access and filters.

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/reports/overtime` | `report:hr` or `report:aggregate` | Approved hours; same filters | REP-02 |
| `GET` | `/reports/payroll-totals` | `report:payroll` | `fromMonth`*, `toMonth`*, `currency`, `paymentStatus` | REP-03 |
| `GET` | `/reports/turnover` | `report:hr` | `from`*, `to`*, `departmentId` | REP-05 |
| `GET` | `/reports/recruitment` | `report:hr` | Applicants per stage. `from`*, `to`*, `jobOpeningId` | REP-05 |
| `GET` | `/reports/training` | `report:hr` | Completion per program. `from`*, `to`*, `departmentId` | REP-05 |
| `GET` | `/reports/benefits` | `report:hr` or `benefit:read` | Enrollment per type. `asOf`, `departmentId` | REP-05, BEN-04 |
| `GET` | `/reports/performance` | `report:hr` | Completion and average score per department. `cycleId`* | REP-05 |

## Responses

| Report | Row fields |
| --- | --- |
| Overtime | `employee` or `department`, `requests`, `approvedHours` |
| Payroll totals | `periodMonth`, `currency`, `paymentStatus`, `employees`, `gross`, `deductions`, `net` |
| Turnover | `hires`, `departures`, `openingHeadcount`, `closingHeadcount`, `averageHeadcount`, `turnoverPercent` (null when unavailable) |
| Recruitment | `jobOpening`, `stage`, `count` |
| Training | `program`, `approved`, `completed`, `completionPercent` |
| Benefits | `benefitType`, `eligible`, `enrolled` |
| Performance | `department`, `reviews`, `finalized`, `averageScore` |

## Rules

1. Turnover = departures ÷ average headcount × 100, where the average is (opening + closing) ÷ 2. With a zero denominator the percentage is null and the screen shows "Unavailable". The same applies to every percentage.
2. Payroll totals use finalized runs only and never add currencies together.
3. Average scores and payroll amounts that cover fewer than 3 employees are null with `suppressed: true`.
4. A report links to figures that equal the screens of its module.

## Acceptance tests

- REP-03: USD and KHR are separate rows.
- REP-05: turnover with an average headcount of 0 is null.
