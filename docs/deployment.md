# Deployment and operations

`deploy.yml` and the backup job do not exist yet. They are part of the hosting work.

## 1. Environments

| Profile | Purpose | Data |
| --- | --- | --- |
| `dev` | Local machine; PostgreSQL and MinIO in Docker | Fictional seed |
| `test` | CI and Testcontainers | Created by tests |
| `conformance` | Contract tests with the AMS and LMS test callers | Fixture BASE; clock and fault controls on. Never on a public server |
| `staging` | Shared demo on the VPS | Fictional seed |
| `prod` | Hosted release | No demo seed. Real data only after KIT approves it |

## 2. Environment variables

`.env.example` lists every variable with a safe placeholder. `.env` is never committed.

| Variable | Example | Purpose |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `dev` | Active profile |
| `SERVER_PORT` | `8080` | API port |
| `DB_PORT`, `STORAGE_PORT`, `STORAGE_CONSOLE_PORT` | `5432`, `9000`, `9001` | Local ports of the containers |
| `DB_URL` | `jdbc:postgresql://localhost:5432/hrms` | Database |
| `DB_USERNAME`, `DB_PASSWORD` | | Application user |
| `DB_MIGRATION_USERNAME`, `DB_MIGRATION_PASSWORD` | | Flyway owner user |
| `JWT_SECRET` | | At least 32 random bytes, Base64 |
| `JWT_ACCESS_TTL` | `PT15M` | Access token lifetime |
| `REFRESH_TTL` | `P7D` now, `PT30M` after the foundation update | Refresh token lifetime. Sessions end after 30 minutes without activity |
| `SERVICE_REGISTRY_FILE` | `/run/secrets/service-registry.json` | Hashed credentials of AMS and LMS. Added with `integration`; without it the service API answers 503 and the screens keep working |
| `APP_PUBLIC_ORIGIN` | `http://localhost:4200` | Allowed origin for cookie endpoints |
| `STORAGE_ENDPOINT` | `http://localhost:9000` | S3-compatible endpoint |
| `STORAGE_ACCESS_KEY`, `STORAGE_SECRET_KEY` | | Storage credentials |
| `STORAGE_BUCKET` | `hrms-private` | Private bucket |
| `DEMO_PASSWORD` | | Password of the demo accounts. Required in `staging`, unused in `prod` |
| `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` | | Creates the first administrator only when no user exists. The password must be changed at first login |

`./mvnw spring-boot:run` and Compose use the `dev` profile unless told otherwise. The packaged application has no default profile, so a server without configuration does not start with development secrets.

Business settings such as the contract reminder lead time are stored in the database. See [administration](features/administration.md).

## 3. Docker

- **Backend image:** multi-stage build, JDK 21 to build, JRE 21 to run, non-root user, health check on `/actuator/health`.
- **`docker-compose.yml`:** `postgres`, `minio` and `api`, with named volumes and health checks. Developers normally start only `postgres` and `minio`.
- **Network:** Compose creates a network named `hrms-net`. The frontend container joins it and reaches the API at `http://api:8080`.
- **Exposure:** on the VPS only ports 80 and 443 are open. Local ports bind to `127.0.0.1`.
- Pin image tags. Do not use `latest`.

## 4. CI/CD

Each repository has its own GitHub Actions workflows.

| Workflow | Trigger | Steps |
| --- | --- | --- |
| `ci.yml` | Pull request and push to `main` | JDK 21, `./mvnw verify`, build image |
| `deploy.yml` | Manual, or a version tag | Push image to the registry, connect to the VPS, `docker compose pull && up -d`, check health |

Deploy the backend before the frontend when both change. Secrets live in GitHub environment secrets.

**Rollback:** redeploy the previous image tag. Migrations only move forward, so each one must work with the previous application version. If it cannot, restore the backup taken before deployment.

## 5. Backup and restore (NFR-10)

Back up the database and the files together; one without the other is incomplete.

1. **Database:** nightly `pg_dump --format=custom`.
2. **Files:** nightly mirror of the bucket, after the database dump.
3. Encrypt backups, copy them off the server, and keep 7 daily and 4 weekly copies.
4. Take an extra backup before every production deployment.

To restore: start empty `postgres` and `minio` containers, run `pg_restore`, mirror the files back, start the API, sign in, then compare the record counts, one leave balance, one file checksum and one published list, and download a document. A restore from an older backup can lower published revisions: compare them with the access log before opening the service API again. Do this at least once with sample data before week 12 and record the result.

## 6. Release checklist

- [ ] CI passes on `main` in both repositories
- [ ] Backup completed
- [ ] `prod` profile active, Swagger and demo seed off
- [ ] HTTPS certificate valid and HTTP redirected
- [ ] Bootstrap administrator password changed
- [ ] Health check passes; a login and one file download work
