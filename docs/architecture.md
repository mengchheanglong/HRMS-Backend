# Architecture

## 1. Overview

HRMS is a modular monolith: one Spring Boot application, one PostgreSQL database and one deployment, divided into modules with enforced boundaries: 13 required ones and 7 extras. It has its own login, permissions and database. It publishes four read-only lists to AMS and LMS, and needs neither of them to work.

```mermaid
flowchart LR
  U[Browser] -->|HTTPS| N[Nginx<br/>HRMS-Frontend container]
  N -->|static files| SPA[Angular app]
  N -->|/api/*| API[Spring Boot API<br/>HRMS-Backend container]
  X[AMS and LMS] -->|HTTPS, service credential<br/>/api/v1/hrms/*| N
  API --> DB[(PostgreSQL)]
  API --> S3[(MinIO<br/>private files)]
```

The browser sees one origin. Nginx serves the Angular build and proxies `/api` to the backend. PostgreSQL, MinIO and the API port are never exposed to the internet.

| Decision | Choice |
| --- | --- |
| System | Modular monolith |
| Backend | Feature-based layered architecture |
| Frontend | Angular standalone components, feature folders |
| API | REST, JSON, `/api/v1` |
| Authentication | JWT access token and rotating refresh token |
| Authorization | Fixed roles, plus record-level checks on every request |
| Integration | Four `GET` operations for AMS and LMS, contract version 1.0.0. No queue, event or outbound call |
| Repositories | HRMS-Frontend and HRMS-Backend, independent CI/CD |
| Database | One PostgreSQL database |

The reasons are in [decisions.md](decisions.md).

## 2. Version baseline

Latest stable releases checked on 21 December 2026. They are pinned in `pom.xml`; upgrades are separate pull requests.

