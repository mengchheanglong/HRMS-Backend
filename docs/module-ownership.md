# Module ownership

This document lets five people work at the same time without editing the same files.

> The detailed specification of 24 December 2026 makes 13 modules and a service API **required**. Everything the team already planned stays as an **extra** with the same owner. Required work comes first.

## 1. Owners

Each owner delivers the feature end to end: tables, API, screens and tests, in both repositories.

| Owner | Required | Items | Extras, after the required part | Shared responsibility |
| --- | --- | ---: | --- | --- |
| Long Mengchheang | `integration` (service API, new), `report` (HRMS24) | 16 | `benefit`, other reports, `payroll` (on hold) | Backend architecture, `common/`, `config/` |
| Vy Seoul | `selfservice` (HRMS12, 13, 14), `notification` (HRMS23) | 15 | Announcements | Frontend architecture, `core/`, `shared/`, `layouts/` |
| Khemrak Pasey | `employee` (HRMS01), `organization` (HRMS02), `employment` (HRMS03, new) | 15 | Academic profiles, `promotion` | Published employee and unit fields |
| Hong Thanbrathna | `auth`, `administration`, `security/`, `leave` (HRMS10) | 18 | Leave calendar | Permission matrix, audit |
| Mom Sothireak | `attendance` (HRMS08, 09), `contract` (HRMS04), `document` (HRMS05, new) | 18 | Overtime, `recruitment`, `lifecycle`, `performance`, `training` | File handling |

"Items" counts the 82 required requirements. The 10 cross-cutting ones count for Hong Thanbrathna, who builds the shared part in `auth`, `administration` and `security/`. Long Mengchheang and Vy Seoul have fewer items because they also lead the foundation update.

One module always has one owner, so two people never edit the same folder. An extra follows its module. If someone falls behind, move a whole module, not half of one.

The 10 cross-cutting requirements (XR) apply to every module. Each owner proves them in their own module.

**Second reviewer.** Code for authorization, files, the leave ledger and the published lists is always read by a second person, named in section 6.

## 2. What each module owns

Only the owning module may write to a table or change an endpoint. Paths are relative to `/api/v1`.

| Module | Endpoints start with | Tables |
| --- | --- | --- |
| `auth` | `/auth`, `/users`, `/roles` | `users`, `roles`, `permissions`, `role_permissions`, `user_roles`, `auth_sessions` |
| `administration` | `/settings`, `/audit-events` | `app_settings`, `audit_events` |
| `employee` | `/employees` | `employees`, `employee_private_profiles`, `employee_field_history` |
| `organization` | `/departments`, `/positions`, `/organization-tree`, `/reporting-lines` | `departments`, `positions`, `reporting_lines` |
| `employment` | `/appointments`, `/employees/{id}/status-changes`, `/employees/{id}/open-matters` | `appointments`, `employment_status_history` |
| `contract` | `/contracts` | `contracts` |
| `document` | `/documents`, `/employees/{id}/documents`, `/me/documents` | `documents`, `document_versions` |
| `attendance` | `/work-patterns`, `/schedule-assignments`, `/schedule-exceptions`, `/schedules`, `/calendar-entries`, `/attendance`, `/attendance-corrections`, `/me/attendance`, `/me/work-schedule` | `work_patterns`, `work_pattern_intervals`, `schedule_assignments`, `calendar_entries`, `schedule_exceptions`, `attendance_events`, `attendance_days`, `attendance_corrections` |
| `leave` | `/leave-types`, `/leave-balances`, `/leave-ledger`, `/leave-requests`, `/leave-cancellations`, `/me/leave-balances`, `/me/leave-ledger`, `/me/leave-requests` | `leave_types`, `leave_ledger_entries`, `leave_balance_locks`, `leave_requests`, `leave_request_halves`, `leave_cancellations`, `availability_windows` |
| `selfservice` | `/me` (exact), `/me/hr-requests`, `/hr-requests`, `/team`, `/decisions` | `hr_requests` |
| `notification` | `/me/notifications`, `/reminders` | `notifications` |
| `report` | `/reports` | Views only: `rpt_*` |
| `integration` | `/hrms`, `/integration` | `integration_snapshots`, `integration_cursors`, `integration_access_log` |

