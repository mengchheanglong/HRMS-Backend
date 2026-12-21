# Module ownership

This document lets five people work at the same time without editing the same files. Allocation follows SRS section 6.1 and can be rebalanced at checkpoints.

## 1. Owners

Each owner delivers the feature end to end: tables, API, screens and tests, in both repositories.

| Owner | Backend modules and frontend features | Shared responsibility |
| --- | --- | --- |
| Long Mengchheang | `payroll`, `benefit` | Backend architecture, `common/`, `config/`, cross-module review |
| Vy Seoul | `selfservice`, `notification` | Frontend architecture, `core/`, `shared/`, `layouts/`, UI consistency |
| Khemrak Pasey | `employee`, `organization`, `contract`, `promotion` | Core people data that other modules depend on |
| Hong Thanbrathna | `auth`, `attendance`, `leave`, `administration` | `security/`, permission matrix, audit |
| Mom Sothireak | `recruitment`, `lifecycle`, `performance`, `training`, `report` | Report views |

Overtime belongs to `attendance`. Academic profiles belong to `employee`. Settings and audit logs belong to `administration`.

## 2. What each module owns

Only the owning module may write to a table or change an endpoint. Paths are relative to `/api/v1`.

| Module | Endpoints start with | Tables |
| --- | --- | --- |
| `auth` | `/auth`, `/users`, `/roles` | `users`, `roles`, `permissions`, `role_permissions`, `user_roles`, `auth_sessions` |
| `employee` | `/employees`, `/subjects`, `/lecturer-qualifications` | `employees`, `emergency_contacts`, `employee_status_history`, `employee_documents`, `academic_profiles`, `academic_degrees`, `subjects`, `employee_subjects`, `certifications` |
| `organization` | `/departments`, `/positions`, `/employee-assignments`, `/organization-tree` | `departments`, `positions`, `employee_assignments` |
| `contract` | `/contracts` | `contracts` |
| `attendance` | `/work-schedules`, `/holidays`, `/attendance`, `/overtime-requests`, `/me/attendance`, `/me/overtime-requests` | `work_schedules`, `work_schedule_days`, `holidays`, `attendance_records`, `attendance_corrections`, `overtime_requests` |
| `leave` | `/leave-types`, `/leave-balances`, `/leave-requests`, `/leave-calendar`, `/me/leave-balances`, `/me/leave-requests` | `leave_types`, `leave_balances`, `leave_balance_entries`, `leave_requests`, `leave_request_days` |
| `payroll` | `/compensations`, `/payroll-runs`, `/payroll-entries`, `/me/payslips` | `compensations`, `compensation_items`, `payroll_runs`, `payroll_entries`, `payroll_lines`, `payroll_source_links` |
| `recruitment` | `/job-openings`, `/applicants`, `/interviews`, `/public/jobs` | `job_openings`, `applicants`, `applicant_files`, `applicant_stage_history`, `interviews` |
| `lifecycle` | `/checklist-templates`, `/checklists`, `/checklist-tasks`, `/departures`, `/equipment`, `/me/checklists`, `/me/checklist-tasks` | `checklist_templates`, `checklist_template_items`, `checklists`, `checklist_tasks`, `departures`, `equipment_issues` |
| `performance` | `/review-cycles`, `/reviews`, `/improvement-plans`, `/me/reviews`, `/me/improvement-plans` | `review_cycles`, `review_cycle_criteria`, `reviews`, `review_criteria`, `review_scores`, `improvement_plans`, `improvement_objectives` |
| `training` | `/training-programs`, `/training-participations`, `/development-activities`, `/me/training`, `/me/development-activities` | `training_programs`, `training_participations`, `development_activities` |
| `promotion` | `/promotion-requests` | `promotion_requests` |
| `benefit` | `/benefit-types`, `/benefit-enrollments`, `/me/benefits` | `benefit_types`, `benefit_enrollments` |
| `selfservice` | `/me` (exact), `/me/contact`, `/me/contract`, `/me/work-schedule`, `/me/document-requests`, `/document-requests` | `document_requests` |
| `notification` | `/me/notifications`, `/me/announcements`, `/announcements` | `notifications`, `announcements` |
| `report` | `/reports` | Views only: `rpt_*` |
| `administration` | `/settings`, `/audit-events` | `app_settings`, `audit_events` |

