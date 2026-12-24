# HRMS-Backend

REST API for the KIT Human Resource Management System (HRMS): employee records, organization, appointments, contracts, documents, work schedules, attendance, leave, HR requests and reports. It also publishes four read-only lists for the AMS and LMS products. AI-Assisted Capstone, Team 7 (Batch 13).

The web client is in [HRMS-Frontend](https://github.com/mengchheanglong/HRMS-Frontend).

The 13 required modules follow the detailed HRMS specification of December 2026. Features from the first scope, such as announcements, overtime, recruitment and training, are kept as extras. See [requirements](docs/requirements.md).

> **Status: foundation.** Sign-in, permissions, the shared parts and the core tables work. Roles, permissions and tables follow the detailed specification. Every module has its `api` interfaces; the feature endpoints are still to be built by their owners.

## Stack

| Concern | Technology |
| --- | --- |
| Language and framework | Java 21 LTS, Spring Boot 4, Spring MVC, Maven |
| Security | Spring Security, JWT access tokens, rotating refresh tokens |
| Data | PostgreSQL 17, Spring Data JPA, Hibernate, Flyway |
| Validation and mapping | Jakarta Bean Validation, MapStruct |
| Files and PDF | MinIO through its S3-compatible API, Apache PDFBox |
| Jobs | Spring Scheduler |
| API docs | Springdoc OpenAPI (Swagger UI) |
| Tests | JUnit 5, Mockito, Spring Boot Test, Testcontainers |
| Delivery | Docker, Docker Compose, Nginx, GitHub Actions, Linux VPS |

Exact version baselines are in [architecture.md](docs/architecture.md#2-version-baseline).

## Start here

| You want to | Read |
| --- | --- |
| Know what you own | [Module ownership](docs/module-ownership.md) |
| Build your feature | Your file in [docs/features](docs/README.md#feature-specifications) |
| Call or design an endpoint | [API conventions](docs/api-conventions.md) |
| Use another module's data | [Module interfaces](docs/module-interfaces.md) |
| Add a table or migration | [Database](docs/database.md) |
| Check who may do what | [Security and permissions](docs/security.md) |
| Open a pull request | [Development workflow](docs/development-workflow.md) |
| Use an AI coding agent | [AGENTS.md](AGENTS.md) |

The full index is [docs/README.md](docs/README.md).

## Prerequisites

- JDK 21 (`java -version` must report 21)
- Docker Desktop or Docker Engine with Compose
- Git

Maven does not need to be installed; the repository contains the Maven wrapper.

## Local setup

```bash
git clone https://github.com/mengchheanglong/HRMS-Backend.git
cd HRMS-Backend
cp .env.example .env
docker compose up -d postgres minio
./mvnw spring-boot:run
```

On Windows PowerShell use `Copy-Item .env.example .env` and `.\mvnw.cmd spring-boot:run`.

Demo accounts exist only in the `dev` and `staging` profiles. Their password is `DEMO_PASSWORD` in `.env`.

| Account | Roles besides `EMPLOYEE` |
| --- | --- |
| `employee` | None; reports to `manager` |
| `manager` | `SUPERVISOR` |
| `hr` | `HR_OFFICER` with all three add-on roles |
| `officer` | `HR_OFFICER` without an add-on role |
| `management` | `LEADERSHIP_VIEWER` |
| `admin` | `TECH_OPERATOR` |
| `payroll`, `finance` | `PAYROLL_OFFICER`, `PAYROLL_REPORT_VIEWER` (extras, on hold) |

After an update, an old local database keeps its accounts and changes to the new roles by itself.

If port 5432 is already in use, set `DB_PORT` in `.env`.

| Service | Address |
| --- | --- |
| API | `http://localhost:8080/api/v1` |
| Swagger UI | `http://localhost:8080/swagger-ui.html` |
| Health | `http://localhost:8080/actuator/health` |
| PostgreSQL | `localhost:5432` |
| MinIO API and console | `localhost:9000` and `localhost:9001` |

Environment variables are listed in [deployment.md](docs/deployment.md#2-environment-variables).

## Common commands

| Command | Purpose |
| --- | --- |
| `./mvnw test` | Unit tests |
| `./mvnw verify` | Unit and integration tests (Docker must be running) |
| `./mvnw spring-boot:run` | Run the API |
| `docker compose --profile app up -d --build` | Run the API in Docker too |
| `docker compose down -v` | Reset local data. This deletes the local database and files |

## Rules that matter most

1. Work only inside your own module. See [Module ownership](docs/module-ownership.md).
2. The feature specification is the contract. Change it in a pull request before changing the code.
3. Never edit a migration that is already on `main`.
4. Required modules first. Keep existing extras working, and start new ones after the week 9 checkpoint.
5. Use fictional data only. Never commit real staff records or secrets; this repository is public.
6. Leave types and quantities are demonstration values, not a KIT policy or legal entitlement.
