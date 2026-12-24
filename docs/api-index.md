# API index

All 324 endpoints, relative to `/api/v1`: 154 required and 170 in the extras. Details, fields and error codes are in the linked feature file. Shared rules are in [api-conventions.md](api-conventions.md).

Update this file in the same pull request as any path or access change.

| Module | Owner | Endpoints | |
| --- | --- | ---: | --- |
| [auth](#auth) | Hong Thanbrathna | 14 | Required |
| [administration](#administration) | Hong Thanbrathna | 4 | Required |
| [employee](#employee) | Khemrak Pasey | 10 | Required |
| [organization](#organization) | Khemrak Pasey | 15 | Required |
| [employment](#employment) | Khemrak Pasey | 8 | Required |
| [contract](#contract) | Mom Sothireak | 11 | Required |
| [document](#document) | Mom Sothireak | 9 | Required |
| [attendance](#attendance) | Mom Sothireak | 27 | Required |
| [leave](#leave) | Hong Thanbrathna | 24 | Required |
| [selfservice](#selfservice) | Vy Seoul | 13 | Required |
| [notification](#notification) | Vy Seoul | 5 | Required |
| [report](#report) | Long Mengchheang | 8 | Required |
| [integration](#integration) | Long Mengchheang | 6 | Required |
| [employee-academic](#employee-academic) | Khemrak Pasey | 14 | Extra |
| [attendance-overtime](#attendance-overtime) | Mom Sothireak | 7 | Extra |
| [leave-calendar](#leave-calendar) | Hong Thanbrathna | 3 | Extra |
| [notification-announcements](#notification-announcements) | Vy Seoul | 7 | Extra |
| [report-extras](#report-extras) | Long Mengchheang | 7 | Extra |
| [recruitment](#recruitment) | Mom Sothireak | 21 | Extra |
| [lifecycle](#lifecycle) | Mom Sothireak | 23 | Extra |
| [performance](#performance) | Mom Sothireak | 22 | Extra |
| [training](#training) | Mom Sothireak | 19 | Extra |
| [promotion](#promotion) | Khemrak Pasey | 9 | Extra |
| [benefit](#benefit) | Long Mengchheang | 11 | Extra |
| [payroll](#payroll) | Long Mengchheang | 27 | Extra, on hold |

## auth

[Specification](features/auth.md) · Hong Thanbrathna

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `POST` | `/auth/login` | Public | Sign in; sets the refresh cookie |
| `POST` | `/auth/refresh` | Public (cookie) | New access token; rotates the cookie |
| `POST` | `/auth/logout` | Public (cookie) | Revoke this session, clear the cookie; `204` |
| `GET` | `/auth/me` | Signed in | Current user, roles, permissions, employment state |
| `POST` | `/auth/change-password` | Signed in | Change own password; revokes other sessions; `204` |
| `GET` | `/users` | `user:manage` | List accounts. Filters: `q`, `status`, `role`. Sort: `username`, `lastLoginAt` |
| `POST` | `/users` | `user:manage` | Create an account with a temporary password |
| `GET` | `/users/{id}` | `user:manage` | Account detail |
| `PUT` | `/users/{id}` | `user:manage` | Change username, email or linked employee |
| `POST` | `/users/{id}/deactivate` | `user:manage` | Block access and revoke all sessions |
| `POST` | `/users/{id}/activate` | `user:manage` | Restore access |
| `POST` | `/users/{id}/reset-password` | `user:manage` | Issue a new temporary password; revoke sessions |
| `PUT` | `/users/{id}/roles` | `role:assign` | Replace the user's roles |
| `GET` | `/roles` | `role:assign` | Roles with their permissions, not paged |

## administration

[Specification](features/administration.md) · Hong Thanbrathna

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/settings` | `setting:system` or `setting:hr` | Settings in the caller's categories, not paged |
| `PUT` | `/settings/{key}` | Permission of the setting's category | Change one value |
| `GET` | `/audit-events` | `audit:read:business` or `audit:read:technical` | Search in the caller's category. Filters: `from`, `to`, `actorUserId`, `action`, `recordType`, `recordId`, `subjectEmployeeId`, `correlationId`. Sort: `occurredAt` |
| `GET` | `/audit-events/{id}` | Same as the list | One event |

## employee

[Specification](features/employee.md) · Khemrak Pasey

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/employees` | `employee:read:all` | Search. Filters: `q` (number, name), `departmentId`, `status`, `recordState`. Sort: `fullName`, `staffNo` |
| `GET` | `/employees/lookup` | `employee:lookup` | Registered employees for pickers; returns `EmployeeSummary`. Filters: `q`, `departmentId`, `status` |
| `POST` | `/employees/duplicate-check` | `employee:write` | Look for the same number, name or work email before saving |
| `POST` | `/employees` | `employee:write` | Create a draft |
| `GET` | `/employees/{id}` | `employee:read:all` | Work profile |
| `PUT` | `/employees/{id}` | `employee:write` | Change name, work email, staff number (draft only) or the scheduling flag |
| `POST` | `/employees/{id}/discard` | `employee:write` | Discard an unused draft; reason required |
| `GET` | `/employees/{id}/private-profile` | `employee:restricted` | Private contact and internal note; audited |
| `PUT` | `/employees/{id}/private-profile` | `employee:restricted` | Change them |
| `GET` | `/employees/{id}/history` | `employee:read:all` | One dated list of field, appointment, status and reporting-line changes, not paged |

## organization

[Specification](features/organization.md) · Khemrak Pasey

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/departments` | Signed in | Units for lists and pickers. Filters: `status`, `q`. Not paged |
| `GET` | `/organization-tree` | `organization:write` | The tree with employee counts |
| `POST` | `/departments` | `organization:write` | Create a unit |
| `PUT` | `/departments/{id}` | `organization:write` | Rename, recode or move |
| `GET` | `/departments/{id}/usage` | `organization:write` | What blocks deactivation: active child units, current appointments |
| `POST` | `/departments/{id}/deactivate` | `organization:write` | Deactivate an unused unit |
| `POST` | `/departments/{id}/activate` | `organization:write` | Activate again |
| `GET` | `/positions` | Signed in | Positions. Filters: `status`, `q`. Not paged |
| `POST` | `/positions` | `organization:write` | Create a position |
| `PUT` | `/positions/{id}` | `organization:write` | Change code or title |
| `POST` | `/positions/{id}/deactivate` | `organization:write` | Deactivate an unused position |
| `POST` | `/positions/{id}/activate` | `organization:write` | Activate again |
| `GET` | `/reporting-lines` | `organization:write` | Current lines. Filters: `employeeId`, `supervisorEmployeeId`, `includeEnded` |
| `POST` | `/reporting-lines` | `organization:write` | Assign or replace the supervisor |
| `POST` | `/reporting-lines/{id}/end` | `organization:write` | End a line without a successor |

## employment

[Specification](features/employment.md) · Khemrak Pasey

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/appointments` | `employment:write` | List. Filters: `employeeId`, `departmentId`, `positionId`, `state`. Sort: `startDate` |
| `POST` | `/appointments` | `employment:write` | Record an appointment as `PLANNED` |
| `PUT` | `/appointments/{id}` | `employment:write` | Change a planned one, or correct a current one with a reason |
| `POST` | `/appointments/{id}/cancel` | `employment:write` | Cancel a planned one |
| `POST` | `/appointments/{id}/apply` | `employment:write` | Make it current: registers a draft, or replaces the current one |
| `GET` | `/employees/{id}/status-changes/preview` | `employment:write` | Consequences of a new status. Parameter: `status`* |
| `POST` | `/employees/{id}/status-changes` | `employment:write` | Apply a new status |
| `GET` | `/employees/{id}/open-matters` | `employment:write` | What still needs a decision for this person |

## contract

[Specification](features/contract.md) · Mom Sothireak

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/contracts` | `contract:manage` | List. Filters: `employeeId`, `state`, `renewalStatus`, `endsBefore`. Sort: `endDate`, `startDate` |
| `POST` | `/contracts` | `contract:manage` | Record a draft, or a successor with `previousContractId` |
| `GET` | `/contracts/{id}` | `contract:manage` | Detail with the chain |
| `PUT` | `/contracts/{id}` | `contract:manage` | Change a draft, or correct a current one with a reason |
| `POST` | `/contracts/{id}/confirm` | `contract:manage` | Make it current; a predecessor becomes `SUPERSEDED` |
| `POST` | `/contracts/{id}/discard` | `contract:manage` | Discard a draft |
| `PUT` | `/contracts/{id}/renewal-status` | `contract:manage` | Set `IN_REVIEW` or `NOT_RENEWED` |
| `POST` | `/contracts/{id}/end` | `contract:manage` | End it; reason required |
| `POST` | `/contracts/{id}/file` | `contract:manage` and `document:restricted` | Attach the file (multipart) |
| `GET` | `/contracts/{id}/file` | `contract:manage` and `document:restricted` | Download; audited |
| `GET` | `/contracts/expiring` | `contract:manage` | Current contracts that expire within the reminder period or have expired, not paged |

## document

[Specification](features/document.md) · Mom Sothireak

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/employees/{id}/documents` | `document:manage` | Documents the caller may open, not paged. Filters: `category`, `state` |
| `POST` | `/employees/{id}/documents` | `document:manage` | Upload (multipart) |
| `GET` | `/documents/{id}` | `document:manage` | Metadata and versions |
| `PUT` | `/documents/{id}` | `document:manage` | Title, category, class, visibility |
| `POST` | `/documents/{id}/versions` | `document:manage` | Add a version (multipart) |
| `POST` | `/documents/{id}/withdraw` | `document:manage` | Withdraw; reason required |
| `GET` | `/documents/{id}/versions/{number}/file` | `document:manage` | Download any version, also of a withdrawn document |
| `GET` | `/me/documents` | Own | Own visible documents, not paged |
| `GET` | `/me/documents/{id}/file` | Own | Newest version of an available, visible document |

## attendance

[Specification](features/attendance.md) · Mom Sothireak

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/work-patterns` | `schedule:manage` | List, not paged. Filter: `status` |
| `POST` | `/work-patterns` | `schedule:manage` | Create a pattern |
| `PUT` | `/work-patterns/{id}` | `schedule:manage` | Change one that was never assigned |
| `POST` | `/work-patterns/{id}/deactivate` | `schedule:manage` | Stop new assignments |
| `GET` | `/schedule-assignments` | `schedule:manage` | Schedule history. `employeeId`* |
| `POST` | `/schedule-assignments` | `schedule:manage` | Assign a pattern from a date |
| `GET` | `/calendar-entries` | Signed in | Non-working dates of a `year`*, not paged |
| `POST` | `/calendar-entries` | `calendar:manage` | Add a date, today or later |
| `POST` | `/calendar-entries/{id}/withdraw` | `calendar:manage` | Withdraw a date, today or later |
| `GET` | `/schedule-exceptions` | `schedule:manage` | Exceptions. `employeeId`*, `from`*, `to`* |
| `PUT` | `/schedule-exceptions` | `schedule:manage` | Set or replace one employee's exception for a date |
| `GET` | `/schedules` | `attendance:read:all` or `:team` | Resulting schedule per date. `employeeId`*, `from`*, `to`* |
| `GET` | `/me/work-schedule` | Own | Own resulting schedule. `from`*, `to`* |
| `GET` | `/me/attendance/today` | Own | Today's schedule, times and allowed action |
| `POST` | `/me/attendance/check-in` | Own | Check in with server time |
| `POST` | `/me/attendance/check-out` | Own | Check out with server time |
| `GET` | `/me/attendance` | Own | Own days. `from`*, `to`* |
| `GET` | `/me/attendance/corrections` | Own | Own correction requests. Filter: `state` |
| `POST` | `/me/attendance/corrections` | Own | Request a correction |
| `POST` | `/me/attendance/corrections/{id}/withdraw` | Own | Withdraw a pending one |
| `GET` | `/attendance` | `attendance:read:all` or `:team` | Days. `from`*, `to`*, `employeeId`, `departmentId` (HR), `status`. Sort: `workDate`, `employeeName` |
| `GET` | `/attendance/{employeeId}/{date}` | `attendance:read:all` or `:team` | One day with original events and every correction |
| `GET` | `/attendance-corrections` | `attendance:correct` or `attendance:read:team` | Requests in the caller's scope. Filters: `state`, `employeeId`, `assignedToMe` |
| `GET` | `/attendance-corrections/{id}` | Decision maker or `attendance:correct` | Detail for a decision |
| `POST` | `/attendance-corrections/{id}/approve` | Decision maker | Approve |
| `POST` | `/attendance-corrections/{id}/reject` | Decision maker | Reject; reason required |
| `POST` | `/attendance/direct-corrections` | `attendance:correct` | HR corrects a day directly |

## leave

[Specification](features/leave.md) · Hong Thanbrathna

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/leave-types` | Signed in | List, not paged. Employees get active types; supervisors get no confidential ones except as an employee |
| `POST` | `/leave-types` | `leave-type:manage` | Create |
| `PUT` | `/leave-types/{id}` | `leave-type:manage` | Update |
| `POST` | `/leave-types/{id}/deactivate` | `leave-type:manage` | Stop new requests |
| `GET` | `/leave-balances` | `leave:read:all` | Balances. Filters: `year`*, `employeeId`, `departmentId`, `leaveTypeId`. Sort: `employeeName` |
| `GET` | `/leave-ledger` | `leave:read:all` | Entries of `employeeId`*, `leaveTypeId`*, `year`*, not paged |
| `POST` | `/leave-ledger/openings` | `leave-balance:adjust` | Record an opening |
| `POST` | `/leave-ledger/adjustments` | `leave-balance:adjust` | Add or subtract; reason required |
| `GET` | `/me/leave-balances` | Own | Own balances of a `year` |
| `GET` | `/me/leave-ledger` | Own | Own entries. `leaveTypeId`*, `year`* |
| `POST` | `/me/leave-requests/preview` | Own | Quantity and problems, nothing saved |
| `GET` | `/me/leave-requests` | Own | Own requests. Filters: `year`, `state` |
| `POST` | `/me/leave-requests` | Own | Submit |
| `GET` | `/me/leave-requests/{id}` | Own | Own detail |
| `POST` | `/me/leave-requests/{id}/withdraw` | Own | Withdraw a pending one |
| `POST` | `/me/leave-requests/{id}/cancellation` | Own | Ask to cancel approved leave before it starts |
| `GET` | `/leave-requests` | `leave:read:all` or `:team` | Requests in scope. Filters: `state`, `employeeId`, `departmentId` (HR), `leaveTypeId`, `from`, `to`, `assignedToMe`. Sort: `startDate`, `submittedAt` |
| `GET` | `/leave-requests/{id}` | `leave:read:all` or `:team` | Detail for a decision |
| `POST` | `/leave-requests/{id}/approve` | Decision maker | Approve with the quantity shown |
| `POST` | `/leave-requests/{id}/reject` | Decision maker | Reject; reason required |
| `POST` | `/leave-requests/{id}/cancel` | `leave:cancel-approved` | HR cancels directly, also after the start; reason required |
| `GET` | `/leave-cancellations` | `leave:read:all` or `:team` | Cancellation requests in scope. Filters: `state`, `assignedToMe` |
| `POST` | `/leave-cancellations/{id}/accept` | Decision maker | Accept |
| `POST` | `/leave-cancellations/{id}/decline` | Decision maker | Decline; reason required |

## selfservice

[Specification](features/selfservice.md) · Vy Seoul

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/me` | Own | Own work profile and private contact, read-only |
| `GET` | `/me/hr-requests` | Own | Own requests. Filter: `state` (repeatable) |
| `POST` | `/me/hr-requests` | Own | Submit |
| `POST` | `/me/hr-requests/{id}/withdraw` | Own | Withdraw before a final state |
| `GET` | `/me/hr-requests/{id}/file` | Own | Download the response document |
| `GET` | `/hr-requests` | `hr-request:manage` | HR queue. Filters: `state`, `category`, `departmentId`, `employeeId`. Sort: `createdAt` |
| `GET` | `/hr-requests/{id}` | `hr-request:manage` | Detail |
| `POST` | `/hr-requests/{id}/take` | `hr-request:manage` | Take into review, or take over with a reason |
| `POST` | `/hr-requests/{id}/complete` | `hr-request:manage`, assigned | Complete (multipart) |
| `POST` | `/hr-requests/{id}/reject` | `hr-request:manage`, assigned | Reject; reason required |
| `GET` | `/team` | `team:read` | Current direct reports with today's status, not paged |
| `GET` | `/team/summary` | `team:read` | Attendance and approved leave per person. `from`*, `to`* |
| `GET` | `/decisions` | `team:read` or `leave:decide:all` | Pending leave, cancellations and corrections the caller decides now. Filter: `type` |

## notification

[Specification](features/notification.md) · Vy Seoul

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/me/notifications` | Signed in | Own notices, newest first. Filters: `unread`, `type` |
| `GET` | `/me/notifications/unread-count` | Signed in | `{ "count": 3 }`. Does not extend the session |
| `POST` | `/me/notifications/{id}/read` | Signed in | Mark one read; `204` |
| `POST` | `/me/notifications/read-all` | Signed in | Mark all read; `204` |
| `GET` | `/reminders` | `reminder:read` | Contract, probation and appointment dates, calculated now, not paged. Filter: `kind` |

## report

[Specification](features/report.md) · Long Mengchheang

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/reports/headcount` | `report:hr` or `report:aggregate` | Registered employees by unit and status. Filters for HR: `departmentId`, `status` |
| `GET` | `/reports/attendance` | `report:hr` or `report:aggregate` | Attendance per person, or per unit without names. `from`*, `to`*, `departmentId`, `employeeId` (HR) |
| `GET` | `/reports/leave` | `report:hr` or `report:aggregate` | Leave per person and type, or days per unit. `year`*, `departmentId`, `state`, `leaveTypeId` (HR) |
| `GET` | `/reports/dashboard` | `report:hr` or `report:aggregate` | Key counts |
| `GET` | `/reports/attention` | `report:hr` | Matters that need attention. Filter: `kind` |
| `GET` | `/reports/headcount/export` | Same as the report | CSV |
| `GET` | `/reports/attendance/export` | Same as the report | CSV |
| `GET` | `/reports/leave/export` | Same as the report | CSV |

## integration

[Specification](features/integration.md) · Long Mengchheang

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/hrms/directory/units` | Service, `hrms.units.read` | `listOrgUnits`, for AMS |
| `GET` | `/hrms/directory/employees` | Service, `hrms.employees.read` | `listEmployeeDirectory`, for AMS |
| `GET` | `/hrms/employee-statuses` | Service, `hrms.employee_statuses.read` | `listEmployeeStatuses`, for AMS and LMS |
| `GET` | `/hrms/availability` | Service, `hrms.availability.read` | `listAvailability`, for AMS |
| `GET` | `/integration/status` | `integration:read` | Request counts and last successful read per consumer |
| `GET` | `/integration/access-log` | `integration:read:log` | Search. Filters: `correlationId`, `caller`, `operation`, `httpStatus`, `from`, `to`. Sort: `occurredAt` |

## employee-academic

[Specification](features/employee-academic.md) · Khemrak Pasey

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/employees/{id}/academic-profile` | `employee:read:all` or `:department` | Rank history, degrees, subjects, certifications |
| `POST` | `/employees/{id}/lecturer-ranks` | `employee:write` | Record a rank from a date |
| `POST` | `/employees/{id}/degrees` | `employee:write` | Add a degree |
| `PUT` | `/employees/{id}/degrees/{degreeId}` | `employee:write` | Update a degree |
| `DELETE` | `/employees/{id}/degrees/{degreeId}` | `employee:write` | Remove a wrong entry; audited |
| `PUT` | `/employees/{id}/subjects` | `employee:write` | Replace teachable subjects |
| `POST` | `/employees/{id}/certifications` | `employee:write` | Add a certification (multipart, file optional) |
| `PUT` | `/employees/{id}/certifications/{certificationId}` | `employee:write` | Update a certification |
| `GET` | `/employees/{id}/certifications/{certificationId}/file` | `employee:read:all` | Download the certificate |
| `DELETE` | `/employees/{id}/certifications/{certificationId}` | `employee:write` | Remove a wrong entry; audited |
| `GET` | `/subjects` | Signed in | Subject list, not paged. Filter: `active` |
| `POST` | `/subjects` | `employee:write` | Add a subject |
| `PUT` | `/subjects/{id}` | `employee:write` | Rename or deactivate |
| `GET` | `/lecturer-qualifications` | `employee:read:all` or `:department` | Filters: `departmentId`, `degreeLevel`, `rank`, `subjectId`, `certificationExpiresBefore`. Sort: `fullName` |

## attendance-overtime

[Specification](features/attendance-overtime.md) · Mom Sothireak

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/me/overtime-requests` | Own | Own requests. Filters: `status`, `from`, `to` |
| `POST` | `/me/overtime-requests` | Own | Request overtime |
| `POST` | `/me/overtime-requests/{id}/cancel` | Own | Cancel a pending request |
| `GET` | `/overtime-requests` | `overtime:decide:all`, `:department` or approver | List. Filters: `status`, `departmentId`, `employeeId`, `from`, `to`, `assignedToMe`. Sort: `workDate`, `createdAt` |
| `POST` | `/overtime-requests/{id}/approve` | `overtime:decide:all` or approver | Approve |
| `POST` | `/overtime-requests/{id}/reject` | `overtime:decide:all` or approver | Reject; reason required |
| `POST` | `/schedule-assignments/bulk` | `schedule:manage` | Assign one work pattern to several employees. Replaces `/work-schedules/bulk` |

## leave-calendar

[Specification](features/leave-calendar.md) · Hong Thanbrathna

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/leave-calendar` | `leave:read:all` or `:department` | Pending and approved leave, not paged. `from`*, `to`* (up to 62 days), `departmentId` |
| `POST` | `/leave-ledger/openings/bulk` | `leave-balance:adjust` | Record the opening of a year for every active employee who has none. Replaces `/leave-balances/grant` |
| `GET` | `/leave-requests/{id}/attachment` | `leave:read:all`, approver or own | Download the attachment |

## notification-announcements

[Specification](features/notification-announcements.md) · Vy Seoul

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/me/announcements` | Signed in | Current announcements for me |
| `GET` | `/announcements` | `announcement:manage` | List. Filters: `status`, `q`. Sort: `publishedAt` |
| `POST` | `/announcements` | `announcement:manage` | Create a draft |
| `GET` | `/announcements/{id}` | `announcement:manage` | Detail with recipient and read counts |
| `PUT` | `/announcements/{id}` | `announcement:manage` | Edit a draft |
| `POST` | `/announcements/{id}/publish` | `announcement:manage` | Publish and notify |
| `POST` | `/announcements/{id}/withdraw` | `announcement:manage` | Hide a published one |

## report-extras

[Specification](features/report-extras.md) · Long Mengchheang

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/reports/overtime` | `report:hr` or `report:aggregate` | Approved hours; same filters |
| `GET` | `/reports/payroll-totals` | `report:payroll` | `fromMonth`*, `toMonth`*, `currency`, `paymentStatus` |
| `GET` | `/reports/turnover` | `report:hr` | `from`*, `to`*, `departmentId` |
| `GET` | `/reports/recruitment` | `report:hr` | Applicants per stage. `from`*, `to`*, `jobOpeningId` |
| `GET` | `/reports/training` | `report:hr` | Completion per program. `from`*, `to`*, `departmentId` |
| `GET` | `/reports/benefits` | `report:hr` or `benefit:read` | Enrollment per type. `asOf`, `departmentId` |
| `GET` | `/reports/performance` | `report:hr` | Completion and average score per department. `cycleId`* |

## recruitment

[Specification](features/recruitment.md) · Mom Sothireak

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/public/jobs` | Public | Published vacancies. Filters: `q`, `departmentId`, `employmentType` |
| `GET` | `/public/jobs/{slug}` | Public | One published vacancy |
| `POST` | `/public/jobs/{slug}/applications` | Public | Apply (multipart, rate limited) |
| `GET` | `/job-openings` | `recruitment:manage` | List. Filters: `q`, `departmentId`, `status`. Sort: `createdAt`, `closingDate`, `title` |
| `POST` | `/job-openings` | `recruitment:manage` | Create a draft |
| `GET` | `/job-openings/{id}` | `recruitment:manage` | Detail with applicant count per stage |
| `PUT` | `/job-openings/{id}` | `recruitment:manage` | Update |
| `POST` | `/job-openings/{id}/publish` | `recruitment:manage` | Show on the careers page |
| `POST` | `/job-openings/{id}/close` | `recruitment:manage` | Stop applications |
| `GET` | `/applicants` | `recruitment:manage` | Queue. Filters: `jobOpeningId`, `stage`, `q`, `source`, `from`, `to`. Sort: `appliedAt`, `fullName` |
| `POST` | `/applicants` | `recruitment:manage` | Add an applicant by hand (multipart) |
| `GET` | `/applicants/{id}` | `recruitment:manage` | Detail with files, history and interviews |
| `PUT` | `/applicants/{id}` | `recruitment:manage` | Correct contact details |
| `GET` | `/applicants/{id}/files/{fileId}` | `recruitment:manage` | Download a file |
| `POST` | `/applicants/{id}/stage` | `recruitment:manage` | Move to another stage |
| `POST` | `/applicants/{id}/hire` | `recruitment:manage` | Convert to an employee, once |
| `POST` | `/applicants/{id}/interviews` | `recruitment:manage` | Schedule an interview |
| `GET` | `/interviews` | `recruitment:manage` | Calendar list, not paged. `from`*, `to`* (up to 62 days) |
| `PUT` | `/interviews/{id}` | `recruitment:manage` | Reschedule |
| `POST` | `/interviews/{id}/result` | `recruitment:manage` | Record status, outcome and notes |
| `POST` | `/interviews/{id}/cancel` | `recruitment:manage` | Cancel; reason required |

## lifecycle

[Specification](features/lifecycle.md) · Mom Sothireak

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/checklist-templates` | `lifecycle:manage` | List, not paged. Filters: `type`, `active` |
| `POST` | `/checklist-templates` | `lifecycle:manage` | Create with items |
| `GET` | `/checklist-templates/{id}` | `lifecycle:manage` | Detail |
| `PUT` | `/checklist-templates/{id}` | `lifecycle:manage` | Replace details and items |
| `GET` | `/checklists` | `lifecycle:manage` | Progress list. Filters: `type`, `status`, `departmentId`, `employeeId`, `overdue`. Sort: `startDate`, `employeeName` |
| `POST` | `/checklists` | `lifecycle:manage` | Start onboarding by hand |
| `GET` | `/checklists/{id}` | `lifecycle:manage` | Detail with tasks |
| `POST` | `/checklists/{id}/tasks` | `lifecycle:manage` | Add a task |
| `PUT` | `/checklist-tasks/{id}` | `lifecycle:manage` | Change title, assignee or due date |
| `POST` | `/checklist-tasks/{id}/complete` | `lifecycle:manage` or assignee | Mark complete |
| `POST` | `/checklist-tasks/{id}/reopen` | `lifecycle:manage` | Undo completion; reason required |
| `POST` | `/checklist-tasks/{id}/waive` | `lifecycle:manage` | Waive; reason required |
| `GET` | `/me/checklists` | Own | Own onboarding or offboarding checklists |
| `GET` | `/me/checklist-tasks` | Signed in | Tasks assigned to me, for any employee. Filter: `status` |
| `GET` | `/departures` | `lifecycle:manage` | List. Filters: `status`, `clearanceStatus`, `type`, `from`, `to`. Sort: `departureDate` |
| `POST` | `/departures` | `lifecycle:manage` | Record a departure and start offboarding |
| `GET` | `/departures/{id}` | `lifecycle:manage` | Detail with checklist and equipment |
| `PUT` | `/departures/{id}` | `lifecycle:manage` | Change date, type or reason while planned |
| `POST` | `/departures/{id}/clear` | `lifecycle:manage` | Confirm exit clearance |
| `POST` | `/departures/{id}/cancel` | `lifecycle:manage` | Employee stays; reason required |
| `GET` | `/equipment` | `lifecycle:manage` | List. Filters: `employeeId`, `returned`, `q` |
| `POST` | `/equipment` | `lifecycle:manage` | Record issued equipment |
| `POST` | `/equipment/{id}/return` | `lifecycle:manage` | Record a return |

## performance

[Specification](features/performance.md) · Mom Sothireak

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/review-cycles` | `performance:manage` or `:review:department` | List. Filter: `status`. Sort: `periodStart` |
| `POST` | `/review-cycles` | `performance:manage` | Create a draft with criteria |
| `GET` | `/review-cycles/{id}` | `performance:manage` or `:review:department` | Detail with progress |
| `PUT` | `/review-cycles/{id}` | `performance:manage` | Update a draft. When open, due dates only |
| `POST` | `/review-cycles/{id}/participants` | `performance:manage` | Add employees and reviewers |
| `POST` | `/review-cycles/{id}/open` | `performance:manage` | Open for submissions |
| `POST` | `/review-cycles/{id}/close` | `performance:manage` | Close |
| `GET` | `/reviews` | `performance:manage` or `:review:department` | List. Filters: `cycleId`, `departmentId`, `employeeId`, `status`, `assignedToMe`. Sort: `employeeName`, `finalScore` |
| `GET` | `/reviews/{id}` | `performance:manage` or reviewer | Detail |
| `PUT` | `/reviews/{id}/criteria` | `performance:manage` or reviewer | Set KPIs and weights for this employee |
| `PUT` | `/reviews/{id}/reviewer` | `performance:manage` | Change the reviewer |
| `PUT` | `/reviews/{id}/manager-evaluation` | Reviewer | Save or submit scores and comments |
| `POST` | `/reviews/{id}/finalize` | `performance:manage` or reviewer | Calculate and lock |
| `GET` | `/me/reviews` | Own | Own reviews, not paged |
| `GET` | `/me/reviews/{id}` | Own | Own review; manager part only after finalization |
| `PUT` | `/me/reviews/{id}/self-evaluation` | Own | Save or submit a self-evaluation |
| `GET` | `/improvement-plans` | `performance:manage` or `:review:department` | List. Filters: `employeeId`, `status`, `departmentId`. Sort: `dueDate` |
| `POST` | `/improvement-plans` | `performance:manage` or `:review:department` | Create |
| `GET` | `/improvement-plans/{id}` | `performance:manage` or supervisor | Detail |
| `PUT` | `/improvement-plans/{id}` | `performance:manage` or supervisor | Update details and objectives |
| `POST` | `/improvement-plans/{id}/close` | `performance:manage` or supervisor | Complete or cancel |
| `GET` | `/me/improvement-plans` | Own | Own plans, not paged |

## training

[Specification](features/training.md) · Mom Sothireak

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/training-programs` | Signed in | List. Employees never see `DRAFT`. Filters: `q`, `status`, `from`, `to`. Sort: `startDate`, `title` |
| `POST` | `/training-programs` | `training:manage` | Create a draft |
| `GET` | `/training-programs/{id}` | Signed in | Detail with free places and my participation |
| `PUT` | `/training-programs/{id}` | `training:manage` | Update |
| `POST` | `/training-programs/{id}/status` | `training:manage` | Open, close, complete or cancel |
| `POST` | `/training-programs/{id}/applications` | Own | Apply |
| `POST` | `/training-programs/{id}/participants` | `training:manage` | Add employees directly as approved |
| `GET` | `/training-participations` | `training:manage` | List. Filters: `programId`, `employeeId`, `departmentId`, `status`, `from`, `to`. Sort: `appliedAt`, `employeeName` |
| `POST` | `/training-participations/{id}/approve` | `training:manage` | Approve |
| `POST` | `/training-participations/{id}/reject` | `training:manage` | Reject; reason required |
| `POST` | `/training-participations/{id}/result` | `training:manage` | Record attendance and completion |
| `PUT` | `/training-participations/{id}/certificate` | `training:manage` | Upload a certificate (multipart) |
| `GET` | `/training-participations/{id}/certificate` | `training:manage` or own | Download the certificate |
| `GET` | `/me/training` | Own | Own training history |
| `POST` | `/me/training/{participationId}/withdraw` | Own | Withdraw before the start date |
| `GET` | `/development-activities` | `training:manage` | List. Filters: `employeeId`, `departmentId`, `status`. Sort: `dueDate` |
| `POST` | `/development-activities` | `training:manage` | Assign an activity |
| `PUT` | `/development-activities/{id}` | `training:manage` | Update, complete or cancel |
| `GET` | `/me/development-activities` | Own | Own activities, not paged |

## promotion

[Specification](features/promotion.md) · Khemrak Pasey

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/promotion-requests` | `promotion:request:all` or `:department` | List. Filters: `employeeId`, `departmentId`, `type`, `status`, `from`, `to`. Sort: `effectiveDate`, `createdAt` |
| `POST` | `/promotion-requests` | `promotion:request:all` or `:department` | Submit |
| `GET` | `/promotion-requests/{id}` | `promotion:request:all` or `:department` | Detail |
| `POST` | `/promotion-requests/{id}/approve` | `promotion:decide` | Approve |
| `POST` | `/promotion-requests/{id}/reject` | `promotion:decide` | Reject; reason required |
| `POST` | `/promotion-requests/{id}/cancel` | Requester or `promotion:decide` | Cancel before it is applied; reason required |
| `POST` | `/promotion-requests/{id}/apply` | `promotion:decide` | Change the assignment, once |
| `GET` | `/promotion-requests/salary-reviews` | `promotion:salary-review` | Approved or applied requests that need a salary decision |
| `POST` | `/promotion-requests/{id}/salary-review/no-change` | `promotion:salary-review` | Record that no salary change is needed |

## benefit

[Specification](features/benefit.md) · Long Mengchheang

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/benefit-types` | `benefit:read` | List, not paged. Filter: `active` |
| `POST` | `/benefit-types` | `benefit:manage` | Create |
| `PUT` | `/benefit-types/{id}` | `benefit:manage` | Update or deactivate |
| `GET` | `/benefit-types/{id}/eligible-employees` | `benefit:read` | Eligible employees and whether they are enrolled |
| `GET` | `/benefit-enrollments` | `benefit:read` | List. Filters: `employeeId`, `departmentId`, `benefitTypeId`, `category`, `status`. Sort: `employeeName`, `effectiveFrom` |
| `POST` | `/benefit-enrollments` | `benefit:manage` | Enroll an employee |
| `GET` | `/benefit-enrollments/{id}` | `benefit:read` | Detail |
| `POST` | `/benefit-enrollments/{id}/revise` | `benefit:manage` | Change details from a date, keeping the old record |
| `POST` | `/benefit-enrollments/{id}/end` | `benefit:manage` | End on a date; reason required |
| `POST` | `/benefit-enrollments/{id}/cancel` | `benefit:manage` | Cancel one that has not started; reason required |
| `GET` | `/me/benefits` | Own | Own current and past benefits, not paged |

## payroll

[Specification](features/payroll.md) · Long Mengchheang

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/compensations` | `compensation:manage` | List. Filters: `employeeId`, `departmentId`, `current`, `missing`. Sort: `employeeName`, `effectiveFrom` |
| `POST` | `/compensations` | `compensation:manage` | New terms from a date |
| `GET` | `/compensations/{id}` | `compensation:manage` | Detail with items |
| `PUT` | `/compensations/{id}` | `compensation:manage` | Correct terms that no finalized run has used |
| `POST` | `/compensations/{id}/items` | `compensation:manage` | Add a recurring allowance or deduction, optionally linked to a benefit |
| `POST` | `/compensations/{id}/items/{itemId}/end` | `compensation:manage` | End an item on a date |
| `GET` | `/payroll-runs` | `payroll:manage` | List. Filters: `year`, `status`. Sort: `periodMonth` |
| `POST` | `/payroll-runs` | `payroll:manage` | Create a draft for a month |
| `GET` | `/payroll-runs/{id}` | `payroll:manage` | Run with totals per currency and issue counts |
| `GET` | `/payroll-runs/{id}/eligible-employees` | `payroll:manage` | Who can be added, and why others cannot, not paged |
| `POST` | `/payroll-runs/{id}/entries` | `payroll:manage` | Add employees to a draft |
| `GET` | `/payroll-runs/{id}/entries` | `payroll:manage` | List. Filters: `q`, `departmentId`, `currency`, `paymentStatus`, `hasIssues`. Sort: `employeeName`, `netPay` |
| `POST` | `/payroll-runs/{id}/calculate` | `payroll:manage` | Collect sources and recalculate all entries |
| `GET` | `/payroll-runs/{id}/issues` | `payroll:manage` | Blocking issues and warnings, not paged |
| `POST` | `/payroll-runs/{id}/finalize` | `payroll:manage` | Lock the run |
| `DELETE` | `/payroll-runs/{id}` | `payroll:manage` | Discard a draft and release its sources |
| `GET` | `/payroll-runs/{id}/export` | `payroll:manage` | CSV of entries |
| `GET` | `/payroll-entries/{id}` | `payroll:manage` | Entry with lines and issues |
| `DELETE` | `/payroll-entries/{id}` | `payroll:manage` | Remove an employee from a draft |
| `POST` | `/payroll-entries/{id}/lines` | `payroll:manage` | Add a bonus, deduction or correction |
| `PUT` | `/payroll-entries/{id}/lines/{lineId}` | `payroll:manage` | Edit a manual line |
| `DELETE` | `/payroll-entries/{id}/lines/{lineId}` | `payroll:manage` | Remove a manual line |
| `POST` | `/payroll-entries/{id}/payment` | `payroll:manage` | Record external payment status and date |
| `GET` | `/payroll-entries/{id}/payslip` | `payroll:manage` | PDF payslip of a finalized entry |
| `GET` | `/me/payslips` | Own | Own finalized payslips. Filter: `year` |
| `GET` | `/me/payslips/{entryId}` | Own | Own payslip detail |
| `GET` | `/me/payslips/{entryId}/file` | Own | Own payslip PDF |
