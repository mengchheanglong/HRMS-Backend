# HRMS documentation

This folder is the source of truth for the system design and the API contract. HRMS-Frontend links here and does not copy it.

## Core documents

| Document | Contents |
| --- | --- |
| [architecture.md](architecture.md) | System view, layers, shared components, runtime behaviour |
| [module-ownership.md](module-ownership.md) | Who owns what, foundation step, build order, conflict rules |
| [module-interfaces.md](module-interfaces.md) | Java interfaces and events between modules |
| [api-conventions.md](api-conventions.md) | URLs, envelopes, errors, paging, files, versioning |
| [api-index.md](api-index.md) | Every endpoint on one page |
| [database.md](database.md) | Conventions, table ownership, relationships, migrations |
| [security.md](security.md) | Authentication, permission matrix, resource-level access |
| [development-workflow.md](development-workflow.md) | Branches, pull requests, contract changes, definition of done |
| [testing.md](testing.md) | Test levels, required cases, acceptance flows |
| [deployment.md](deployment.md) | Environments, variables, Docker, CI/CD, backup and restore |
| [requirements.md](requirements.md) | All 94 functional and 10 non-functional requirements traced to modules |
| [decisions.md](decisions.md) | Decisions made, assumptions and open questions |

## Feature specifications

Each file is edited by its owner only, so parallel work does not collide.

| Module | Owner | SRS |
| --- | --- | --- |
| [auth](features/auth.md) | Hong Thanbrathna | 3.1 |
| [employee](features/employee.md) | Khemrak Pasey | 3.2 |
| [organization](features/organization.md) | Khemrak Pasey | 3.3 |
| [contract](features/contract.md) | Khemrak Pasey | 3.4 |
| [attendance](features/attendance.md) | Hong Thanbrathna | 3.5 |
| [leave](features/leave.md) | Hong Thanbrathna | 3.6 |
| [payroll](features/payroll.md) | Long Mengchheang | 3.7 |
| [recruitment](features/recruitment.md) | Mom Sothireak | 3.8 |
| [lifecycle](features/lifecycle.md) | Mom Sothireak | 3.9 |
| [performance](features/performance.md) | Mom Sothireak | 3.10 |
| [training](features/training.md) | Mom Sothireak | 3.11 |
| [promotion](features/promotion.md) | Khemrak Pasey | 3.12 |
| [benefit](features/benefit.md) | Long Mengchheang | 3.13 |
| [selfservice](features/selfservice.md) | Vy Seoul | 3.14 |
| [notification](features/notification.md) | Vy Seoul | 3.15 |
| [report](features/report.md) | Mom Sothireak | 3.16 |
| [administration](features/administration.md) | Hong Thanbrathna | 3.17 |

## How to read a feature specification

Every file has the same sections: scope, data, API, request and response fields, business rules, error codes, integration and acceptance tests. In field tables, `*` marks a required field. Every endpoint path is relative to `/api/v1`.

In the access column, `:department` or `:all` after another code is short for the same permission with that ending. For example, "`leave:read:all` or `:department`" means `leave:read:all` or `leave:read:department`. "Approver" means the person returned by `ApproverResolver`. Entries in the "Req" column are SRS requirement IDs.
