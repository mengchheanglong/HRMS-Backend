# attendance: work schedules and attendance (HRMS08, HRMS09)

**Owner:** Hong Thanbrathna · **Requirements:** FR-HRMS-08-01 to 08-04, 09-01 to 09-06 · **Package:** `modules/attendance`

## Scope

When each employee is expected to work, when they did, and fair corrections. The data gives no pay, score or disciplinary result. Overtime requests are an extra: [overtime](attendance-overtime.md). Night shifts, rotation, several attendance pairs per day, devices, location and photos are out of scope. AMS timetables are a different thing and are not read.

## Data

| Table | Columns |
| --- | --- |
| `work_patterns` | `name` unique, `weekly_minutes`, `status` (`ACTIVE`, `INACTIVE`) |
| `work_pattern_intervals` | `work_pattern_id`, `day_of_week` (1 Monday to 7 Sunday), `position` (1 or 2), `start_time`, `end_time` |
| `schedule_assignments` | `employee_id`, `work_pattern_id`, `valid_from`, `valid_to` nullable. Date ranges of one employee cannot overlap |
| `calendar_entries` | `entry_date`, `name`, `state` (`ACTIVE`, `WITHDRAWN`). One active entry per date. Always a non-working day for everyone |
| `schedule_exceptions` | `employee_id`, `exception_date`, `intervals jsonb` (0-2), `reason`, `active`. One active row per employee and date; replaced rows stay |
| `attendance_events` | `employee_id`, `work_date`, `type` (`IN`, `OUT`), `occurred_at`. Unique by employee, date and type. Append-only |
| `attendance_days` | `employee_id`, `work_date`, `effective_in`, `effective_out`, `late_grace_minutes`, `source` (`EVENTS`, `CORRECTION`). Unique by employee and date |
| `attendance_corrections` | `employee_id`, `work_date`, `kind` (`REQUEST`, `DIRECT`), `old_in`, `old_out`, `new_in`, `new_out`, `no_attendance bool`, `reason`, `state`, `decided_by`, `decided_at`, `decision_reason`, `takeover_reason`. Partial unique index: one pending row per employee and date |

| Enum | Values |
| --- | --- |
| `CorrectionState` | `PENDING`, `APPROVED`, `REJECTED`, `WITHDRAWN` |
| `DayStatus` | See the table below. It is calculated, never stored |

### Which schedule applies on a date

First the employee's exception, then a calendar entry, then the assigned pattern. With none of them, the date is "not scheduled".

### Day status: the first match wins

| Status | Condition |
| --- | --- |
| `OPEN` | Check-in, no check-out, the date is today |
| `COMPLETE` | Both effective times exist |
| `MISSING_CHECK_OUT` | Check-in, no check-out, the date has passed |
| `ON_LEAVE` | No attendance, and approved leave covers all scheduled intervals |
| `NON_WORKING` | No attendance and nothing scheduled |
| `NO_RECORD` | No attendance on a past scheduled date |
| `AWAITING_CHECK_IN` | No attendance yet on today's scheduled date |
| `SCHEDULED` | A future scheduled date |

| Flag | Condition |
| --- | --- |
| `LATE` | Check-in later than the first scheduled minute not covered by leave, plus the grace period |
| `PARTIAL_LEAVE` | Approved leave for one half of the day |
| `LEAVE_OVERLAP` | Attendance on a day of full leave |
| `UNSCHEDULED` | Attendance without a schedule |
| `CORRECTED` | The effective times come from a correction |

