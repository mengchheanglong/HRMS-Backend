# report: dashboard and reports (HRMS24)

**Owner:** Long Mengchheang · **Requirements:** FR-HRMS-24-01 to 24-05 · **Package:** `modules/report`

## Scope

Three reports, the HR start page with its attention list, and CSV export. No prediction, ranking or score of people.

The recruitment, training, turnover and payroll reports of the first scope are extras: [other reports](report-extras.md). They follow when their modules exist.

## Data

No tables. The headcount uses the view `rpt_headcount`. Attendance and leave use the interfaces of their modules, so there is one calculation only.

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/reports/headcount` | `report:hr` or `report:aggregate` | Registered employees by unit and status. Filters for HR: `departmentId`, `status` | 24-01 |
| `GET` | `/reports/attendance` | `report:hr` or `report:aggregate` | Attendance per person, or per unit without names. `from`*, `to`*, `departmentId`, `employeeId` (HR) | 24-02 |
| `GET` | `/reports/leave` | `report:hr` or `report:aggregate` | Leave per person and type, or days per unit. `year`*, `departmentId`, `state`, `leaveTypeId` (HR) | 24-03 |
| `GET` | `/reports/dashboard` | `report:hr` or `report:aggregate` | Key counts | 24-04 |
| `GET` | `/reports/attention` | `report:hr` | Matters that need attention. Filter: `kind` | 24-04 |
| `GET` | `/reports/headcount/export` | Same as the report | CSV | 24-05 |
| `GET` | `/reports/attendance/export` | Same as the report | CSV | 24-05 |
| `GET` | `/reports/leave/export` | Same as the report | CSV | 24-05 |

Supervisors use `/team/summary` in [selfservice](selfservice.md) and have no export.

## Requests and responses

Every report: `filters`, `generatedAt`, `label` ("Synthetic demonstration data"), `rows[]`, `totals`.

**Headcount row**: `department` (`Ref`, or null for "No unit"), `active`, `inactive`, `separated`, `total`. A leadership viewer gets `active` per unit and one status total for the institution.

**Attendance row**: `employee` (HR) or `department`, `scheduledDays`, `complete`, `missingCheckOut`, `noRecord`, `onLeave`, `unscheduled`, `lateDays`, `correctedDays`, `workMinutes`

**Leave row**: `employee` and `leaveType` (HR) or `department`, `opening`, `adjusted`, `used`, `balance`, `pending`, `approvedRequests`, `cancelledRequests`. A leadership viewer gets approved days per unit without the type

**`DashboardResponse`**: `counts[]` (`kind`, `count`, `linkPath`)

**`AttentionItem`**: `kind`, `employee`, `date`, `daysLeft`, `linkPath`

| Attention kind | From |
| --- | --- |
| `NO_SCHEDULE`, `LEAVE_TO_REVIEW` | attendance, leave |
| `NO_SUPERVISOR`, `SUPERVISOR_NOT_ELIGIBLE` | organization |
| `PENDING_LEAVE`, `PENDING_CANCELLATION`, `PENDING_CORRECTION`, `OPEN_HR_REQUEST` | leave, attendance, selfservice |
| `PROBATION_END`, `APPOINTMENT_END` | employment |
| `CONTRACT_EXPIRY` | contract, only with `contract:manage` |

## Rules

1. Drafts are not counted. Each employee counts once, in the current unit, the last unit when `SEPARATED`, or "No unit". A parent does not include its children.
2. An attendance period has at most 92 days and ends yesterday at the latest. Scheduled days are `COMPLETE`, `MISSING_CHECK_OUT`, `NO_RECORD` and `ON_LEAVE` on scheduled dates.
3. Used leave is debits minus reversals. Cancelled requests have their own column. An officer without `leave:confidential` gets confidential types combined as "Restricted type".
4. **Small groups.** A leadership report shows no group under 3 people. Smaller groups become "Other units"; if that is still under 3, the next smallest unit joins it. If one row remains, only the total is shown, and a total under 3 is "fewer than 3".
5. Each dashboard count is the size of the list behind its link. Nothing is calculated twice.
6. An export holds exactly the rows and fields of the screen, checks access again, is not stored, and is audited. Over 5,000 rows it is refused, never cut short.
7. CSV is UTF-8 with a byte order mark. Text cells that start with `=`, `+`, `-`, `@`, tab or carriage return are made safe; real numbers stay numbers.
8. No report has a private reason, a percentage score or overtime.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 422 | `DATE_RANGE_TOO_LONG`, `PERIOD_NOT_CLOSED` | Rule 2 |
| 422 | `EXPORT_TOO_LARGE` | Rule 6 |

## Integration

- **Uses:** `AttendanceDays`, `LeaveFigures`, `OrganizationLookup`, `EmployeeLookup`, every `AttentionSource`, `AppSettings`.
- **Audits:** every export.

## Acceptance tests

- FR-HRMS-24-01: with fixture LF-HRMS-03, HR sees 5 active, 1 inactive and 1 separated; the leadership viewer sees only the total of 5.
- FR-HRMS-24-02: with LF-HRMS-06, 7 to 18 December 2026 gives 10 scheduled days, 7 complete, 1 missing check-out, 1 no record, 1 on leave, 1 late and 3,340 minutes.
- FR-HRMS-24-03: a cancelled request of 2.00 and an approved one of 0.50 give 0.50 used.
- FR-HRMS-24-05: a unit name starting with `=` runs no formula; the leadership file has no name.
