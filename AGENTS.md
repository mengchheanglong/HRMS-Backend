# AGENTS.md: HRMS-Backend

Instructions for AI coding agents and the people directing them. The nearest `AGENTS.md` applies. A direct instruction from the user wins over this file.

## Project

Spring Boot modular monolith for the KIT HRMS. Java 21, Maven, PostgreSQL, Flyway, MinIO. The frontend is a **separate repository**, HRMS-Frontend. Never merge the two, create more repositories, or add frontend code here.

## Scope

- **Required:** the 13 modules and the service API of the detailed HRMS specification (PUB05). They come first. See `docs/requirements.md`.
- **Extras (5 kept per D27):** announcements, leave calendar, academic profiles, overtime, and `lifecycle`. Keep existing extras working. Do not start a new extra before the required part is finished, unless the user asks.
- **Deferred / On hold:** `benefit`, `report-extras`, `recruitment`, `training`, `promotion`, `performance`, and `payroll` (and everything that stores salary amounts). Do not build these unless the user explicitly re-approves them.
- Never remove or replace an existing feature because a document does not mention it. Ask first.

## Before you write code

1. Ask which module the user is working on if it is not clear. Do not guess.
2. Read `docs/features/<module>.md`. It defines the tables, endpoints, rules, errors and tests.
3. Read `docs/api-conventions.md` and the module's rows in `docs/security.md`.
4. If you need another module's data, read `docs/module-interfaces.md`.
5. Inspect the existing code. If the module already has an implementation, extend it. Do not rewrite or restructure without approval.

## Boundaries

- Edit only `modules/<module>/`, its tests, its migrations and its feature file.
- Never import another module's `entity`, `repository`, `service`, `mapper` or `dto` package. Use its `api` package only.
- Never write to another module's tables. Only `report` may read them, and only through its `rpt_*` views.
- Shared files (`config/`, `common/`, `security/`, `pom.xml`, `application.yml`, workflows, `docs/*.md`) need a separate small pull request reviewed by the backend architecture owner. Stop and tell the user when you need one.
- Do not add a dependency or a technology outside the agreed stack without approval.
- The service API in `integration` is a fixed contract with other products. Never change its paths, fields, codes or check order.
- Do not store national ID, birth date, home address, family, bank, health, religion, salary or biometric data.
- Do not add SSO, attendance devices, bank transfers, tax or NSSF automation, multi-company tenancy, overnight or rotating shifts, GPS or biometrics. Do not call AMS or LMS.

## Module layout

```
modules/<module>/
├── api/          Public interfaces, refs and events for other modules
├── controller/   HTTP only: validate, call service, return DTO
├── service/      Business rules and transactions
├── repository/   Spring Data JPA
├── entity/       JPA entities and enums
├── dto/          Request and response records
└── mapper/       MapStruct mappers
```

## Coding rules

- Controllers never return entities and never hold business rules.
- DTOs are Java `record`s: `CreateXRequest`, `UpdateXRequest`, `XResponse`, `XSummaryResponse`.
- Success uses `ApiResponse`; failure throws a typed `AppException` with a code from the feature file. Do not build error bodies by hand.
- Constructor injection only. No field injection.
- `@Transactional` belongs on service methods. Reads use `readOnly = true`.
- Leave quantities are `BigDecimal` with two places and a string in JSON. Attendance is whole minutes. Never `double` or `float`.
- Instants are `Instant` and `timestamptz`. HR dates are `LocalDate`. Never call `Instant.now()` or `LocalDate.now()` directly; inject `Clock` and use the `Asia/Phnom_Penh` zone.
- Enums are stored as text with a `CHECK` constraint. Never store ordinals.
- `version` protects an edit. `revision` is published and rises only through `EmployeePublication` or the unit and window services. Never mix them.
- Mutable aggregates carry `@Version`. State changes check the current status first.
- Every multi-step change runs in one transaction. Uniqueness is enforced by a database constraint as well as by the service.
- Fetch lists with projections or fetch joins. Do not cause N+1 queries.

## Security rules

- Every endpoint has `@PreAuthorize` with a code from `docs/security.md`, or is on the public list there.
- A permission alone is not enough. Team and own-record access must be checked with `AccessScope` in the service, also for counts, searches, files and exports.
- A supervisor's team is the current reporting line, never the department.
- Decisions on leave, cancellations and corrections go through `DecisionRouter`, inside the saving transaction.
- Nobody decides or changes their own record as supervisor or HR. No role or setting turns this off.
- Leave out a field that the caller may not see. Never say whether a restricted section holds anything.
- Never log or notify passwords, tokens, private contacts, leave types or reasons, or document contents.
- Audit entries for restricted and contract fields list the changed field names, never the values.
- Files are private. Check access before streaming, and never return a storage key or a public URL.
- Never commit secrets, `.env` files or real personal data.

## Migrations

- Name: `VyyyyMMddHHmmss__<module>_<change>.sql`, for example `V20270104093000__leave_create_requests.sql`.
- Never edit or delete a migration that is on `main`. Add a new one.
- Before merging, rebase. If yours is not the newest, give it a new timestamp.

## Tests required for a change

- Unit tests for each business rule.
- An integration test for each endpoint: success, `401`, `403`, wrong scope, validation failure and each conflict code.
- A concurrency test wherever the feature file says "exactly once".
- Put the requirement ID in the display name: `@DisplayName("FR-HRMS-10-05 approval debits the balance once")`.

Run `./mvnw verify` before you report that work is complete. If it was not run or it failed, say so.

## Git

- Branch from `main`: `feature/<module>-<short-name>`, `fix/...`, `docs/...`, `chore/...`.
- Conventional commits: `feat(leave): add approval endpoint`.
- One module per pull request. Never push to `main` directly or force-push a shared branch.
- Commit or push only when the user asks.

## When the documents and the request disagree

Do not choose silently. Name the conflict, propose a change to the feature file and wait. Any change to an endpoint, DTO, enum or error code also affects HRMS-Frontend; say so in the pull request.