A `NO_RECORD` day is neutral. Never call it an unauthorized absence.

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/work-patterns` | `schedule:manage` | List, not paged. Filter: `status` | 08-01 |
| `POST` | `/work-patterns` | `schedule:manage` | Create a pattern | 08-01 |
| `PUT` | `/work-patterns/{id}` | `schedule:manage` | Change one that was never assigned | 08-01 |
| `POST` | `/work-patterns/{id}/deactivate` | `schedule:manage` | Stop new assignments | 08-01 |
| `GET` | `/schedule-assignments` | `schedule:manage` | Schedule history. `employeeId`* | 08-02 |
| `POST` | `/schedule-assignments` | `schedule:manage` | Assign a pattern from a date | 08-02 |
| `GET` | `/calendar-entries` | Signed in | Non-working dates of a `year`*, not paged | 08-03 |
| `POST` | `/calendar-entries` | `calendar:manage` | Add a date, today or later | 08-03 |
| `POST` | `/calendar-entries/{id}/withdraw` | `calendar:manage` | Withdraw a date, today or later | 08-03 |
| `GET` | `/schedule-exceptions` | `schedule:manage` | Exceptions. `employeeId`*, `from`*, `to`* | 08-04 |
| `PUT` | `/schedule-exceptions` | `schedule:manage` | Set or replace one employee's exception for a date | 08-04 |
| `GET` | `/schedules` | `attendance:read:all` or `:team` | Resulting schedule per date. `employeeId`*, `from`*, `to`* | 08-04 |
| `GET` | `/me/work-schedule` | Own | Own resulting schedule. `from`*, `to`* | 08-04, 12-02 |
| `GET` | `/me/attendance/today` | Own | Today's schedule, times and allowed action | 09-01, 12-01 |
| `POST` | `/me/attendance/check-in` | Own | Check in with server time | 09-01 |
| `POST` | `/me/attendance/check-out` | Own | Check out with server time | 09-01 |
| `GET` | `/me/attendance` | Own | Own days. `from`*, `to`* | 09-02, 09-03, 09-06 |
| `GET` | `/me/attendance/corrections` | Own | Own correction requests. Filter: `state` | 09-04 |
| `POST` | `/me/attendance/corrections` | Own | Request a correction | 09-04 |
| `POST` | `/me/attendance/corrections/{id}/withdraw` | Own | Withdraw a pending one | 09-04 |
| `GET` | `/attendance` | `attendance:read:all` or `:team` | Days. `from`*, `to`*, `employeeId`, `departmentId` (HR), `status`. Sort: `workDate`, `employeeName` | 09-06 |
| `GET` | `/attendance/{employeeId}/{date}` | `attendance:read:all` or `:team` | One day with original events and every correction | 09-05, 09-06 |
| `GET` | `/attendance-corrections` | `attendance:correct` or `attendance:read:team` | Requests in the caller's scope. Filters: `state`, `employeeId`, `assignedToMe` | 09-05, 13-02 |
| `GET` | `/attendance-corrections/{id}` | Decision maker or `attendance:correct` | Detail for a decision | 09-05 |
| `POST` | `/attendance-corrections/{id}/approve` | Decision maker | Approve | 09-05 |
| `POST` | `/attendance-corrections/{id}/reject` | Decision maker | Reject; reason required | 09-05 |
| `POST` | `/attendance/direct-corrections` | `attendance:correct` | HR corrects a day directly | 09-05 |

"Decision maker" is defined in [security.md](../security.md#6-who-decides).

## Requests and responses

**`WorkPatternRequest`**: `name`*, `days`* (`dayOfWeek`*, `intervals[]` of 0-2 `start`*, `end`*); `version`* on update · **`WorkPatternResponse`** adds `id`, `weeklyMinutes`, `status`, `assigned`

**`ScheduleAssignmentRequest`**: `employeeId`*, `workPatternId`*, `validFrom`*, `validTo`

**`CalendarEntryRequest`**: `date`*, `name`* · **`ScheduleExceptionRequest`**: `employeeId`*, `date`*, `intervals`* (empty for a free day), `reason`*

**`ScheduleDay`**: `date`, `kind` (`WORKDAY`, `NON_WORKING`, `NOT_SCHEDULED`), `intervals[]`, `source` (`EXCEPTION`, `CALENDAR`, `PATTERN`, or null), `calendarName`; `exceptionReason` for HR only

**`TodayResponse`**: `day` (`AttendanceDayResponse`), `canCheckIn`, `canCheckOut`, `serverTime`

**`AttendanceDayResponse`**: `employee`, `workDate`, `schedule` (`ScheduleDay`), `effectiveIn`, `effectiveOut`, `elapsedMinutes`, `deductedMinutes`, `workMinutes`, `status`, `flags[]`, `pendingCorrection` (bool); the detail adds `events[]` and `corrections[]`

**`CorrectionRequest`**: `workDate`*, `checkIn`*, `checkOut` (campus times), `reason`* · **`DirectCorrectionRequest`** adds `employeeId`* and `noAttendance`

**`CorrectionResponse`**: `id`, `employee`, `workDate`, `kind`, `oldIn`, `oldOut`, `newIn`, `newOut`, `noAttendance`, `reason`, `state`, `decision`, `canDecide`, `routedTo` (`SUPERVISOR` or `HR`), `submittedAt`

Check-in and check-out have no body. Any time, date or employee ID sent by the client is ignored.

## Rules

1. Intervals are in order, do not overlap and stay on one day. A pattern that has been assigned is never edited; create a new one.
2. A new assignment ends the open one on the day before. Assignments for past dates do not change. The employee is registered and not `SEPARATED`.
3. A calendar entry does not approve leave or change an approved quantity. Approved leave on that date goes to the review list.
4. An exception for a past date needs a reason and is audited.
5. The work date is the Phnom Penh date. One `IN` and one `OUT` per date, guarded by the unique index, so double clicks create one event. A repeated check-in returns the existing time.
6. Check-out needs an open check-in of the same date. After midnight it is refused with advice to request a correction.
7. Work time is the minutes from in to out, minus the part that falls in the scheduled gap. Seconds are cut, nothing is rounded. In 08:05 and out 17:02 with a 12:00-13:00 gap gives 537 elapsed and 477 work minutes.
8. The grace period is stored with the day, so a later policy change does not alter it.
9. Status and flags come from one calculator, `AttendanceDays`. Lists, the team summary and reports all use it. There is no nightly job.
10. A request covers today or up to 14 days back, with in before out and nothing in the future. One pending request per date. It changes nothing until it is approved.
11. Approval writes the new effective times and history in one transaction. Original events are never changed, and no artificial event is added.
12. A direct correction by HR needs a reason. It can also set a day to "no attendance".
13. Nobody decides or corrects their own day. Two decisions at once leave one result.
14. Ranges cover at most 92 days. A new supervisor sees 92 days back; a former one sees nothing. Leave shows to a supervisor as "On leave" without the type.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `NOT_CHECKED_IN` | Check-out without an open check-in of today |
| 409 | `CORRECTION_PENDING` | A request for that date is pending |
| 409 | `PATTERN_IN_USE` | Rule 1 |
| 409 | `SCHEDULE_CONFLICT` | Rule 2 |
| 409 | `NOT_DECISION_MAKER` | The item moved to someone else after the page was opened |
| 422 | `CORRECTION_WINDOW_CLOSED` | Rule 10 |
| 422 | `INTERVALS_INVALID` | Rule 1 |
| 422 | `DATE_RANGE_TOO_LONG` | Rule 14 |

## Integration

- **Provides:** `WorkSchedules`, `AttendanceDays`, a `DecisionSource` and an `AttentionSource`.
- **Uses:** `EmployeeLookup`, `ReportingLines`, `DecisionRouter`, `ApprovedLeave`, `AppSettings`, `NotificationSender`.
- **Notifies:** `CORRECTION_SUBMITTED`, `CORRECTION_DECIDED`.
- **Audits:** patterns, assignments, calendar, exceptions, corrections and decisions.

## Acceptance tests

- FR-HRMS-08-01: Monday to Friday, 08:00-12:00 and 13:00-17:00, gives 2,400 minutes; 22:00-06:00 is refused.
- FR-HRMS-08-04: an exception on a non-working date wins for that employee only.
- FR-HRMS-09-01: two parallel check-ins with a false time and another employee's ID create one event, for the caller, at server time.
- FR-HRMS-09-03: with 10 minutes grace, 08:10 is not late and 08:20 is. With morning leave, 13:05 is not late.
- FR-HRMS-09-05: after approval the day is `COMPLETE`, the original event is unchanged, and only the current supervisor could decide.
- FR-HRMS-09-06: the raw response and the count for a supervisor hold only current direct reports.