| Component | Baseline | Note |
| --- | --- | --- |
| Java | 21 LTS | Required by the agreed stack |
| Spring Boot | 4.2.x | Manages Spring, Hibernate, Flyway, JUnit, Mockito and Testcontainers versions |
| springdoc-openapi | 3.3.x | Confirm it works with the pinned Spring Boot during foundation |
| MapStruct | 1.6.3 | |
| MinIO Java client | 9.0.x | Used only inside `common/storage` |
| PostgreSQL | 17 | |
| Object storage server | Decision needed | The official image is no longer available. See [decision Q1](decisions.md#open-questions) |

## 3. Repository structure

```
HRMS-Backend/
├── src/
│   ├── main/
│   │   ├── java/com/kit/hrms/
│   │   │   ├── config/            Spring, OpenAPI, clock, scheduler, storage settings
│   │   │   ├── common/
│   │   │   │   ├── exception/     AppException, ErrorCode, GlobalExceptionHandler
│   │   │   │   ├── response/      ApiResponse, PageMeta, ErrorResponse
│   │   │   │   ├── utils/         DateRanges, CsvWriter
│   │   │   │   ├── audit/         AuditRecorder (interface), AuditEntry
│   │   │   │   ├── persistence/   BaseEntity
│   │   │   │   ├── storage/       FileStorage, FileValidator, StoredFile
│   │   │   │   └── workflow/      DecisionSource, AttentionSource, ExternalIds
│   │   │   ├── security/          Filter chain, JWT, CurrentUser, AccessScope, Permissions
│   │   │   ├── modules/           20 modules, see module-ownership.md
│   │   │   └── HrmsApplication.java
│   │   └── resources/
│   │       ├── db/migration/
│   │       └── application.yml
│   └── test/java/com/kit/hrms/    Mirrors main; shared fixtures in support/
├── docs/
├── .github/workflows/
├── pom.xml
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── AGENTS.md
└── README.md
```

A module starts with its `api` package only. Add the other folders when you need them.

### Module layout

```
modules/leave/
├── api/          What other modules may use
├── controller/
├── service/
├── repository/
├── entity/
├── dto/
└── mapper/
```

`api/` and `mapper/` extend the agreed five folders. `api/` makes module boundaries visible, and `mapper/` holds the MapStruct interfaces.

## 4. Layers

| Layer | Does | Must not |
| --- | --- | --- |
| Controller | Routing, bean validation, `@PreAuthorize`, HTTP status | Hold rules, use repositories, return entities |
| Service | Rules, scope checks, transactions, audit, events | Know about HTTP |
| Repository | Queries and projections | Hold rules |
| Entity | State and mapping | Leave the module |
| `api` | Interfaces, immutable refs, events | Expose entities or DTOs |

```mermaid
flowchart TD
  C[controller] --> S[service]
  S --> R[repository]
  R --> E[entity]
  S --> A[other module's api]
  S --> K[common and security]
```

## 5. Module dependencies

Arrows point to the module whose `api` package is used. Every module may also use `common`, `security`, `notification.api`, `administration.api` (settings) and `auth.api` (to find notification recipients); most of those lines are left out.

```mermaid
flowchart LR
  auth --> employee
  employee --> employment
  employee --> organization
  employee --> leave
  organization --> employee
  organization --> employment
  employment --> employee
  employment --> organization
  contract --> employment
  contract --> document
  document --> employee
  attendance --> organization
  attendance --> leave
  leave --> attendance
  leave --> organization
  selfservice --> organization
  selfservice --> attendance
  selfservice --> leave
  selfservice --> document
  report --> attendance
  report --> leave
  integration --> employee
  integration --> organization
  integration --> leave
```

The diagram shows the required modules. Extras may use required modules, never the other way round, so an unfinished extra cannot break required work. Every module with employee data also uses `employee.api`. Some modules, such as `employee` and `employment` or `attendance` and `leave`, refer to each other. Each interface is therefore implemented by its own small bean that depends on repositories only, never on the module's main service. This prevents circular bean dependencies.

`report` uses its own views for the headcount and the module interfaces for attendance and leave, so each figure is calculated in one place.

## 6. Request lifecycle

1. Nginx forwards the request with a request ID.
2. `JwtAuthenticationFilter` verifies the signature and expiry, then loads the session, account, roles, employee link and employment status. This makes a separation or a role change effective at the next request (XR-HRMS-03).
3. `@PreAuthorize` checks the permission.
4. The controller validates the DTO.
5. The service checks record access with `AccessScope`, applies the rules and saves in one transaction. A decision also calls `DecisionRouter` inside that transaction.
6. The audit entry is written in the same transaction. If it fails, the change fails.
7. Notices run after commit, in their own transaction. If one fails, the change stays.
8. `GlobalExceptionHandler` turns exceptions into the standard error body.

Requests to `/api/v1/hrms/**` take another filter chain with service credentials, their own checks and `application/problem+json` errors. See [integration](features/integration.md).

## 7. Shared components

| Component | Purpose |
| --- | --- |
| `BaseEntity` | UUID id, `createdAt`, `createdBy`, `updatedAt`, `updatedBy`, `version` |
| `AuditRecorder` | `record(AuditEntry)`; implemented by `administration` |
| `FileStorage` | `store`, `open`, `delete`; the only code that knows about MinIO |
| `FileValidator` | Size, extension and real content type check |
| `CurrentUser` | `userId()`, `employeeId()`, `permissions()`, `isSelf(employeeId)` |
| `AccessScope` | `requireSelf`, `requireEmployee`, `requireNotSelf`, `visibleEmployeeIds`. Team scope follows the reporting line |
| `DecisionRouter` | Who decides a leave request, cancellation or correction right now |
| `DecisionSource`, `AttentionSource` | Let modules contribute to the queue, the reminders and the dashboard |
| `ExternalIds` | Random public IDs such as `emp_...` that encode nothing |
| `Clock` bean | Zone `Asia/Phnom_Penh`; tests replace it |

## 8. Cross-cutting behaviour

**Transactions and concurrency.** One-time effects (check-in, leave approval and cancellation, corrections, taking an HR request) lock the row, check the state, and are backed by a unique constraint. Leave locks the employee first and the balance second, always in that order. Ordinary edits use optimistic locking through `version`.

**Two counters.** `version` protects an edit and stays inside HRMS. `revision` is published, starts at 1, and rises only when a published field changes. An employee has one `revision` for both published lists.

**Published data.** Lists come from committed rows in one `REPEATABLE READ` snapshot. Planned appointments, future statuses, drafts and undecided leave never appear.

**Time.** Timestamps are stored in UTC. HR dates are calendar dates in `Asia/Phnom_Penh`. Check-in uses the server clock only.

**Files.** Files stream through the API after an access check. Presigned URLs are not used because a leaked link would bypass authorization. Object keys are random UUIDs. A failure of the file store does not stop the service API.

**No business jobs.** Day statuses, reminders and expiry are calculated when they are read, so nothing depends on a nightly run. The only required job removes expired sessions and snapshots. Extras may add their own reminder jobs; each must be safe to run twice.

**Logging.** One line per request with request ID, user ID, method, path, status and duration. Never log request bodies.

**Test controls.** Loading fixtures, moving the clock and forcing faults exist only in the `test` and `conformance` profiles and cannot be reached in others.

**Performance target.** 95% of ordinary requests, and of one page of a service list, finish within 2 seconds with 10 sessions at once and the benchmark seed: 30 employees, three months of attendance and a year of leave (NFR-02, NFR-03).