Rule for `/me`: the module that owns the data owns its `/me/...` endpoint. `selfservice` does not wrap other modules.

Extras keep their paths and tables as well:

| Extra | Endpoints start with | Tables |
| --- | --- | --- |
| Academic profiles (`employee`) | `/employees/{id}/academic-profile` and siblings, `/subjects`, `/lecturer-qualifications` | `academic_profiles`, `academic_degrees`, `subjects`, `employee_subjects`, `certifications` |
| Overtime (`attendance`) | `/overtime-requests`, `/me/overtime-requests`, `/schedule-assignments/bulk` | `overtime_requests` |
| Leave calendar (`leave`) | `/leave-calendar`, `/leave-ledger/openings/bulk` | None |
| Other reports (`report`) | `/reports/overtime`, `/reports/turnover` and others | Views only |
| Announcements (`notification`) | `/announcements`, `/me/announcements` | `announcements` |
| `recruitment` | `/job-openings`, `/applicants`, `/interviews`, `/public/jobs` | `job_openings`, `applicants`, `applicant_files`, `applicant_stage_history`, `interviews` |
| `lifecycle` | `/checklist-templates`, `/checklists`, `/checklist-tasks`, `/departures`, `/equipment`, `/me/checklists`, `/me/checklist-tasks` | `checklist_templates`, `checklist_template_items`, `checklists`, `checklist_tasks`, `departures`, `equipment_issues` |
| `performance` | `/review-cycles`, `/reviews`, `/improvement-plans`, `/me/reviews`, `/me/improvement-plans` | `review_cycles`, `review_cycle_criteria`, `reviews`, `review_criteria`, `review_scores`, `improvement_plans`, `improvement_objectives` |
| `training` | `/training-programs`, `/training-participations`, `/development-activities`, `/me/training`, `/me/development-activities` | `training_programs`, `training_participations`, `development_activities` |
| `promotion` | `/promotion-requests` | `promotion_requests` |
| `benefit` | `/benefit-types`, `/benefit-enrollments`, `/me/benefits` | `benefit_types`, `benefit_enrollments` |
| `payroll` (on hold) | `/compensations`, `/payroll-runs`, `/payroll-entries`, `/me/payslips` | `compensations`, `compensation_items`, `payroll_runs`, `payroll_entries`, `payroll_lines`, `payroll_source_links` |

## 3. Foundation update

The first foundation is on `main`, but it was built for the earlier scope. These small pull requests come first, because everyone depends on them. Do not edit the old migrations; add new ones.

**Backend: Long Mengchheang, with `security/` by Hong Thanbrathna**

