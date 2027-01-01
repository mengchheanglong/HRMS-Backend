# Requirements traceability

**Required:** 82 requirements of the detailed HRMS specification (PUB05, review draft of 24 December 2026): 61 functional (FR), 10 cross-cutting (XR) and 11 integration (IR). Every one needs an automated test, or a recorded demonstration. Put the ID in the test name so that a search finds it. The full text and the acceptance criteria are in the specification; the titles below only help to find them.

**Extras:** requirements of SRS v0.4 that the team keeps. They have their own section at the end.

In feature files, `01-02` in the "Req" column means FR-HRMS-01-02, `XR-07` means XR-HRMS-07 and `IR-03` means IR-HRMS-03.

## HRMS01 Employee information

Khemrak Pasey · [employee](features/employee.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-01-01 | Create an employee record | ``POST` `/employees``; ``POST` `/employees/{id}/discard`` |
| FR-HRMS-01-02 | Prevent duplicate employees | ``POST` `/employees/duplicate-check``; ``POST` `/employees`` |
| FR-HRMS-01-03 | Maintain the shared work fields | ``GET` `/employees/{id}``; ``PUT` `/employees/{id}`` |
| FR-HRMS-01-04 | Keep private fields separate | ``GET` `/employees/{id}/private-profile``; ``PUT` `/employees/{id}/private-profile`` |
| FR-HRMS-01-05 | Find employees and show history | ``GET` `/employees``; ``GET` `/employees/lookup``; ``GET` `/employees/{id}/history`` |

## HRMS02 Organizational structure

Khemrak Pasey · [organization](features/organization.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-02-01 | Maintain organizational units | ``GET` `/departments``; ``GET` `/organization-tree``; ``POST` `/departments``; ``PUT` `/departments/{id}``; and 1 more |
| FR-HRMS-02-02 | Keep the hierarchy valid | ``PUT` `/departments/{id}``; ``GET` `/departments/{id}/usage``; ``POST` `/departments/{id}/deactivate`` |
| FR-HRMS-02-03 | Maintain positions | ``GET` `/positions``; ``POST` `/positions``; ``PUT` `/positions/{id}``; ``POST` `/positions/{id}/deactivate``; and 1 more |
| FR-HRMS-02-04 | Maintain direct reporting lines | ``GET` `/reporting-lines``; ``POST` `/reporting-lines``; ``POST` `/reporting-lines/{id}/end`` |
| FR-HRMS-02-05 | Move pending decisions when a reporting line changes | ``POST` `/reporting-lines``; ``POST` `/reporting-lines/{id}/end``; `DecisionRouter`; every reporting-line change |

## HRMS03 Employment and appointment

Khemrak Pasey · [employment](features/employment.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-03-01 | Record an appointment | ``GET` `/appointments``; ``POST` `/appointments``; ``PUT` `/appointments/{id}``; ``POST` `/appointments/{id}/cancel`` |
| FR-HRMS-03-02 | Register an employee with the first appointment | ``POST` `/appointments/{id}/apply`` |
| FR-HRMS-03-03 | Change unit or position through the appointment | ``POST` `/appointments/{id}/apply`` |
| FR-HRMS-03-04 | Apply an employment status change | ``GET` `/employees/{id}/status-changes/preview``; ``POST` `/employees/{id}/status-changes`` |
| FR-HRMS-03-05 | Review consequences without automatic decisions | ``GET` `/employees/{id}/status-changes/preview``; ``GET` `/employees/{id}/open-matters`` |

## HRMS04 Contracts

Mom Sothireak · [contract](features/contract.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-04-01 | Record contract metadata | ``GET` `/contracts``; ``POST` `/contracts``; ``GET` `/contracts/{id}``; ``PUT` `/contracts/{id}``; and 2 more |
| FR-HRMS-04-02 | Link the protected contract file | ``POST` `/contracts/{id}/file``; ``GET` `/contracts/{id}/file`` |
| FR-HRMS-04-03 | Renew or close a contract | ``POST` `/contracts``; ``PUT` `/contracts/{id}``; ``POST` `/contracts/{id}/confirm``; ``PUT` `/contracts/{id}/renewal-status``; and 1 more |
| FR-HRMS-04-04 | Remind about contract expiry | ``GET` `/contracts/expiring`` |

## HRMS05 Employee documents

Mom Sothireak · [document](features/document.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-05-01 | Upload a document safely | ``POST` `/employees/{id}/documents`` |
| FR-HRMS-05-02 | Classify documents and control visibility | ``GET` `/employees/{id}/documents``; ``POST` `/employees/{id}/documents``; ``GET` `/documents/{id}``; ``PUT` `/documents/{id}`` |
| FR-HRMS-05-03 | Authorize every download | ``GET` `/documents/{id}/versions/{number}/file``; ``GET` `/me/documents``; ``GET` `/me/documents/{id}/file`` |
| FR-HRMS-05-04 | Replace or withdraw a document | ``GET` `/documents/{id}``; ``POST` `/documents/{id}/versions``; ``POST` `/documents/{id}/withdraw``; ``GET` `/documents/{id}/versions/{number}/file`` |

## HRMS08 Work schedules

Mom Sothireak · [attendance](features/attendance.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-08-01 | Maintain work patterns | ``GET` `/work-patterns``; ``POST` `/work-patterns``; ``PUT` `/work-patterns/{id}``; ``POST` `/work-patterns/{id}/deactivate`` |
| FR-HRMS-08-02 | Assign a schedule to an employee | ``GET` `/schedule-assignments``; ``POST` `/schedule-assignments`` |
| FR-HRMS-08-03 | Maintain the work calendar | ``GET` `/calendar-entries``; ``POST` `/calendar-entries``; ``POST` `/calendar-entries/{id}/withdraw`` |
| FR-HRMS-08-04 | Record exceptions and show the resulting schedule | ``GET` `/schedule-exceptions``; ``PUT` `/schedule-exceptions``; ``GET` `/schedules``; ``GET` `/me/work-schedule`` |

## HRMS09 Staff attendance

Mom Sothireak · [attendance](features/attendance.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-09-01 | Check in and check out | ``GET` `/me/attendance/today``; ``POST` `/me/attendance/check-in``; ``POST` `/me/attendance/check-out`` |
| FR-HRMS-09-02 | Calculate work time | ``GET` `/me/attendance`` |
| FR-HRMS-09-03 | Show day status, late and missing records | ``GET` `/me/attendance`` |
| FR-HRMS-09-04 | Request a correction | ``GET` `/me/attendance/corrections``; ``POST` `/me/attendance/corrections``; ``POST` `/me/attendance/corrections/{id}/withdraw`` |
| FR-HRMS-09-05 | Decide or enter a correction | ``GET` `/attendance/{employeeId}/{date}``; ``GET` `/attendance-corrections``; ``GET` `/attendance-corrections/{id}``; ``POST` `/attendance-corrections/{id}/approve``; and 2 more |
| FR-HRMS-09-06 | View attendance within scope | ``GET` `/me/attendance``; ``GET` `/attendance``; ``GET` `/attendance/{employeeId}/{date}`` |

## HRMS10 Leave

Hong Thanbrathna · [leave](features/leave.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-10-01 | Set up leave types | ``GET` `/leave-types``; ``POST` `/leave-types``; ``PUT` `/leave-types/{id}``; ``POST` `/leave-types/{id}/deactivate`` |
| FR-HRMS-10-02 | Keep a balance ledger | ``GET` `/leave-balances``; ``GET` `/leave-ledger``; ``POST` `/leave-ledger/openings``; ``POST` `/leave-ledger/adjustments`` |
| FR-HRMS-10-03 | Submit a leave request | ``POST` `/me/leave-requests/preview``; ``POST` `/me/leave-requests`` |
| FR-HRMS-10-04 | Route the request to one eligible decision maker | ``GET` `/leave-requests``; ``GET` `/leave-requests/{id}`` |
| FR-HRMS-10-05 | Approve once, with debit and availability together | ``POST` `/leave-requests/{id}/approve`` |
| FR-HRMS-10-06 | Reject or withdraw a pending request | ``POST` `/me/leave-requests/{id}/withdraw``; ``POST` `/leave-requests/{id}/reject`` |
| FR-HRMS-10-07 | Cancel approved leave | ``POST` `/me/leave-requests/{id}/cancellation``; ``POST` `/leave-requests/{id}/cancel``; ``GET` `/leave-cancellations``; ``POST` `/leave-cancellations/{id}/accept``; and 1 more |
| FR-HRMS-10-08 | Show balances and leave history confidentially | ``GET` `/leave-balances``; ``GET` `/me/leave-balances``; ``GET` `/me/leave-ledger``; ``GET` `/me/leave-requests``; and 2 more |

## HRMS12 Employee self-service

Vy Seoul · [selfservice](features/selfservice.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-12-01 | Landing page and own profile | ``GET` `/me/attendance/today``; ``GET` `/me`` |
| FR-HRMS-12-02 | Own schedule and attendance | ``GET` `/me/work-schedule`` |
| FR-HRMS-12-03 | Own leave, requests and documents | ``GET` `/me/documents``; ``GET` `/me/documents/{id}/file``; ``GET` `/me/leave-balances``; ``GET` `/me/leave-requests``; and 1 more |
| FR-HRMS-12-04 | Stop self-service when employment is not active | Employment check in `security/`; all endpoints |

## HRMS13 Manager self-service

Vy Seoul · [selfservice](features/selfservice.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-13-01 | View current direct reports | ``GET` `/team`` |
| FR-HRMS-13-02 | One queue for pending decisions | ``GET` `/attendance-corrections``; ``GET` `/decisions`` |
| FR-HRMS-13-03 | Decide with limited context | Decision endpoints of leave and attendance |
| FR-HRMS-13-04 | Team attendance and leave summary | ``GET` `/team/summary`` |

## HRMS14 HR requests

Vy Seoul · [selfservice](features/selfservice.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-14-01 | Submit an HR service request | ``POST` `/me/hr-requests`` |
| FR-HRMS-14-02 | Review by an assigned HR officer | ``GET` `/hr-requests``; ``GET` `/hr-requests/{id}``; ``POST` `/hr-requests/{id}/take`` |
| FR-HRMS-14-03 | Complete or reject with an outcome | ``GET` `/me/hr-requests/{id}/file``; ``POST` `/hr-requests/{id}/complete``; ``POST` `/hr-requests/{id}/reject`` |
| FR-HRMS-14-04 | Follow or withdraw an own request | ``GET` `/me/hr-requests``; ``POST` `/me/hr-requests/{id}/withdraw`` |

## HRMS23 HR notifications

Vy Seoul · [notification](features/notification.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-23-01 | Create notices with minimal content | `NotificationSender`; no endpoint |
| FR-HRMS-23-02 | Read notices safely | ``GET` `/me/notifications``; ``GET` `/me/notifications/unread-count``; ``POST` `/me/notifications/{id}/read``; ``POST` `/me/notifications/read-all`` |
| FR-HRMS-23-03 | Show HR reminders | ``GET` `/reminders`` |

## HRMS24 Dashboard and reports

Long Mengchheang · [report](features/report.md)

| ID | Requirement | Where |
| --- | --- | --- |
| FR-HRMS-24-01 | Headcount report | ``GET` `/reports/headcount`` |
| FR-HRMS-24-02 | Attendance report | ``GET` `/reports/attendance`` |
| FR-HRMS-24-03 | Leave report | ``GET` `/reports/leave`` |
| FR-HRMS-24-04 | HR dashboard and attention list | ``GET` `/reports/dashboard``; ``GET` `/reports/attention`` |
| FR-HRMS-24-05 | Export reports under control | ``GET` `/reports/headcount/export``; ``GET` `/reports/attendance/export``; ``GET` `/reports/leave/export`` |

## Cross-cutting (XR)

Every owner. Shared parts: Hong Thanbrathna and Long Mengchheang · [security.md](security.md)

| ID | Requirement | Where |
| --- | --- | --- |
| XR-HRMS-01 | Authenticated access | ``POST` `/auth/login``; ``POST` `/auth/refresh``; ``POST` `/auth/logout``; ``GET` `/auth/me``; and 5 more |
| XR-HRMS-02 | Server-side role and record authorization | ``PUT` `/users/{id}/roles``; ``GET` `/roles`` |
| XR-HRMS-03 | Current eligibility and relationship at every protected action | `security/` and `DecisionRouter`; every module |
| XR-HRMS-04 | No decision or change on one's own record | `AccessScope.requireNotSelf`; every module |
| XR-HRMS-05 | Protected information classes | Response records per role; every module |
| XR-HRMS-06 | Input validation and safe errors | Validation and `GlobalExceptionHandler`; every module |
| XR-HRMS-07 | Audit of high-impact actions | ``GET` `/audit-events``; ``GET` `/audit-events/{id}`` |
| XR-HRMS-08 | Stable records, history and one-time effects | `version`, states and unique constraints; every module |
| XR-HRMS-09 | Configurable policy values | ``GET` `/settings``; ``PUT` `/settings/{key}`` |
| XR-HRMS-10 | Identity mapping, campus time and Unicode | ``GET` `/users``; ``GET` `/users/{id}``; ``PUT` `/users/{id}``; Account link, `Clock`, UTF-8 |

## Integration (IR)

Long Mengchheang · [integration](features/integration.md)

| ID | Requirement | Where |
| --- | --- | --- |
| IR-HRMS-01 | Common request and response behavior | All four service operations |
| IR-HRMS-02 | Authorize every service request first | All four service operations |
| IR-HRMS-03 | Stable snapshot paging | All four service operations |
| IR-HRMS-04 | Provide organizational units | ``GET` `/hrms/directory/units`` |
| IR-HRMS-05 | Provide the minimal employee directory | ``GET` `/hrms/directory/employees`` |
| IR-HRMS-06 | Provide employment status only | ``GET` `/hrms/employee-statuses`` |
| IR-HRMS-07 | One employee revision in both projections | ``GET` `/hrms/directory/employees``; ``GET` `/hrms/employee-statuses`` |
| IR-HRMS-08 | Provide approved availability windows | ``GET` `/hrms/availability`` |
| IR-HRMS-09 | Create and cancel windows only with the leave decision | Leave approval and cancellation |
| IR-HRMS-10 | Publish only complete, committed data and recover from an outage | Snapshot capture and recovery |
| IR-HRMS-11 | Configuration, access log and test controls | ``GET` `/integration/status``; ``GET` `/integration/access-log`` |

## Quality (NFR)

| ID | Target | Check |
| --- | --- | --- |
| NFR-01 | All acceptance criteria and contract tests pass | Full test run |
| NFR-02, 03 | 95% under 2 seconds; 10 sessions at once without mixed data | [testing.md](testing.md#6-quality-checks) |
| NFR-04 | Data and files survive a restart; a failed write leaves nothing | Restart after a full workflow |
| NFR-05 | HRMS works without AMS and LMS | Service API with a stopped database |
| NFR-06 | No open security blocker | Security review |
| NFR-07 | Keyboard, narrow screens, clear errors | Walkthrough per role |
| NFR-08 | Someone else can set up, seed, test and run HRMS from the documents | Clean setup |
| NFR-09 | Seed and exports are correct and safe | Compare export and screen |
| NFR-10 | Health check, clean logs, restore of data and files | Restore rehearsal |
| NFR-11 | No personal account or unknown binary is needed | Dependency list |
| NFR-12 | Khmer and Japanese text, time zones, translatable text | Data and text review |

## Extras (SRS v0.4)

These do not count towards the 82, and an extra never replaces a required one. Per [decision D27](decisions.md#decisions), **only 5 extras are kept** for this release: **Announcements**, **Leave calendar**, **Academic profiles**, **Overtime**, and **Lifecycle**. All other extras below (`Other reports`, `Recruitment`, `Performance`, `Training`, `Promotion`, `Benefit`, and `Payroll`) are **deferred / out of scope** for this release and kept here for traceability only.

### Academic profiles

Khemrak Pasey · [Specification](features/employee-academic.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| ACAD-01 | HR shall record lecturer rank, effective date and employment type. | `GET /employees/{id}/academic-profile`; `POST /employees/{id}/lecturer-ranks` |
| ACAD-02 | HR shall record degrees, institutions, fields and graduation years, and identify the highest qualification. | `GET /employees/{id}/academic-profile`; `POST /employees/{id}/degrees`; `PUT /employees/{id}/degrees/{degreeId}`; `DELETE /employees/{id}/degrees/{degreeId}` |
| ACAD-03 | HR shall record teachable subjects using internally maintained names or codes, without requiring AMS data. | `GET /employees/{id}/academic-profile`; `PUT /employees/{id}/subjects`; `GET /subjects`; `POST /subjects`; `PUT /subjects/{id}` |
| ACAD-04 | HR shall record certifications and their expiry dates, and filter lecturer qualifications by department. | `GET /employees/{id}/academic-profile`; `POST /employees/{id}/certifications`; `PUT /employees/{id}/certifications/{certificationId}`; `GET /employees/{id}/certifications/{certificationId}/file`; `DELETE /employees/{id}/certifications/{certificationId}`; `GET /lecturer-qualifications` |

### Overtime

Mom Sothireak · [Specification](features/attendance-overtime.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| ATT-06 | Employees shall request overtime with date, hours and reason; assigned managers shall approve or reject it. Only approved hours are eligible for payroll. | `POST /me/overtime-requests`; `POST /me/overtime-requests/{id}/cancel`; `GET /overtime-requests`; `POST /overtime-requests/{id}/approve`; `POST /overtime-requests/{id}/reject` |

### Announcements

Vy Seoul · [Specification](features/notification-announcements.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| NOT-04 | HR shall publish announcements to selected staff; the system shall provide training and performance review reminders and recruitment status updates to appropriate authorized users. | `GET /me/announcements`; `GET /announcements`; `POST /announcements`; `GET /announcements/{id}`; `PUT /announcements/{id}`; `POST /announcements/{id}/publish`; and more |

### Leave calendar and attachments

Hong Thanbrathna · [Specification](features/leave-calendar.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| LV-02 | Employees shall submit requests with leave type, dates, full/half-day selection, reason and optional supporting document. | `POST /me/leave-requests`; `GET /leave-requests/{id}/attachment` |
| LV-07 | Employees shall view balances and request history; managers and HR shall view a relevant department leave calendar. | `GET /leave-balances`; `GET /me/leave-balances`; `GET /me/leave-requests`; `GET /me/leave-requests/{id}`; `GET /leave-requests`; `GET /leave-calendar` |

### Other reports

Long Mengchheang · [Specification](features/report-extras.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| REP-02 | Authorized users shall filter attendance, overtime and leave summaries by employee, department and date period. | `GET /reports/attendance`; `GET /reports/overtime`; `GET /reports/leave` |
| REP-03 | Authorized payroll users shall view monthly gross pay, deductions and net pay totals grouped by currency and payment status. | `GET /reports/payroll-totals` |
| REP-05 | Authorized HR shall view hires, departures, turnover (departures divided by average headcount for the selected period), recruitment stages, training completion, benefits enrollment and performance summaries, with a zero-denominator result marked unavailable. | `GET /reports/turnover`; `GET /reports/recruitment`; `GET /reports/training`; `GET /reports/benefits`; `GET /reports/performance`; `GET /reports/dashboard` |

### Recruitment

Mom Sothireak · [Specification](features/recruitment.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| REC-01 | HR shall create and manage job openings with title, department, description and status. | `GET /job-openings`; `POST /job-openings`; `GET /job-openings/{id}`; `PUT /job-openings/{id}` |
| REC-02 | HR shall record applicants with contact details, application date and CV attachment. | `GET /applicants`; `POST /applicants`; `GET /applicants/{id}`; `PUT /applicants/{id}`; `GET /applicants/{id}/files/{fileId}` |
| REC-03 | HR shall move applicants through applied, shortlisted, interview, offer, hired or rejected stages and retain stage history. | `GET /applicants/{id}`; `POST /applicants/{id}/stage` |
| REC-04 | HR shall schedule interviews and record authorized interview notes and outcomes. | `POST /applicants/{id}/interviews`; `GET /interviews`; `PUT /interviews/{id}`; `POST /interviews/{id}/result`; `POST /interviews/{id}/cancel` |
| REC-05 | HR shall convert a hired applicant into an employee once, avoiding duplicate records and initiating onboarding. | `POST /applicants/{id}/hire` |
| REC-06 | HR shall publish and close job vacancies on a public careers page; applicants shall submit contact details, a CV and supporting documents through a validated form. Public users shall not access other applicants or HR records. | `GET /public/jobs`; `GET /public/jobs/{slug}`; `POST /public/jobs/{slug}/applications`; `POST /job-openings/{id}/publish`; `POST /job-openings/{id}/close` |
| REC-07 | The system shall apply request rate limits and file validation to public applications; HR shall receive and review submissions in the applicant queue. | `POST /public/jobs/{slug}/applications`; `GET /applicants` |

### Lifecycle

Mom Sothireak · [Specification](features/lifecycle.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| LIFE-01 | HR shall configure checklist templates for new hires and departing staff. | `GET /checklist-templates`; `POST /checklist-templates`; `GET /checklist-templates/{id}`; `PUT /checklist-templates/{id}` |
| LIFE-02 | The system shall create a checklist for an employee when onboarding or offboarding starts and allow task assignment and due dates. | `POST /checklists`; `POST /checklists/{id}/tasks`; `PUT /checklist-tasks/{id}`; `POST /departures`. Also started by hiring |
| LIFE-03 | Assigned users shall mark checklist items complete and HR shall view progress and outstanding items. | `GET /checklists`; `GET /checklists/{id}`; `POST /checklist-tasks/{id}/complete`; `POST /checklist-tasks/{id}/reopen`; `GET /me/checklist-tasks` |
| LIFE-04 | HR shall record departure date and reason, complete or explicitly waive outstanding tasks, and deactivate access on the recorded departure date while preserving history. | `POST /checklist-tasks/{id}/waive`; `GET /departures`; `POST /departures`; `PUT /departures/{id}`; `POST /departures/{id}/cancel` |
| LIFE-05 | HR shall record document verification and orientation tasks, equipment issued and returned, resignation or termination details, and exit clearance status. | `POST /checklist-tasks/{id}/complete`; `GET /departures/{id}`; `POST /departures/{id}/clear`; `GET /equipment`; `POST /equipment`; `POST /equipment/{id}/return` |

### Performance

Mom Sothireak · [Specification](features/performance.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| PERF-01 | HR shall create evaluation cycles with dates, participating staff and predefined review criteria. | `GET /review-cycles`; `POST /review-cycles`; `GET /review-cycles/{id}`; `PUT /review-cycles/{id}`; `POST /review-cycles/{id}/participants`; `POST /review-cycles/{id}/open`; and more |
| PERF-02 | HR or the assigned manager shall define employee KPIs or weighted criteria; weights must total 100 percent when weighted scoring is used. | `PUT /reviews/{id}/criteria` |
| PERF-03 | Employees shall submit self-evaluations and managers shall submit scores and comments within the assigned cycle. | `PUT /reviews/{id}/manager-evaluation`; `PUT /me/reviews/{id}/self-evaluation` |
| PERF-04 | The system shall calculate the weighted score where enabled and allow authorized HR or managers to finalize a review; employees may view finalized results. | `POST /reviews/{id}/finalize`; `GET /me/reviews`; `GET /me/reviews/{id}` |
| PERF-05 | The system shall retain past finalized evaluations and restrict their visibility to the employee and authorized reviewers or HR. | `GET /reviews`; `GET /reviews/{id}` |
| PERF-06 | HR and assigned supervisors shall record improvement plans with objectives, due dates, progress and completion status; access shall follow review permissions. | `GET /improvement-plans`; `POST /improvement-plans`; `GET /improvement-plans/{id}`; `PUT /improvement-plans/{id}`; `POST /improvement-plans/{id}/close`; `GET /me/improvement-plans` |

### Training

Mom Sothireak · [Specification](features/training.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| TRN-01 | HR shall create training programs with dates, description, capacity and status. | `GET /training-programs`; `POST /training-programs`; `GET /training-programs/{id}`; `PUT /training-programs/{id}`; `POST /training-programs/{id}/status` |
| TRN-02 | Employees shall apply for available training; HR shall approve or reject applications and record participation. | `GET /training-programs`; `POST /training-programs/{id}/applications`; `POST /training-programs/{id}/participants`; `POST /training-participations/{id}/approve`; `POST /training-participations/{id}/reject`; `POST /me/training/{participationId}/withdraw` |
| TRN-03 | HR shall record attendance, completion and certificates; employees shall view their own training history. | `POST /training-participations/{id}/result`; `PUT /training-participations/{id}/certificate`; `GET /training-participations/{id}/certificate`; `GET /me/training` |
| TRN-04 | HR shall filter training participation and completed programs, and assign professional development activities. | `GET /training-participations`; `GET /development-activities`; `POST /development-activities`; `PUT /development-activities/{id}`; `GET /me/development-activities` |

### Promotion

Khemrak Pasey · [Specification](features/promotion.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| PROM-01 | HR or an assigned manager shall submit a promotion or transfer request with proposed department, position, effective date and reason. | `POST /promotion-requests`; `GET /promotion-requests/{id}` |
| PROM-02 | Authorized HR shall approve or reject requests with a recorded decision; self-approval is forbidden. | `POST /promotion-requests/{id}/approve`; `POST /promotion-requests/{id}/reject`; `POST /promotion-requests/{id}/cancel` |
| PROM-03 | HR shall apply approved changes on the effective date exactly once, retaining prior assignments and promotion/transfer history. | `GET /promotion-requests`; `POST /promotion-requests/{id}/apply` |
| PROM-04 | Authorized payroll staff shall separately approve and record any associated salary adjustment with effective date; historical finalized pay shall not change. | `POST /compensations` (payroll); `GET /promotion-requests/salary-reviews`; `POST /promotion-requests/{id}/salary-review/no-change` |

### Benefit

Long Mengchheang · [Specification](features/benefit.md)

| ID | Requirement | Endpoints and notes |
| --- | --- | --- |
| BEN-01 | HR shall configure benefit types such as insurance, allowances and other employee benefits, with eligibility criteria. | `GET /benefit-types`; `POST /benefit-types`; `PUT /benefit-types/{id}` |
| BEN-02 | Authorized HR shall assign, update or end benefit enrollment with effective dates and preserve benefit history. | `GET /benefit-enrollments`; `POST /benefit-enrollments`; `GET /benefit-enrollments/{id}`; `POST /benefit-enrollments/{id}/revise`; `POST /benefit-enrollments/{id}/end`; `POST /benefit-enrollments/{id}/cancel` |
| BEN-03 | HR shall record insurance provider and reference details without external insurance integration; employees shall view their own permitted benefit records. | `POST /benefit-enrollments`; `GET /me/benefits` |
| BEN-04 | Authorized users shall report benefit enrollment and eligibility; payroll officers shall link applicable allowance amounts to the existing pay configuration without duplicate earnings. | `POST /compensations/{id}/items` (payroll); `GET /benefit-types/{id}/eligible-employees`; `GET /benefit-enrollments`; `GET /reports/benefits` (report) |

### Payroll (on hold)

Long Mengchheang · [Specification](features/payroll.md)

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

The other SRS v0.4 requirements (accounts, employee records, organization, contracts, attendance, leave, self-service, notifications, reports, settings and audit) are covered by the stricter required ones above.

## Renamed, replaced and on hold

Nothing of the first scope is dropped without a line here.

| First scope | Now |
| --- | --- |
| `/employee-assignments`, `/employees/{id}/status-history` | `/appointments`, `/employees/{id}/history` |
| `/work-schedules`, `/holidays` | `/work-patterns` with `/schedule-assignments`, `/calendar-entries` |
| `/attendance/corrections`, `/attendance/{id}` | `/attendance/direct-corrections`, `/attendance/{employeeId}/{date}` |
| Archive and restore of units and positions | Deactivate and activate |
| Contract renew and replace | A successor contract with `previousContractId` |
| `/leave-balances/{id}/adjust` and `/entries` | `/leave-ledger/adjustments`, `/leave-ledger` |
| `/me/document-requests`, `/document-requests` | `/me/hr-requests`, `/hr-requests` |
| `PUT /me/contact` | **Changed by the specification:** the employee asks for a profile correction and HR changes it |
| `GET /me/contract` | **On hold:** the specification does not show contract data to employees |
| Address, birth date, gender, emergency contacts | **On hold:** forbidden fields in the required version |
| Leave attachments | **On hold:** may hold health data |
| Payroll, compensation, payslips and the payroll report | **On hold:** no salary data in the required version |
| `/settings/organization` | **On hold** with payslips, which used it |
