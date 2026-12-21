# report: reports and workforce analytics

**Owner:** Mom Sothireak · **SRS:** 3.16 (REP-01 to REP-05), BEN-04 · **Package:** `modules/report`

## Scope

Read-only reports, dashboard figures and CSV exports. This module writes no data and owns no tables.

## Data

`report` owns database views named `rpt_*` and is the only module that may read other modules' tables. Column names come from the other feature files. If an owner changes a column, the migration or an integration test fails in CI, so the break is found early.

| View | Reads |
| --- | --- |
| `rpt_headcount` | `employees`, `employee_assignments`, `departments`, `academic_degrees` |
| `rpt_attendance` | `attendance_records`, `employee_assignments` |
| `rpt_overtime` | `overtime_requests`, `employee_assignments` |
| `rpt_leave` | `leave_requests`, `leave_request_days`, `leave_types`, `employee_assignments` |
| `rpt_payroll_totals` | `payroll_runs`, `payroll_entries`. Totals only, no employee columns |
| `rpt_movements` | `employees`, `departures` |
| `rpt_recruitment` | `job_openings`, `applicants` |
| `rpt_training` | `training_programs`, `training_participations` |
| `rpt_benefits` | `benefit_types`, `benefit_enrollments` |
| `rpt_performance` | `review_cycles`, `reviews` |

## API

Every report has an export at the same path with `/export`, using the same access and filters (REP-04).

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/reports/headcount` | `report:workforce` | `groupBy`* (`DEPARTMENT`, `STATUS`, `EMPLOYMENT_TYPE`, `QUALIFICATION`), `asOf` | REP-01 |
| `GET` | `/reports/attendance` | `report:operations:*` | Totals per employee or department. `from`*, `to`*, `groupBy`*, `departmentId`, `employeeId` | REP-02 |
| `GET` | `/reports/overtime` | `report:operations:*` | Approved hours; same filters | REP-02 |
| `GET` | `/reports/leave` | `report:operations:*` | Days per leave type; same filters | REP-02 |
| `GET` | `/reports/payroll-totals` | `report:payroll` | `fromMonth`*, `toMonth`*, `currency`, `paymentStatus` | REP-03 |
| `GET` | `/reports/turnover` | `report:workforce` | `from`*, `to`*, `departmentId` | REP-05 |
| `GET` | `/reports/recruitment` | `report:workforce` | Applicants per stage. `from`*, `to`*, `jobOpeningId` | REP-05 |
| `GET` | `/reports/training` | `report:workforce` | Completion per program. `from`*, `to`*, `departmentId` | REP-05 |
| `GET` | `/reports/benefits` | `report:workforce` or `benefit:read` | Enrollment per type. `asOf`, `departmentId` | REP-05, BEN-04 |
| `GET` | `/reports/performance` | `report:workforce` | Completion and average score per department. `cycleId`* | REP-05 |
| `GET` | `/reports/dashboard` | `report:workforce` | Headline figures and small series for the HR dashboard | REP-01, REP-05 |
| `GET` | `/reports/{report}/export` | Same as the report | CSV with the same filters | REP-04 |

`report:operations:*` means any of `:all`, `:department` or `:aggregate`, with different results (rule 1).

## Responses

Reports are not paged unless grouped by employee. Every response has `filters` (as applied), `generatedAt` and `rows[]`.

| Report | Row fields |
| --- | --- |
| Headcount | `key`, `label`, `count` |
| Attendance | `employee` or `department`, `workdays`, `presentDays`, `absentDays`, `leaveDays`, `lateCount`, `missingCheckouts`, `workedHours` |
| Overtime | `employee` or `department`, `requests`, `approvedHours` |
| Leave | `employee` or `department`, `leaveTypeName`, `days` |
| Payroll totals | `periodMonth`, `currency`, `paymentStatus`, `employees`, `gross`, `deductions`, `net` |
| Turnover | `hires`, `departures`, `openingHeadcount`, `closingHeadcount`, `averageHeadcount`, `turnoverPercent` (null when unavailable) |
| Recruitment | `jobOpening`, `stage`, `count` |
| Training | `program`, `approved`, `completed`, `completionPercent` |
| Benefits | `benefitType`, `eligible`, `enrolled` |
| Performance | `department`, `reviews`, `finalized`, `averageScore` |

## Rules

1. `report:operations:all` sees everyone. `:department` sees only managed departments. `:aggregate` can group by department only; `groupBy=EMPLOYEE` or `employeeId` returns `403`.
2. Turnover = departures ÷ average headcount × 100, where the average is (opening + closing) ÷ 2. If the average is 0, `turnoverPercent` is null and the screen shows "Unavailable". The same applies to every percentage with a zero denominator.
3. Payroll totals use finalized runs only and never add currencies together.
4. When a payroll total covers fewer than 3 employees and the caller has `report:payroll` but not `payroll:manage`, amounts are null with `suppressed: true`, because a single salary could be read from it. The same limit applies to average scores.
5. Historical reports use the assignment in force on each date.
6. Date ranges are limited to 366 days, and payroll to 24 months.
7. Exports follow the [CSV rules](../api-conventions.md#8-csv-exports) and are audited as `report.exported` with the report name and filters.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 422 | `DATE_RANGE_TOO_LONG` | Rule 6 |
| 422 | `DATE_RANGE_INVALID` | `from` is after `to` |

## Integration

- **Uses:** `AccessScope`, `AuditRecorder`, and its own views. No Java interface of another module.
- **Provides:** nothing.

## Acceptance tests

- REP-03: a run with USD and KHR returns separate rows.
- REP-04: the export has the same rows as the screen; management cannot export employee rows.
- REP-05: opening 10, closing 10 and 1 departure gives 10%; no staff gives null.
- An employee transferred mid-period is counted in each department for the right dates.