- [x] Roles and permissions of [security.md](security.md#3-roles): new seed, `Permissions.java`, one demo account per role. Rename the old codes; keep the payroll roles
- [x] `AccessScope`: team scope by reporting line instead of managed departments; the employment check; `requireNotSelf` everywhere
- [x] `common`: `DecisionSource`, `AttentionSource`, external IDs, audit category, outcome and correlation ID
- [x] Migration: move `personal_email` and `phone` into the private contact; stop using `gender`, `date_of_birth` and `address`, which the specification forbids (the team decides when to drop the columns); keep `khmer_name` and `hire_date`; add external IDs, revisions and the published fields; positions no longer belong to a department; `appointments` and `reporting_lines` replace `employee_assignments`
- [x] New interfaces of [module-interfaces.md](module-interfaces.md), next to the packages of the extras, which stay. Implemented so far: `EmployeeLookup`, `OrganizationLookup`, `ReportingLines` and `UserAccounts`; the owners build the others
- [x] Setting defaults of [administration](features/administration.md#settings), notification types, files of 5 MB with TXT
- [x] The shared fixture BASE and the local fixtures LF-HRMS-01 to 03 as test data, with the fixture clock
- [ ] The rest of LF-HRMS-04 to 07: each module adds its records to `src/test/resources/fixtures/` with its first table

**Frontend: Vy Seoul.** See [the frontend checklist](https://github.com/mengchheanglong/HRMS-Frontend/blob/main/docs/feature-ownership.md#2-foundation-update).

## 4. Build order

| Order | Work | Can start when |
| --- | --- | --- |
| 1 | `auth`, `administration`, `organization`, `employee`, `employment`; the first service operation (statuses) | Foundation update is merged |
| 2 | `document`, `contract`, `attendance` schedules, `notification` | Same; mock the order 1 interfaces |
| 3 | `attendance`, `leave`, availability, the other service operations | Schedules and reporting lines are on `main` |
| 4 | `selfservice` portals and HR requests, `report`, end-to-end tests | Sources are on `main` |
| 5 | **Extras**, in any order: announcements, overtime, leave calendar, academic profiles, other reports, `recruitment`, `lifecycle`, `performance`, `training`, `promotion`, `benefit` | The required modules pass their tests (week 9) |
| Hold | `payroll`, and salary links in other modules | The rule against salary data is lifted |

Extras that already exist, such as the announcement screens, stay in the application and keep working. Fix them when they break; add to them in order 5.

Nobody has to wait for an implementation. Code against the interface, mock it with Mockito in unit tests, and insert rows with fixtures in integration tests.

### Milestones

| Week | Result to show |
| --- | --- |
| 1 | Scope, roles and permission matrix agreed; questions raised |
| 2 | Architecture and data model; seed; a test caller for the service API |
| 3 | Sign in by role; units, employee and status on real tables; first authorized status response |
| 4 | Appointments, reporting lines, contracts, protected files |
| 5 | Schedules, check-in and check-out, day status; directory and units responses |
| 6 | **Midpoint:** request leave, approve, one debit and one window, the AMS caller reads it |
| 7 | Corrections, cancellation with reversal, separation, items that move |
| 8 | HR requests, notices, three reports with CSV, reminders |
| 9 | **P1 checkpoint:** every requirement can be shown. No new extras before this |
| 10 | Security, snapshot, negative and concurrency tests |
| 11 | User acceptance, clean setup, backup and restore rehearsal |
| 12 | Freeze, evidence, demonstration, handover |

The plan assumes 15 hours per person per week. If time is short, combine screens and simplify layouts. Never drop an access rule, a history record, a one-time effect or a service operation. Leaving out a requirement needs a recorded decision.

## 5. Conflict rules

| Situation | Rule |
| --- | --- |
| I need data from another module | Use its `api` interface. If a method is missing, ask the owner to add it |
| I need a column in another module's table | Ask the owner. Do not add the migration yourself |
| I need a foreign key to a table that is not merged yet | Create the column now. Add the constraint in a later migration in your module |
| Two migrations clash | The later pull request rebases and takes a new timestamp |
| I need a change in `common/`, `security/`, `config/` or `pom.xml` | Open a separate small pull request, reviewed by the owner in section 6 |
| I need a new permission | Pull request to `security.md` and the seed, reviewed by Hong Thanbrathna |
| I need to change an endpoint or DTO | Update the feature file first. See [contract changes](development-workflow.md#4-changing-the-api-contract) |
| I want to change a service operation | Not possible. It is a contract with other products; raise it as an open question |
| I have time for an extra | When your required modules are finished, help the others first. New extras start after the week 9 checkpoint |
| The owner is unavailable | Long Mengchheang decides for the backend, Vy Seoul for the frontend |

## 6. Shared files

| Path | Reviewer |
| --- | --- |
| `common/`, `config/`, `pom.xml`, `application.yml`, Docker files, workflows | Long Mengchheang |
| `security/`, `docs/security.md`, permission seed | Hong Thanbrathna, and Long Mengchheang as second reviewer |
| `modules/document/`, `common/storage/` | Hong Thanbrathna as second reviewer |
| Ledger, approval and availability code in `modules/leave/` | Long Mengchheang as second reviewer |
| `modules/integration/` and every `*ProjectionSource` | Khemrak Pasey as second reviewer |
| `modules/<module>/api/` | The module owner and every module that uses it |
| `docs/features/<module>.md` | The module owner |
| `docs/api-conventions.md`, `docs/api-index.md`, `docs/module-interfaces.md`, `docs/architecture.md` | Long Mengchheang and Vy Seoul |