Rule for `/me`: the module that owns the data owns its `/me/...` endpoint. `selfservice` does not wrap other modules.

## 3. Foundation step

Parallel work starts after two small foundation pull requests are merged, one in each repository. Target: the first days of week 1. Feature work should not start before this, because these are the files everyone would otherwise create at the same time.

**Backend foundation: Long Mengchheang, with `security/` by Hong Thanbrathna**

- [x] `pom.xml` with every agreed dependency, Maven wrapper, `HrmsApplication`, `application.yml`
- [x] `common/`, `config/` and `security/` as listed in [architecture.md](architecture.md#7-shared-components)
- [x] `Permissions.java` with every code in [security.md](security.md#4-permission-matrix), so nobody adds constants later
- [x] Every interface, ref and event type in [module-interfaces.md](module-interfaces.md), each in its module's `api` package
- [x] First migration: extensions, `users`, `roles`, `permissions`, `role_permissions`, `user_roles`, `auth_sessions`, `departments`, `positions`, `employees`, `employee_assignments`, `app_settings`, `audit_events`, and the role and permission seed
- [x] Demo seed for `dev`: fictional departments, 10 employees and one account per role
- [x] `docker-compose.yml`, `Dockerfile`, `.env.example`, CI workflow
- [x] `support/` test fixtures: PostgreSQL container, `asRole(...)`, fixed clock

**Frontend foundation: Vy Seoul.** See [the frontend checklist](https://github.com/mengchheanglong/HRMS-Frontend/blob/main/docs/feature-ownership.md#2-foundation-step).

After foundation, the tables in the first migration belong to the modules in section 2.

## 4. Build order

| Order | Work | Can start when |
| --- | --- | --- |
| 1 | `auth`, `employee`, `organization`, `notification`, `administration`, `attendance` schedules and holidays, `recruitment` openings, `training` | Foundation is merged |
| 2 | `contract`, `attendance`, `leave`, `benefit`, `lifecycle`, `performance`, `selfservice` | Foundation is merged; mock the order 1 interfaces |
| 3 | `payroll`, `promotion`, applicant hire | Interfaces are fixed; integration needs order 2 data |
| 4 | `report`, dashboards, end-to-end tests | Source tables are on `main` |

Nobody has to wait for an implementation. Code against the interface, mock it with Mockito in unit tests, and insert rows with fixtures in integration tests.

### Milestones

| Weeks | Outcome |
| --- | --- |
| 1-2 | Foundation, permission matrix, module tables, login and app shell |
| 3-5 | Employee, organization, contract, academic, attendance and leave baseline; public recruitment and training started |
| 6-9 | Payroll, benefits, recruitment, lifecycle, performance, training, promotion, self-service |
| 10-11 | Reports, notifications, settings, audit, end-to-end tests, access review |
| 12 | Deployment, documentation, representative data, demonstration |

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
| The owner is unavailable | Long Mengchheang decides for the backend, Vy Seoul for the frontend |

## 6. Shared files

| Path | Reviewer |
| --- | --- |
| `common/`, `config/`, `pom.xml`, `application.yml`, Docker files, workflows | Long Mengchheang |
| `security/`, `docs/security.md`, permission seed | Hong Thanbrathna |
| `modules/<module>/api/` | The module owner and every module that uses it |
| `docs/features/<module>.md` | The module owner |
| `docs/api-conventions.md`, `docs/api-index.md`, `docs/module-interfaces.md`, `docs/architecture.md` | Long Mengchheang and Vy Seoul |
