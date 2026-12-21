# API index

All 278 endpoints, relative to `/api/v1`. Details, fields and error codes are in the linked feature file. Shared rules are in [api-conventions.md](api-conventions.md).

Update this file in the same pull request as any path or access change.

| Module | Owner | Endpoints |
| --- | --- | --- |
| [auth](#auth) | Hong Thanbrathna | 14 |
| [employee](#employee) | Khemrak Pasey | 25 |
| [organization](#organization) | Khemrak Pasey | 15 |
| [contract](#contract) | Khemrak Pasey | 11 |
| [attendance](#attendance) | Hong Thanbrathna | 20 |
| [leave](#leave) | Hong Thanbrathna | 20 |
| [payroll](#payroll) | Long Mengchheang | 27 |
| [recruitment](#recruitment) | Mom Sothireak | 21 |
| [lifecycle](#lifecycle) | Mom Sothireak | 23 |
| [performance](#performance) | Mom Sothireak | 22 |
| [training](#training) | Mom Sothireak | 19 |
| [promotion](#promotion) | Khemrak Pasey | 9 |
| [benefit](#benefit) | Long Mengchheang | 11 |
| [selfservice](#selfservice) | Vy Seoul | 13 |
| [notification](#notification) | Vy Seoul | 11 |
| [report](#report) | Mom Sothireak | 12 |
| [administration](#administration) | Hong Thanbrathna | 5 |

## auth

[Specification](features/auth.md) · Hong Thanbrathna

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `POST` | `/auth/login` | Public | Sign in; sets the refresh cookie |
| `POST` | `/auth/refresh` | Public (cookie) | New access token; rotates the cookie |
| `POST` | `/auth/logout` | Public (cookie) | Revoke this session, clear the cookie; `204` |
| `GET` | `/auth/me` | Signed in | Current user, roles, permissions |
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

## employee

[Specification](features/employee.md) · Khemrak Pasey

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/employees` | `employee:read:all` or `:department` | Search. Filters: `q` (name, staff number, email), `departmentId`, `positionId`, `status`, `employmentType`. Sort: `fullName`, `staffNo`, `hireDate` |
| `GET` | `/employees/lookup` | `employee:lookup` | Active employees for pickers; returns `EmployeeSummary`. Filters: `q`, `departmentId` |
| `POST` | `/employees` | `employee:write` | Create an employee and first assignment |
| `GET` | `/employees/{id}` | `employee:read:all` or `:department` | Full profile. A manager gets work details only |
| `PUT` | `/employees/{id}` | `employee:write` | Update the profile |
| `POST` | `/employees/{id}/status-changes` | `employee:write` | Change status with an effective date |
| `GET` | `/employees/{id}/status-history` | `employee:read:all` | Status history, not paged |
| `GET` | `/employees/{id}/documents` | `employee-document:manage` | Staff documents, not paged |
| `POST` | `/employees/{id}/documents` | `employee-document:manage` | Upload a document (multipart) |
| `GET` | `/employees/{id}/documents/{documentId}/file` | `employee-document:manage` | Download |
| `POST` | `/employees/{id}/documents/{documentId}/archive` | `employee-document:manage` | Hide without deleting |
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

## organization

[Specification](features/organization.md) · Khemrak Pasey

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/departments` | Signed in | List, not paged. Filters: `q`, `archived` (default false) |
| `POST` | `/departments` | `organization:write` | Create |
| `GET` | `/departments/{id}` | Signed in | Detail with manager and active staff count |
| `PUT` | `/departments/{id}` | `organization:write` | Update, including manager and parent |
| `POST` | `/departments/{id}/archive` | `organization:write` | Archive |
| `POST` | `/departments/{id}/restore` | `organization:write` | Undo archive |
| `GET` | `/positions` | Signed in | List, not paged. Filters: `departmentId`, `q`, `archived` |
| `POST` | `/positions` | `organization:write` | Create |
| `GET` | `/positions/{id}` | Signed in | Detail with job description |
| `PUT` | `/positions/{id}` | `organization:write` | Update |
| `POST` | `/positions/{id}/archive` | `organization:write` | Archive |
| `POST` | `/positions/{id}/restore` | `organization:write` | Undo archive |
| `GET` | `/employee-assignments` | `employee:read:all` or `:department` | History of one employee, newest first. `employeeId`* |
| `POST` | `/employee-assignments` | `organization:write` | Reassign directly, for corrections and reorganizations |
| `GET` | `/organization-tree` | Signed in | Department tree with managers; `includePositions` |

## contract

[Specification](features/contract.md) · Khemrak Pasey

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/contracts` | `contract:read:all` | List. Filters: `employeeId`, `departmentId`, `type`, `status`, `endsFrom`, `endsTo`. Sort: `startDate`, `endDate` |
| `POST` | `/contracts` | `contract:write` | Create |
| `GET` | `/contracts/{id}` | `contract:read:all` | Detail with previous and next contract |
| `PUT` | `/contracts/{id}` | `contract:write` | Correct a contract that has not started |
| `POST` | `/contracts/{id}/renew` | `contract:write` | New contract that follows this one |
| `POST` | `/contracts/{id}/replace` | `contract:write` | End this contract early and start another |
| `POST` | `/contracts/{id}/end` | `contract:write` | End early without a successor |
| `POST` | `/contracts/{id}/cancel` | `contract:write` | Cancel one that has not started; reason required |
| `PUT` | `/contracts/{id}/file` | `contract:write` | Attach the signed copy (multipart) |
| `GET` | `/contracts/{id}/file` | `contract:write` | Download the signed copy |
| `GET` | `/contracts/expiring` | `contract:read:all` | Contracts ending soon, not paged. `withinDays`, default from settings |

## attendance

[Specification](features/attendance.md) · Hong Thanbrathna

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/work-schedules` | `schedule:manage` | Schedule history of one employee, not paged. `employeeId`* |
| `POST` | `/work-schedules` | `schedule:manage` | Assign a schedule from a date |
| `POST` | `/work-schedules/bulk` | `schedule:manage` | Assign one schedule to several employees |
| `GET` | `/holidays` | Signed in | Holidays of a `year`*, not paged |
| `POST` | `/holidays` | `calendar:manage` | Add a holiday |
| `PUT` | `/holidays/{id}` | `calendar:manage` | Change a future holiday |
| `DELETE` | `/holidays/{id}` | `calendar:manage` | Remove a future holiday |
| `GET` | `/me/attendance/today` | Own | Today's schedule and record |
| `POST` | `/me/attendance/check-in` | Own | Check in with server time |
| `POST` | `/me/attendance/check-out` | Own | Check out with server time |
| `GET` | `/me/attendance` | Own | Own history. Filters: `from`*, `to`* |
| `GET` | `/attendance` | `attendance:read:all` or `:department` | List. Filters: `from`*, `to`*, `departmentId`, `employeeId`, `status`, `lateOnly`. Sort: `workDate`, `employeeName` |
| `GET` | `/attendance/{id}` | `attendance:read:all` or `:department` | Detail with correction history |
| `POST` | `/attendance/corrections` | `attendance:correct` | Correct or add a day |
| `GET` | `/me/overtime-requests` | Own | Own requests. Filters: `status`, `from`, `to` |
| `POST` | `/me/overtime-requests` | Own | Request overtime |
| `POST` | `/me/overtime-requests/{id}/cancel` | Own | Cancel a pending request |
| `GET` | `/overtime-requests` | `overtime:decide:all`, `:department` or approver | List. Filters: `status`, `departmentId`, `employeeId`, `from`, `to`, `assignedToMe`. Sort: `workDate`, `createdAt` |
| `POST` | `/overtime-requests/{id}/approve` | `overtime:decide:all` or approver | Approve |
| `POST` | `/overtime-requests/{id}/reject` | `overtime:decide:all` or approver | Reject; reason required |

## leave

[Specification](features/leave.md) · Hong Thanbrathna

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/leave-types` | Signed in | List, not paged. Filter: `active` |
| `POST` | `/leave-types` | `leave-type:manage` | Create |
| `PUT` | `/leave-types/{id}` | `leave-type:manage` | Update or deactivate |
| `GET` | `/leave-balances` | `leave:read:all` | List. Filters: `year`*, `departmentId`, `employeeId`, `leaveTypeId`. Sort: `employeeName` |
| `POST` | `/leave-balances/grant` | `leave-balance:adjust` | Create missing balances for a year from the default entitlements |
| `POST` | `/leave-balances/{id}/adjust` | `leave-balance:adjust` | Change the entitlement; reason required |
| `GET` | `/leave-balances/{id}/entries` | `leave:read:all` | Balance history, not paged |
| `GET` | `/me/leave-balances` | Own | Own balances for a `year` |
| `GET` | `/me/leave-requests` | Own | Own requests. Filters: `status`, `year` |
| `POST` | `/me/leave-requests/preview` | Own | Count days and check rules without saving |
| `POST` | `/me/leave-requests` | Own | Submit (multipart, attachment optional) |
| `GET` | `/me/leave-requests/{id}` | Own | Own request detail |
| `POST` | `/me/leave-requests/{id}/cancel` | Own | Cancel a pending request |
| `GET` | `/leave-requests` | `leave:read:all`, `:department` or approver | List. Filters: `status`, `departmentId`, `employeeId`, `leaveTypeId`, `from`, `to`, `assignedToMe`. Sort: `startDate`, `createdAt` |
| `GET` | `/leave-requests/{id}` | `leave:read:all`, approver or own | Detail with balance after approval |
| `GET` | `/leave-requests/{id}/attachment` | `leave:read:all`, approver or own | Download the attachment |
| `POST` | `/leave-requests/{id}/approve` | `leave:decide:all` or approver | Approve |
| `POST` | `/leave-requests/{id}/reject` | `leave:decide:all` or approver | Reject; reason required |
| `POST` | `/leave-requests/{id}/cancel` | `leave:cancel-approved` | Cancel approved future leave; reason required |
| `GET` | `/leave-calendar` | `leave:read:all` or `:department` | Pending and approved leave, not paged. `from`*, `to`* (up to 62 days), `departmentId` |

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

## selfservice

[Specification](features/selfservice.md) · Vy Seoul

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/me` | Own | Own profile |
| `PUT` | `/me/contact` | Own | Update own contact details |
| `GET` | `/me/contract` | Own | Current contract summary |
| `GET` | `/me/work-schedule` | Own | Schedule for a range. `from`*, `to`* (up to 62 days) |
| `GET` | `/me/document-requests` | Own | Own requests. Filter: `status` |
| `POST` | `/me/document-requests` | Own | Submit a request |
| `POST` | `/me/document-requests/{id}/cancel` | Own | Cancel while pending |
| `GET` | `/me/document-requests/{id}/file` | Own | Download the finished document |
| `GET` | `/document-requests` | `document-request:manage` | HR queue. Filters: `status`, `type`, `departmentId`, `employeeId`. Sort: `createdAt` |
| `GET` | `/document-requests/{id}` | `document-request:manage` | Detail |
| `POST` | `/document-requests/{id}/approve` | `document-request:manage` | Accept |
| `POST` | `/document-requests/{id}/reject` | `document-request:manage` | Reject; reason required |
| `POST` | `/document-requests/{id}/fulfill` | `document-request:manage` | Upload the document (multipart) and finish |

## notification

[Specification](features/notification.md) · Vy Seoul

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/me/notifications` | Signed in | Own notifications, newest first. Filters: `unread`, `type` |
| `GET` | `/me/notifications/unread-count` | Signed in | `{ "count": 3 }` |
| `POST` | `/me/notifications/{id}/read` | Signed in | Mark one read; `204` |
| `POST` | `/me/notifications/read-all` | Signed in | Mark all read; `204` |
| `GET` | `/me/announcements` | Signed in | Current announcements for me |
| `GET` | `/announcements` | `announcement:manage` | List. Filters: `status`, `q`. Sort: `publishedAt` |
| `POST` | `/announcements` | `announcement:manage` | Create a draft |
| `GET` | `/announcements/{id}` | `announcement:manage` | Detail with recipient and read counts |
| `PUT` | `/announcements/{id}` | `announcement:manage` | Edit a draft |
| `POST` | `/announcements/{id}/publish` | `announcement:manage` | Publish and notify |
| `POST` | `/announcements/{id}/withdraw` | `announcement:manage` | Hide a published one |

## report

[Specification](features/report.md) · Mom Sothireak

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/reports/headcount` | `report:workforce` | `groupBy`* (`DEPARTMENT`, `STATUS`, `EMPLOYMENT_TYPE`, `QUALIFICATION`), `asOf` |
| `GET` | `/reports/attendance` | `report:operations:*` | Totals per employee or department. `from`*, `to`*, `groupBy`*, `departmentId`, `employeeId` |
| `GET` | `/reports/overtime` | `report:operations:*` | Approved hours; same filters |
| `GET` | `/reports/leave` | `report:operations:*` | Days per leave type; same filters |
| `GET` | `/reports/payroll-totals` | `report:payroll` | `fromMonth`*, `toMonth`*, `currency`, `paymentStatus` |
| `GET` | `/reports/turnover` | `report:workforce` | `from`*, `to`*, `departmentId` |
| `GET` | `/reports/recruitment` | `report:workforce` | Applicants per stage. `from`*, `to`*, `jobOpeningId` |
| `GET` | `/reports/training` | `report:workforce` | Completion per program. `from`*, `to`*, `departmentId` |
| `GET` | `/reports/benefits` | `report:workforce` or `benefit:read` | Enrollment per type. `asOf`, `departmentId` |
| `GET` | `/reports/performance` | `report:workforce` | Completion and average score per department. `cycleId`* |
| `GET` | `/reports/dashboard` | `report:workforce` | Headline figures and small series for the HR dashboard |
| `GET` | `/reports/{report}/export` | Same as the report | CSV with the same filters |

## administration

[Specification](features/administration.md) · Hong Thanbrathna

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/settings/organization` | Signed in | Organization name, address and contact email |
| `GET` | `/settings` | `setting:system`, `setting:hr` or `setting:payroll` | Settings in the caller's categories, not paged |
| `PUT` | `/settings/{key}` | Permission of the setting's category | Change one value |
| `GET` | `/audit-events` | `audit:read` | Search. Filters: `from`, `to`, `actorUserId`, `action`, `recordType`, `recordId`, `subjectEmployeeId`. Sort: `occurredAt` |
| `GET` | `/audit-events/{id}` | `audit:read` | Detail with before and after |
