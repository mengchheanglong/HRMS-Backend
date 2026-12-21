# Architecture

## 1. Overview

HRMS is a modular monolith: one Spring Boot application, one PostgreSQL database and one deployment, divided into 17 modules with enforced boundaries. It has its own login, permissions and database, and depends on no AMS, LMS, Finance or identity service.

```mermaid
flowchart LR
  U[Browser] -->|HTTPS| N[Nginx<br/>HRMS-Frontend container]
  N -->|static files| SPA[Angular app]
  N -->|/api/*| API[Spring Boot API<br/>HRMS-Backend container]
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
| Authorization | RBAC and resource-level access control |
| Repositories | HRMS-Frontend and HRMS-Backend, independent CI/CD |
| Database | One PostgreSQL database |

The reasons are in [decisions.md](decisions.md).

## 2. Version baseline

Latest stable releases checked on 21 December 2026. The foundation step pins them; upgrades are separate pull requests.

| Component | Baseline | Note |
| --- | --- | --- |
| Java | 21 LTS | Required by the agreed stack |
| Spring Boot | 4.2.x | Manages Spring, Hibernate, Flyway, JUnit, Mockito and Testcontainers versions |
| springdoc-openapi | 3.3.x | Confirm it works with the pinned Spring Boot during foundation |
| MapStruct | 1.6.3 | |
| Apache PDFBox | 3.0.x | Khmer text needs an embedded Khmer font and a shaping check. See [payroll](features/payroll.md) |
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
│   │   │   │   ├── utils/         MoneyRounding, DateRanges, CsvWriter
│   │   │   │   ├── audit/         AuditRecorder (interface), AuditEntry
│   │   │   │   ├── persistence/   BaseEntity
│   │   │   │   └── storage/       FileStorage, FileValidator, StoredFile
│   │   │   ├── security/          Filter chain, JWT, CurrentUser, AccessScope, Permissions
│   │   │   ├── modules/           17 modules, see below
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

`docs/`, `README.md`, `AGENTS.md`, `.gitignore` and `.gitattributes` exist now. The foundation step adds the rest.

### Module layout

```
modules/payroll/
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
  employee --> organization
  employee --> auth
  organization --> employee
  contract --> employee
  attendance --> employee
  attendance --> organization
  attendance --> leave
  leave --> attendance
  leave --> organization
  leave --> employee
  payroll --> employee
  payroll --> contract
  payroll --> organization
  payroll --> attendance
  payroll --> leave
  payroll --> benefit
  payroll --> promotion
  benefit --> employee
  benefit --> organization
  promotion --> employee
  promotion --> organization
  organization --> leave
  recruitment --> employee
  recruitment --> organization
  recruitment --> lifecycle
  lifecycle --> employee
  lifecycle --> auth
  lifecycle --> organization
  performance --> employee
  performance --> organization
  training --> employee
  training --> organization
  selfservice --> employee
  selfservice --> organization
  selfservice --> contract
  selfservice --> attendance
  notification --> employee
  notification --> organization
  administration --> employee
```

Some modules, such as `auth` and `employee` or `attendance` and `leave`, refer to each other at module level. Each interface is therefore implemented by its own small bean that depends on repositories only, never on the module's main service. This prevents circular bean dependencies.

`report` depends on no Java interface. It reads through its own database views. See [report](features/report.md).

## 6. Request lifecycle

1. Nginx forwards the request with a request ID.
2. `JwtAuthenticationFilter` verifies the signature and expiry, then checks that the session and the account are still active. This check is what makes deactivation immediate (AUTH-05).
3. `@PreAuthorize` checks the permission.
4. The controller validates the DTO.
5. The service checks resource access with `AccessScope`, applies the rules and saves in one transaction.
6. The audit entry is written in the same transaction, so a change and its audit record succeed or fail together.
7. Notifications run after commit, so a rolled-back change never notifies anyone.
8. `GlobalExceptionHandler` turns exceptions into the standard error body.

## 7. Shared components

| Component | Purpose |
| --- | --- |
| `BaseEntity` | UUID id, `createdAt`, `createdBy`, `updatedAt`, `updatedBy`, `version` |
| `AuditRecorder` | `record(AuditEntry)`; implemented by `administration` |
| `FileStorage` | `store`, `open`, `delete`; the only code that knows about MinIO |
| `FileValidator` | Size, extension and real content type check |
| `CurrentUser` | `userId()`, `employeeId()`, `permissions()`, `isSelf(employeeId)` |
| `AccessScope` | `requireSelf`, `requireDepartment`, `requireNotSelf`, `visibleDepartmentIds` |
| `MoneyRounding` | Rounds `HALF_UP` to the currency's minor units: USD 2, KHR 0 |
| `Clock` bean | Zone `Asia/Phnom_Penh`; tests replace it |

## 8. Cross-cutting behaviour

**Transactions and concurrency.** Exactly-once operations (leave approval, promotion apply, applicant hire, payroll finalization) lock the row with `SELECT ... FOR UPDATE`, check the status, and are backed by a unique constraint. Ordinary edits use optimistic locking through `version`.

**Time.** Timestamps are stored in UTC. HR dates are calendar dates in `Asia/Phnom_Penh`. Check-in uses the server clock only.

**Files.** Files stream through the API after an access check. Presigned URLs are not used because a leaked link would bypass authorization. Object keys are random UUIDs.

**Scheduled jobs.** One API instance runs in this release. Every job must be safe to run twice, using a unique key rather than relying on timing.

| Job | Module | Schedule (Phnom Penh) |
| --- | --- | --- |
| Close previous day: absences, missing checkouts | attendance | 00:30 daily |
| Deactivate access for departures | lifecycle | 23:55 daily |
| Contract expiry reminders | contract | 07:00 daily |
| Due transfer reminders | promotion | 07:10 daily |
| Checklist, training and review reminders | lifecycle, training, performance | 07:20 daily |
| Remove expired sessions | auth | 02:00 daily |

**Logging.** One line per request with request ID, user ID, method, path, status and duration. Never log request bodies.

**Performance target.** 95% of employee list and search requests finish within 2 seconds with 100 employees and five concurrent users (NFR-07).
