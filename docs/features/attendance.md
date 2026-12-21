# attendance: schedules, attendance and overtime

**Owner:** Hong Thanbrathna · **SRS:** 3.5 (ATT-01 to ATT-07) · **Package:** `modules/attendance`

## Scope

Weekly schedules, holidays, check-in and check-out, corrections and overtime. Schedules are fixed and same-day. Overnight and rotating shifts, devices, GPS and biometrics are out of scope.

## Data

| Table | Columns |
| --- | --- |
| `work_schedules` | `employee_id`, `effective_from`, `effective_to`. Date ranges cannot overlap for one employee |
| `work_schedule_days` | `work_schedule_id`, `day_of_week` (1 Monday to 7 Sunday), `start_time`, `end_time`; one row per day, end after start |
| `holidays` | `holiday_date` unique, `name` |
| `attendance_records` | `employee_id`, `work_date`, `day_kind`, `scheduled_start`, `scheduled_end`, `check_in_at`, `check_out_at`, `worked_minutes`, `late_minutes`, `early_leave_minutes`, `status`, `corrected bool`. Unique by employee and date |
| `attendance_corrections` | `attendance_record_id`, `old_check_in_at`, `old_check_out_at`, `old_status`, `new_check_in_at`, `new_check_out_at`, `new_status`, `reason`. Append-only |
| `overtime_requests` | `employee_id`, `work_date`, `start_time`, `end_time`, `hours`, `reason`, `status`, `approver_employee_id` nullable, `decided_by`, `decided_at`, `decision_reason` |

| Enum | Values |
| --- | --- |
| `AttendanceStatus` | `OPEN`, `COMPLETE`, `MISSING_CHECKOUT`, `ABSENT`, `ON_LEAVE`, `HOLIDAY` |
| `OvertimeStatus` | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED` |

Working on a day off or holiday is a normal record whose `day_kind` is `OFF` or `HOLIDAY`. The screen labels it "Unscheduled".

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/work-schedules` | `schedule:manage` | Schedule history of one employee, not paged. `employeeId`* | ATT-01 |
| `POST` | `/work-schedules` | `schedule:manage` | Assign a schedule from a date | ATT-01 |
| `POST` | `/work-schedules/bulk` | `schedule:manage` | Assign one schedule to several employees | ATT-01, ADM-01 |
| `GET` | `/holidays` | Signed in | Holidays of a `year`*, not paged | ATT-04 |
| `POST` | `/holidays` | `calendar:manage` | Add a holiday | ATT-04, ADM-01 |
| `PUT` | `/holidays/{id}` | `calendar:manage` | Change a future holiday | ATT-04 |
| `DELETE` | `/holidays/{id}` | `calendar:manage` | Remove a future holiday | ATT-04 |
| `GET` | `/me/attendance/today` | Own | Today's schedule and record | ATT-02 |
| `POST` | `/me/attendance/check-in` | Own | Check in with server time | ATT-02 |
| `POST` | `/me/attendance/check-out` | Own | Check out with server time | ATT-02 |
| `GET` | `/me/attendance` | Own | Own history. Filters: `from`*, `to`* | ATT-07, SELF-03 |
| `GET` | `/attendance` | `attendance:read:all` or `:department` | List. Filters: `from`*, `to`*, `departmentId`, `employeeId`, `status`, `lateOnly`. Sort: `workDate`, `employeeName` | ATT-07 |
| `GET` | `/attendance/{id}` | `attendance:read:all` or `:department` | Detail with correction history | ATT-05, ATT-07 |
| `POST` | `/attendance/corrections` | `attendance:correct` | Correct or add a day | ATT-05 |
| `GET` | `/me/overtime-requests` | Own | Own requests. Filters: `status`, `from`, `to` | ATT-07, SELF-03 |
| `POST` | `/me/overtime-requests` | Own | Request overtime | ATT-06 |
| `POST` | `/me/overtime-requests/{id}/cancel` | Own | Cancel a pending request | ATT-06 |
| `GET` | `/overtime-requests` | `overtime:decide:all`, `:department` or approver | List. Filters: `status`, `departmentId`, `employeeId`, `from`, `to`, `assignedToMe`. Sort: `workDate`, `createdAt` | ATT-06, ATT-07 |
| `POST` | `/overtime-requests/{id}/approve` | `overtime:decide:all` or approver | Approve | ATT-06 |
| `POST` | `/overtime-requests/{id}/reject` | `overtime:decide:all` or approver | Reject; reason required | ATT-06 |

