# Requirements traceability

Requirement text comes from SRS v0.4. Every requirement needs a linked automated test or a recorded demonstration (SRS section 5). Put the ID in the test name so that a search finds it.

94 functional and 10 non-functional requirements.

## auth

Owner: Hong Thanbrathna · [Specification](features/auth.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| AUTH-01 | Users shall sign in and sign out using accounts managed by HRMS. | `POST /auth/login`; `POST /auth/refresh`; `POST /auth/logout` |
| AUTH-02 | Administrators shall create, deactivate and reset accounts using a password reset or temporary credential workflow. | `POST /auth/change-password`; `GET /users`; `POST /users`; `GET /users/{id}`; `PUT /users/{id}`; `POST /users/{id}/deactivate`; and more |
| AUTH-03 | Administrators shall assign one or more roles to accounts using a predefined permission matrix. | `PUT /users/{id}/roles`; `GET /roles` |
| AUTH-04 | The API shall enforce role permissions and ownership or assigned-department restrictions for every protected operation. | `GET /auth/me` |
| AUTH-05 | Deactivated accounts shall be denied access, including previously issued sessions or tokens. | `POST /users/{id}/deactivate` |

## employee

Owner: Khemrak Pasey · [Specification](features/employee.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| EMP-01 | HR shall create and update employee profiles with a system-generated unique staff ID, name, contact details, emergency contacts, hire date, employment type and status. | `POST /employees`; `GET /employees/{id}`; `PUT /employees/{id}` |
| EMP-02 | HR shall search and filter employees by name, department, position and status. | `GET /employees`; `GET /employees/lookup` |
| EMP-03 | HR shall attach authorized staff documents (PDF or image), with file type and size limits. | `GET /employees/{id}/documents`; `POST /employees/{id}/documents`; `GET /employees/{id}/documents/{documentId}/file`; `POST /employees/{id}/documents/{documentId}/archive` |
| EMP-04 | HR shall record employment status changes and effective dates while retaining historical data. | `POST /employees/{id}/status-changes`; `GET /employees/{id}/status-history` |
| EMP-05 | HR shall deactivate an employee without deleting employment, attendance, leave or payroll history. | `POST /employees/{id}/status-changes` |
| ACAD-01 | HR shall record lecturer rank, effective date and employment type. | `GET /employees/{id}/academic-profile`; `POST /employees/{id}/lecturer-ranks` |
| ACAD-02 | HR shall record degrees, institutions, fields and graduation years, and identify the highest qualification. | `GET /employees/{id}/academic-profile`; `POST /employees/{id}/degrees`; `PUT /employees/{id}/degrees/{degreeId}`; `DELETE /employees/{id}/degrees/{degreeId}` |
| ACAD-03 | HR shall record teachable subjects using internally maintained names or codes, without requiring AMS data. | `GET /employees/{id}/academic-profile`; `PUT /employees/{id}/subjects`; `GET /subjects`; `POST /subjects`; `PUT /subjects/{id}` |
| ACAD-04 | HR shall record certifications and their expiry dates, and filter lecturer qualifications by department. | `GET /employees/{id}/academic-profile`; `POST /employees/{id}/certifications`; `PUT /employees/{id}/certifications/{certificationId}`; `GET /employees/{id}/certifications/{certificationId}/file`; `DELETE /employees/{id}/certifications/{certificationId}`; `GET /lecturer-qualifications` |

## organization

Owner: Khemrak Pasey · [Specification](features/organization.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| ORG-01 | HR shall create, edit and archive departments, positions, job descriptions and department managers. | `GET /departments`; `POST /departments`; `GET /departments/{id}`; `PUT /departments/{id}`; `POST /departments/{id}/archive`; `POST /departments/{id}/restore`; and more |
| ORG-02 | HR shall assign a primary department and position to each employee, with effective dates. | `POST /employees` (employee); `GET /employee-assignments`; `POST /employee-assignments` |
| ORG-03 | The system shall display departments and reporting relationships in a tree or list. | `GET /organization-tree` |
| ORG-04 | The system shall block archival of units or positions with active assignments until staff are reassigned. | `POST /departments/{id}/archive`; `POST /positions/{id}/archive` |

## contract

Owner: Khemrak Pasey · [Specification](features/contract.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| CON-01 | HR shall record contract type, start date, optional end date, associated employee and employment terms. | `GET /contracts`; `POST /contracts`; `GET /contracts/{id}`; `PUT /contracts/{id}`; `PUT /contracts/{id}/file`; `GET /contracts/{id}/file` |
| CON-02 | Authorized payroll users shall maintain compensation terms linked to contracts with effective dates. | `POST /compensations` (payroll) |
| CON-03 | HR shall renew or replace contracts without overwriting past contract records. | `GET /contracts/{id}`; `POST /contracts/{id}/renew`; `POST /contracts/{id}/replace`; `POST /contracts/{id}/end`; `POST /contracts/{id}/cancel` |
| CON-04 | The system shall validate start/end dates and prevent conflicting active contracts for the same employment assignment. | `POST /contracts`. Rules 1-3 and a database constraint |
| CON-05 | The system shall display upcoming contract expirations and generate reminders using a configured lead time. | `GET /contracts/expiring`. Also a daily reminder job |

## attendance

Owner: Hong Thanbrathna · [Specification](features/attendance.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| ATT-01 | HR shall assign fixed workdays and start/end times to each employee; part-time schedules may use fewer days. | `GET /work-schedules`; `POST /work-schedules`; `POST /work-schedules/bulk` |
| ATT-02 | Employees shall check in and out with server timestamps. Duplicate open check-ins and checkout without a check-in shall be rejected. | `GET /me/attendance/today`; `POST /me/attendance/check-in`; `POST /me/attendance/check-out` |
| ATT-03 | The system shall calculate recorded duration, late arrival and early departure against the assigned schedule. | Calculated at check-in, check-out and correction |
| ATT-04 | The system shall flag missing checkouts and distinguish absence, approved leave, holidays and unscheduled days. | `GET /holidays`; `POST /holidays`; `PUT /holidays/{id}`; `DELETE /holidays/{id}`. Nightly job |
| ATT-05 | HR shall correct attendance with a required reason, retaining original and revised values. | `GET /attendance/{id}`; `POST /attendance/corrections` |
| ATT-06 | Employees shall request overtime with date, hours and reason; assigned managers shall approve or reject it. Only approved hours are eligible for payroll. | `POST /me/overtime-requests`; `POST /me/overtime-requests/{id}/cancel`; `GET /overtime-requests`; `POST /overtime-requests/{id}/approve`; `POST /overtime-requests/{id}/reject` |
| ATT-07 | Employees shall view their history; HR and authorized managers shall filter attendance and overtime by date and department. | `GET /me/attendance`; `GET /attendance`; `GET /attendance/{id}`; `GET /me/overtime-requests`; `GET /overtime-requests` |

## leave

Owner: Hong Thanbrathna · [Specification](features/leave.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| LV-01 | HR shall configure leave types, including annual, sick, personal, maternity and paternity leave, with paid/unpaid status, entitlements and balances. Working days and holidays are configurable; no statutory values are assumed. | `GET /leave-types`; `POST /leave-types`; `PUT /leave-types/{id}`; `GET /leave-balances`; `POST /leave-balances/grant`; `POST /leave-balances/{id}/adjust`; and more |
| LV-02 | Employees shall submit requests with leave type, dates, full/half-day selection, reason and optional supporting document. | `POST /me/leave-requests`; `GET /leave-requests/{id}/attachment` |
| LV-03 | The system shall count scheduled workdays, exclude configured holidays and account for half-days. | `POST /me/leave-requests/preview` |
| LV-04 | The system shall reject overlapping pending or approved requests and paid requests exceeding available balance after pending reservations. | `POST /me/leave-requests/preview` |
| LV-05 | The assigned manager or fallback HR approver shall approve or reject pending requests. Rejection requires a reason; self-approval is forbidden. | `GET /leave-requests`; `GET /leave-requests/{id}`; `POST /leave-requests/{id}/approve`; `POST /leave-requests/{id}/reject` |
| LV-06 | Approval shall deduct the balance exactly once. Rejection or pending cancellation shall release any reservation. HR may cancel approved future leave with a reason and restore the balance once. | `POST /me/leave-requests/{id}/cancel`; `POST /leave-requests/{id}/approve`; `POST /leave-requests/{id}/reject`; `POST /leave-requests/{id}/cancel` |
| LV-07 | Employees shall view balances and request history; managers and HR shall view a relevant department leave calendar. | `GET /leave-balances`; `GET /me/leave-balances`; `GET /me/leave-requests`; `GET /me/leave-requests/{id}`; `GET /leave-requests`; `GET /leave-calendar` |

## payroll

Owner: Long Mengchheang · [Specification](features/payroll.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| PAY-01 | Payroll officers shall define effective-dated base salary, pay currency, recurring allowances, deduction amounts and overtime rates per employee. | `GET /compensations`; `POST /compensations`; `GET /compensations/{id}`; `PUT /compensations/{id}`; `POST /compensations/{id}/items`; `POST /compensations/{id}/items/{itemId}/end` |
| PAY-02 | Payroll officers shall create a monthly pay period and specify eligible employees. Only one payroll entry per employee per period is allowed, including finalized runs. | `POST /payroll-runs`; `GET /payroll-runs/{id}/eligible-employees`; `POST /payroll-runs/{id}/entries`; `DELETE /payroll-runs/{id}`; `DELETE /payroll-entries/{id}` |
| PAY-03 | The system shall retrieve approved overtime and unpaid leave for the period and prevent duplicate use of the same source record. | `POST /payroll-runs/{id}/calculate` |
| PAY-04 | The system shall calculate gross pay as base salary plus allowances, bonuses and overtime, and net pay as gross pay minus deductions including unpaid leave. | `POST /payroll-runs/{id}/calculate` |
| PAY-05 | Payroll shall prorate unpaid leave using base salary divided by scheduled working days in the period, with a configured overtime rate. Zero-day schedules require manual review. | `POST /payroll-runs/{id}/calculate` |
| PAY-06 | Payroll officers shall add or edit draft bonuses, deductions and corrections with a reason. The system shall flag negative net salary, incomplete inputs or conflicting dates before finalization. | `GET /payroll-runs/{id}/issues`; `POST /payroll-entries/{id}/lines`; `PUT /payroll-entries/{id}/lines/{lineId}`; `DELETE /payroll-entries/{id}/lines/{lineId}` |
| PAY-07 | Payroll officers shall review and finalize a valid draft. Finalization shall snapshot inputs and totals, lock calculations and prevent ordinary edits. Corrections shall be recorded as adjustments in a future run. | `GET /payroll-runs/{id}/entries`; `POST /payroll-runs/{id}/finalize`; `GET /payroll-entries/{id}` |
| PAY-08 | The system shall generate an individual PDF payslip showing period, pay currency, earnings, deductions and net pay. Only the employee and authorized payroll users may access it. | `GET /payroll-entries/{id}/payslip`; `GET /me/payslips`; `GET /me/payslips/{entryId}`; `GET /me/payslips/{entryId}/file` |
| PAY-09 | Payroll officers shall record external payment status and payment date, and view payroll history and authorized exports. Payment status does not alter finalized salary amounts. | `GET /payroll-runs`; `GET /payroll-runs/{id}`; `GET /payroll-runs/{id}/export`; `POST /payroll-entries/{id}/payment` |

## recruitment

Owner: Mom Sothireak · [Specification](features/recruitment.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| REC-01 | HR shall create and manage job openings with title, department, description and status. | `GET /job-openings`; `POST /job-openings`; `GET /job-openings/{id}`; `PUT /job-openings/{id}` |
| REC-02 | HR shall record applicants with contact details, application date and CV attachment. | `GET /applicants`; `POST /applicants`; `GET /applicants/{id}`; `PUT /applicants/{id}`; `GET /applicants/{id}/files/{fileId}` |
| REC-03 | HR shall move applicants through applied, shortlisted, interview, offer, hired or rejected stages and retain stage history. | `GET /applicants/{id}`; `POST /applicants/{id}/stage` |
| REC-04 | HR shall schedule interviews and record authorized interview notes and outcomes. | `POST /applicants/{id}/interviews`; `GET /interviews`; `PUT /interviews/{id}`; `POST /interviews/{id}/result`; `POST /interviews/{id}/cancel` |
| REC-05 | HR shall convert a hired applicant into an employee once, avoiding duplicate records and initiating onboarding. | `POST /applicants/{id}/hire` |
| REC-06 | HR shall publish and close job vacancies on a public careers page; applicants shall submit contact details, a CV and supporting documents through a validated form. Public users shall not access other applicants or HR records. | `GET /public/jobs`; `GET /public/jobs/{slug}`; `POST /public/jobs/{slug}/applications`; `POST /job-openings/{id}/publish`; `POST /job-openings/{id}/close` |
| REC-07 | The system shall apply request rate limits and file validation to public applications; HR shall receive and review submissions in the applicant queue. | `POST /public/jobs/{slug}/applications`; `GET /applicants` |

## lifecycle

Owner: Mom Sothireak · [Specification](features/lifecycle.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| LIFE-01 | HR shall configure checklist templates for new hires and departing staff. | `GET /checklist-templates`; `POST /checklist-templates`; `GET /checklist-templates/{id}`; `PUT /checklist-templates/{id}` |
| LIFE-02 | The system shall create a checklist for an employee when onboarding or offboarding starts and allow task assignment and due dates. | `POST /checklists`; `POST /checklists/{id}/tasks`; `PUT /checklist-tasks/{id}`; `POST /departures`. Also started by hiring |
| LIFE-03 | Assigned users shall mark checklist items complete and HR shall view progress and outstanding items. | `GET /checklists`; `GET /checklists/{id}`; `POST /checklist-tasks/{id}/complete`; `POST /checklist-tasks/{id}/reopen`; `GET /me/checklist-tasks` |
| LIFE-04 | HR shall record departure date and reason, complete or explicitly waive outstanding tasks, and deactivate access on the recorded departure date while preserving history. | `POST /checklist-tasks/{id}/waive`; `GET /departures`; `POST /departures`; `PUT /departures/{id}`; `POST /departures/{id}/cancel` |
| LIFE-05 | HR shall record document verification and orientation tasks, equipment issued and returned, resignation or termination details, and exit clearance status. | `POST /checklist-tasks/{id}/complete`; `GET /departures/{id}`; `POST /departures/{id}/clear`; `GET /equipment`; `POST /equipment`; `POST /equipment/{id}/return` |

## performance

Owner: Mom Sothireak · [Specification](features/performance.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| PERF-01 | HR shall create evaluation cycles with dates, participating staff and predefined review criteria. | `GET /review-cycles`; `POST /review-cycles`; `GET /review-cycles/{id}`; `PUT /review-cycles/{id}`; `POST /review-cycles/{id}/participants`; `POST /review-cycles/{id}/open`; and more |
| PERF-02 | HR or the assigned manager shall define employee KPIs or weighted criteria; weights must total 100 percent when weighted scoring is used. | `PUT /reviews/{id}/criteria` |
| PERF-03 | Employees shall submit self-evaluations and managers shall submit scores and comments within the assigned cycle. | `PUT /reviews/{id}/manager-evaluation`; `PUT /me/reviews/{id}/self-evaluation` |
| PERF-04 | The system shall calculate the weighted score where enabled and allow authorized HR or managers to finalize a review; employees may view finalized results. | `POST /reviews/{id}/finalize`; `GET /me/reviews`; `GET /me/reviews/{id}` |
| PERF-05 | The system shall retain past finalized evaluations and restrict their visibility to the employee and authorized reviewers or HR. | `GET /reviews`; `GET /reviews/{id}` |
| PERF-06 | HR and assigned supervisors shall record improvement plans with objectives, due dates, progress and completion status; access shall follow review permissions. | `GET /improvement-plans`; `POST /improvement-plans`; `GET /improvement-plans/{id}`; `PUT /improvement-plans/{id}`; `POST /improvement-plans/{id}/close`; `GET /me/improvement-plans` |

## training

Owner: Mom Sothireak · [Specification](features/training.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| TRN-01 | HR shall create training programs with dates, description, capacity and status. | `GET /training-programs`; `POST /training-programs`; `GET /training-programs/{id}`; `PUT /training-programs/{id}`; `POST /training-programs/{id}/status` |
| TRN-02 | Employees shall apply for available training; HR shall approve or reject applications and record participation. | `GET /training-programs`; `POST /training-programs/{id}/applications`; `POST /training-programs/{id}/participants`; `POST /training-participations/{id}/approve`; `POST /training-participations/{id}/reject`; `POST /me/training/{participationId}/withdraw` |
| TRN-03 | HR shall record attendance, completion and certificates; employees shall view their own training history. | `POST /training-participations/{id}/result`; `PUT /training-participations/{id}/certificate`; `GET /training-participations/{id}/certificate`; `GET /me/training` |
| TRN-04 | HR shall filter training participation and completed programs, and assign professional development activities. | `GET /training-participations`; `GET /development-activities`; `POST /development-activities`; `PUT /development-activities/{id}`; `GET /me/development-activities` |

## promotion

Owner: Khemrak Pasey · [Specification](features/promotion.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| PROM-01 | HR or an assigned manager shall submit a promotion or transfer request with proposed department, position, effective date and reason. | `POST /promotion-requests`; `GET /promotion-requests/{id}` |
| PROM-02 | Authorized HR shall approve or reject requests with a recorded decision; self-approval is forbidden. | `POST /promotion-requests/{id}/approve`; `POST /promotion-requests/{id}/reject`; `POST /promotion-requests/{id}/cancel` |
| PROM-03 | HR shall apply approved changes on the effective date exactly once, retaining prior assignments and promotion/transfer history. | `GET /promotion-requests`; `POST /promotion-requests/{id}/apply` |
| PROM-04 | Authorized payroll staff shall separately approve and record any associated salary adjustment with effective date; historical finalized pay shall not change. | `POST /compensations` (payroll); `GET /promotion-requests/salary-reviews`; `POST /promotion-requests/{id}/salary-review/no-change` |

## benefit

Owner: Long Mengchheang · [Specification](features/benefit.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| BEN-01 | HR shall configure benefit types such as insurance, allowances and other employee benefits, with eligibility criteria. | `GET /benefit-types`; `POST /benefit-types`; `PUT /benefit-types/{id}` |
| BEN-02 | Authorized HR shall assign, update or end benefit enrollment with effective dates and preserve benefit history. | `GET /benefit-enrollments`; `POST /benefit-enrollments`; `GET /benefit-enrollments/{id}`; `POST /benefit-enrollments/{id}/revise`; `POST /benefit-enrollments/{id}/end`; `POST /benefit-enrollments/{id}/cancel` |
| BEN-03 | HR shall record insurance provider and reference details without external insurance integration; employees shall view their own permitted benefit records. | `POST /benefit-enrollments`; `GET /me/benefits` |
| BEN-04 | Authorized users shall report benefit enrollment and eligibility; payroll officers shall link applicable allowance amounts to the existing pay configuration without duplicate earnings. | `POST /compensations/{id}/items` (payroll); `GET /benefit-types/{id}/eligible-employees`; `GET /benefit-enrollments`; `GET /reports/benefits` (report) |

## selfservice

Owner: Vy Seoul · [Specification](features/selfservice.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| SELF-01 | Employees shall view their own profile, current contract summary and work schedule. | `GET /me`; `GET /me/contract`; `GET /me/work-schedule` |
| SELF-02 | Employees shall update their own permitted contact information; HR controls employment fields. | `PUT /me/contact` |
| SELF-03 | Employees shall access their own attendance, overtime, leave balances and requests from a personal workspace. | `GET /me/attendance` (attendance); `GET /me/overtime-requests` (attendance); `GET /me/leave-balances` (leave); `GET /me/leave-requests` (leave). Served by attendance and leave |
| SELF-04 | Employees shall access their own finalized payslips, checklists and finalized performance reviews. | `GET /me/payslips` (payroll); `GET /me/checklists` (lifecycle); `GET /me/reviews` (performance). Served by payroll, lifecycle and performance |
| SELF-05 | Employees shall submit HR document requests with type and reason; HR shall approve, reject or fulfill requests and provide authorized access to the resulting document. | `GET /me/document-requests`; `POST /me/document-requests`; `POST /me/document-requests/{id}/cancel`; `GET /me/document-requests/{id}/file`; `GET /document-requests`; `GET /document-requests/{id}`; and more |

## notification

Owner: Vy Seoul · [Specification](features/notification.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| NOT-01 | The system shall create in-app notifications for assigned approvals, request decisions, contract expirations and assigned checklist tasks. | `NotificationSender`; see [types](module-interfaces.md#2-notification-types) |
| NOT-02 | The system shall notify employees when their payslip or finalized evaluation becomes available, without exposing salary or evaluation details in the notification. | `PAYSLIP_AVAILABLE`, `REVIEW_FINALIZED` |
| NOT-03 | Users shall view and mark their own notifications read; reminders shall avoid duplicate delivery for the same event. | `GET /me/notifications`; `GET /me/notifications/unread-count`; `POST /me/notifications/{id}/read`; `POST /me/notifications/read-all` |
| NOT-04 | HR shall publish announcements to selected staff; the system shall provide training and performance review reminders and recruitment status updates to appropriate authorized users. | `GET /me/announcements`; `GET /announcements`; `POST /announcements`; `GET /announcements/{id}`; `PUT /announcements/{id}`; `POST /announcements/{id}/publish`; and more |

## report

Owner: Mom Sothireak · [Specification](features/report.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| REP-01 | Authorized HR and management shall view headcount by department, status, employment type and academic qualification. | `GET /reports/headcount`; `GET /reports/dashboard` |
| REP-02 | Authorized users shall filter attendance, overtime and leave summaries by employee, department and date period. | `GET /reports/attendance`; `GET /reports/overtime`; `GET /reports/leave` |
| REP-03 | Authorized payroll users shall view monthly gross pay, deductions and net pay totals grouped by currency and payment status. | `GET /reports/payroll-totals` |
| REP-04 | Authorized users shall export permitted report data as CSV with filters applied; payroll and private employee data shall follow access restrictions. | `GET /reports/{report}/export` |
| REP-05 | Authorized HR shall view hires, departures, turnover (departures divided by average headcount for the selected period), recruitment stages, training completion, benefits enrollment and performance summaries, with a zero-denominator result marked unavailable. | `GET /reports/turnover`; `GET /reports/recruitment`; `GET /reports/training`; `GET /reports/benefits`; `GET /reports/performance`; `GET /reports/dashboard` |

## administration

Owner: Hong Thanbrathna · [Specification](features/administration.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| ADM-01 | Administrators and authorized HR users shall configure organization details, calendars, work schedules and business settings appropriate to their roles. | `POST /work-schedules/bulk` (attendance); `POST /holidays` (attendance); `GET /settings/organization`; `GET /settings`; `PUT /settings/{key}` |
| ADM-02 | The system shall audit changes to accounts, roles, compensation, contracts, attendance, leave, promotions, transfers, benefit enrollment, reviews and payroll decisions with actor, time and record reference. | `AuditRecorder`; see "Audits" in every feature file |
| ADM-03 | Authorized auditors shall search and read audit history; application users shall not edit or delete it through ordinary screens. | `GET /audit-events`; `GET /audit-events/{id}` |
| ADM-04 | The system shall retain historical records and display clear validation errors when a setting or operation conflicts with existing data. | `PUT /settings/{key}` |

## Non-functional

| ID | Requirement | Where it is addressed |
| --- | --- | --- |
| NFR-01 | Use secure password hashing and HTTPS in hosted deployments. Protect authentication tokens and invalidate sessions on account deactivation. | [security.md](security.md#1-authentication) |
| NFR-02 | Enforce access permissions on the API; test own-record, department and payroll access separately. | [security.md](security.md#5-resource-level-access) |
| NFR-03 | Validate inputs and file uploads; rate-limit public application submissions. Do not include passwords, salary values or private documents in logs or general notifications. | [security.md](security.md#7-input-and-transport), [files](api-conventions.md#7-files) |
| NFR-04 | Use atomic updates and database constraints to prevent duplicate leave deductions, payroll entries, attendance records and assignment changes. | [database.md](database.md#3-constraints-that-protect-integrity) |
| NFR-05 | Use decimal monetary arithmetic and documented currency-specific rounding. Retain finalized payroll inputs and totals for historical accuracy. | [payroll](features/payroll.md#calculation) |
| NFR-06 | Provide usable desktop and mobile layouts with visible labels, clear validation errors and keyboard-accessible primary forms. | HRMS-Frontend, `docs/ui-guidelines.md` |
| NFR-07 | Proposed demo target: 95% of employee list/search requests complete within 2 seconds on a seeded 100-employee dataset with five concurrent test users; record environment. | [testing.md](testing.md#5-non-functional-checks) |
| NFR-08 | Use fictional data for development and demonstration. Store sensitive attachments privately and authorize access before download. | [security.md](security.md#6-sensitive-data), [data rules](database.md#5-data-rules) |
| NFR-09 | Document database backups and restoration; verify one restore with sample data. | [deployment.md](deployment.md#5-backup-and-restore-nfr-09) |
| NFR-10 | Maintain shared source control, setup instructions, database migrations, API documentation and automated tests for critical workflows. | [development-workflow.md](development-workflow.md) |
