# HRMS documentation

This folder is the source of truth for the system design and the API contract. HRMS-Frontend links here and does not copy it.

## Core documents

| Document | Contents |
| --- | --- |
| [architecture.md](architecture.md) | System view, layers, shared components, runtime behaviour |
| [module-ownership.md](module-ownership.md) | Who owns what, foundation update, build order, conflict rules |
| [module-interfaces.md](module-interfaces.md) | Java interfaces and events between modules |
| [api-conventions.md](api-conventions.md) | URLs, envelopes, errors, paging, files, versioning |
| [api-index.md](api-index.md) | Every endpoint on one page |
| [database.md](database.md) | Conventions, table ownership, relationships, migrations |
| [security.md](security.md) | Authentication, permission matrix, resource-level access |
| [development-workflow.md](development-workflow.md) | Branches, pull requests, contract changes, definition of done |
| [testing.md](testing.md) | Test levels, required cases, acceptance flows |
| [deployment.md](deployment.md) | Environments, variables, Docker, CI/CD, backup and restore |
| [requirements.md](requirements.md) | The 82 required requirements, and those of the extras, traced to modules |
| [decisions.md](decisions.md) | Decisions made, assumptions and open questions |

## Feature specifications

Each file is edited by its owner only, so parallel work does not collide.

### Required

| Module | Owner | Covers |
| --- | --- | --- |
| [auth](features/auth.md) | Hong Thanbrathna | Access (XR) |
| [administration](features/administration.md) | Hong Thanbrathna | Policy values and audit (XR) |
| [employee](features/employee.md) | Khemrak Pasey | HRMS01 |
| [organization](features/organization.md) | Khemrak Pasey | HRMS02 |
| [employment](features/employment.md) | Khemrak Pasey | HRMS03 |
| [contract](features/contract.md) | Khemrak Pasey | HRMS04 |
| [document](features/document.md) | Mom Sothireak | HRMS05 |
| [attendance](features/attendance.md) | Hong Thanbrathna | HRMS08, HRMS09 |
| [leave](features/leave.md) | Hong Thanbrathna | HRMS10 |
| [selfservice](features/selfservice.md) | Vy Seoul | HRMS12, 13, 14 |
| [notification](features/notification.md) | Vy Seoul | HRMS23 |
| [report](features/report.md) | Mom Sothireak | HRMS24 |
| [integration](features/integration.md) | Long Mengchheang | Service API (IR) |

### Extras

Kept from the first scope. They start after the required part is finished; what already exists stays.

| Feature | Owner |
| --- | --- |
| [employee-academic](features/employee-academic.md) | Khemrak Pasey |
| [attendance-overtime](features/attendance-overtime.md) | Hong Thanbrathna |
| [leave-calendar](features/leave-calendar.md) | Hong Thanbrathna |
| [notification-announcements](features/notification-announcements.md) | Vy Seoul |
| [report-extras](features/report-extras.md) | Mom Sothireak |
| [recruitment](features/recruitment.md) | Mom Sothireak |
| [lifecycle](features/lifecycle.md) | Mom Sothireak |
| [performance](features/performance.md) | Mom Sothireak |
| [training](features/training.md) | Mom Sothireak |
| [promotion](features/promotion.md) | Khemrak Pasey |
| [benefit](features/benefit.md) | Long Mengchheang |
| [payroll](features/payroll.md) (on hold) | Long Mengchheang |

## How to read a feature specification

Every file has the same sections: scope, data, API, request and response fields, business rules, error codes, integration and acceptance tests. In field tables, `*` marks a required field. Every endpoint path is relative to `/api/v1`.

In the access column, `:team`, `:department` or `:all` after another code is short for the same permission with that ending. "Decision maker" is defined in [security.md](security.md#6-who-decides). "Req" holds requirement IDs; [requirements.md](requirements.md) explains the short form.

The required modules follow the detailed HRMS specification (PUB05, review draft of 24 December 2026). Where it and SRS v0.4 differ, the newer specification wins. The draft can still change, so check the [open questions](decisions.md#open-questions).