## Requests and responses

**`WorkScheduleRequest`**: `employeeId`*, `effectiveFrom`*, `days`* (1-7 items: `dayOfWeek`*, `startTime`*, `endTime`*). The bulk form takes `employeeIds`* (up to 200) and succeeds or fails as a whole.

**`HolidayRequest`**: `date`*, `name`*; `version`* on update

**`TodayResponse`**: `date`, `dayKind`, `scheduledStart`, `scheduledEnd`, `record` (or null), `canCheckIn`, `canCheckOut`, `serverTime`

**`AttendanceResponse`**: `id`, `employee`, `workDate`, `dayKind`, `scheduledStart`, `scheduledEnd`, `checkInAt`, `checkOutAt`, `workedMinutes`, `lateMinutes`, `earlyLeaveMinutes`, `status`, `corrected`, `corrections[]` (detail only)

**`AttendanceCorrectionRequest`**: `employeeId`*, `workDate`* (not in the future), `checkInTime`, `checkOutTime`, `reason`* (5-500). Both times empty records an absence.

**`CreateOvertimeRequest`**: `workDate`*, `startTime`*, `endTime`*, `reason`*

**`OvertimeResponse`**: `id`, `employee`, `workDate`, `startTime`, `endTime`, `hours`, `reason`, `status`, `approver` (`Ref`), `decision`, `canDecide`

Check-in and check-out have no request body. The client never sends a time.

## Rules

1. The work date is the Phnom Penh date of the check-in.
2. One record per employee per day. A second check-in, or a check-out without an open record, is refused.
3. The scheduled times are copied to the record, so later schedule changes do not alter history.
4. Late minutes count from the scheduled start plus `attendance.late-grace-minutes`. Early minutes count back from the scheduled end. Both are 0 on unscheduled days and on half-day leave for the covered half.
5. Worked minutes are check-out minus check-in. Breaks are not deducted.
6. The nightly job processes the previous day. An open record becomes `MISSING_CHECKOUT`. A workday without a record becomes `ON_LEAVE` (full-day approved leave), `HOLIDAY` or `ABSENT`. It can run again safely, and catches up on missed days.
7. When leave is approved or cancelled for past dates, `AttendanceRefresh` recalculates days that have no check-in.
8. A correction stores old and new values, then recalculates. HR cannot correct their own attendance.
9. Overtime on a workday must be outside scheduled hours. It must not overlap another pending or approved request. Hours are computed by the server, and are more than 0 and at most 12.
10. Overtime can be requested up to 30 days ahead and 7 days back.
11. Only `APPROVED` overtime reaches payroll. An approved request cannot be changed.
12. A new schedule closes the previous one the day before. It cannot start before a date that already has attendance records.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `ALREADY_CHECKED_IN` | A record exists for today |
| 409 | `NOT_CHECKED_IN` | Nothing to check out |
| 409 | `ALREADY_CHECKED_OUT` | |
| 409 | `SCHEDULE_CONFLICT` | Rule 12 |
| 409 | `OVERTIME_OVERLAP` | Overlaps another request |
| 422 | `OVERTIME_DURING_SCHEDULE` | Rule 9 |
| 422 | `OVERTIME_DATE_OUT_OF_RANGE` | Rule 10 |

## Integration

- **Provides:** `WorkCalendar`, `OvertimeFeed`, `AttendanceRefresh`.
- **Uses:** `EmployeeLookup`, `OrganizationLookup`, `ApproverResolver`, `LeaveFeed`, `AppSettings`, `UserAccounts`, `NotificationSender`.
- **Notifies:** `OVERTIME_SUBMITTED`, `OVERTIME_DECIDED`.
- **Audits:** schedules, holidays, corrections, overtime decisions.

## Acceptance tests

- ATT-02: two simultaneous check-ins create one record.
- ATT-03: schedule 08:00-17:00, in at 08:20 and out at 16:30 gives 20 late and 30 early minutes with no grace.
- ATT-04: the job distinguishes absence, leave, holiday and day off, and running it twice changes nothing.
- ATT-05: the original values are still visible after two corrections.
- ATT-06: an approver cannot approve their own overtime; approving twice returns `INVALID_STATE`.
- A check-in at 00:30 in Phnom Penh is recorded on the Phnom Penh date, not the UTC date.
