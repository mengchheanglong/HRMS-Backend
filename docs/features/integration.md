# integration: service API for AMS and LMS

**Owner:** Long Mengchheang · **Requirements:** IR-HRMS-01 to 11 · **Package:** `modules/integration` (new)

> This is a contract with other products. Paths, names, fields and codes are fixed and must not be "improved". The exact schema is DOC03 Appendix A (OpenAPI 3.1.0) and its fixtures are Appendix B. **We do not have these two files yet**; see [open question Q8](../decisions.md#open-questions). Until then, this page follows PUB05 and PUB07.

## Scope

Four read-only operations for other systems. HRMS offers no shared write operation and calls no other product. Human tokens are refused here, and service credentials are refused everywhere else.

## Data

| Table | Columns |
| --- | --- |
| `integration_snapshots` | `snapshot_id` unique, `operation`, `caller`, `page_size`, `snapshot_at`, `rows jsonb` (published fields only; deleted after expiry) |
| `integration_cursors` | `token_hash` unique, `snapshot_id`, `position`. Kept until the snapshot is 70 minutes old |
| `integration_access_log` | `occurred_at`, `caller` nullable, `operation`, `correlation_id`, `http_status`, `code` nullable, `snapshot_id` nullable, `record_count`, `duration_ms`. Never a credential, body, name or email |

Service credentials are in protected configuration, stored as hashes: `principal_id`, `consumer` (`AMS` or `LMS`), `audience`, `issuer`, `scopes`, `valid_from`, `expires_at`, `revoked`. The repository holds placeholders only.

## Service API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/hrms/directory/units` | Service, `hrms.units.read` | `listOrgUnits`, for AMS | IR-04 |
| `GET` | `/hrms/directory/employees` | Service, `hrms.employees.read` | `listEmployeeDirectory`, for AMS | IR-05, IR-07 |
| `GET` | `/hrms/employee-statuses` | Service, `hrms.employee_statuses.read` | `listEmployeeStatuses`, for AMS and LMS | IR-06, IR-07 |
| `GET` | `/hrms/availability` | Service, `hrms.availability.read` | `listAvailability`, for AMS | IR-08 |

### Fields

All fields are always present. Only the marked ones may be null. Build each item from this list, never from an entity.

| Collection | Fields |
| --- | --- |
| Units | `unitId`, `parentUnitId` (nullable), `unitCode`, `unitName`, `unitStatus`, `revision`, `updatedAt` |
| Employees | `employeeId`, `displayName`, `workEmail` (nullable), `unitId` (nullable), `positionTitle`, `employmentStatus`, `statusEffectiveDate`, `revision`, `updatedAt` |
| Employee statuses | `employeeId`, `employmentStatus`, `statusEffectiveDate`, `revision`, `updatedAt` |
| Availability | `availabilityId`, `employeeId`, `startAt`, `endAt`, `availabilityStatus`, `revision`, `updatedAt` |

```json
{
  "snapshotId": "<opaque>",
  "snapshotAt": "2026-12-23T03:00:00Z",
  "items": [
    { "employeeId": "emp_demo0001", "employmentStatus": "ACTIVE", "statusEffectiveDate": "2026-12-01",
      "revision": 1, "updatedAt": "2026-12-01T01:00:00Z" }
  ],
  "nextCursor": null
}
```

Here `revision` is a JSON number, and there is no `data` wrapper. The envelope, errors and paging of [api-conventions.md](../api-conventions.md) do not apply to these four paths.

### Headers

| Header | Rule |
| --- | --- |
| `Authorization` | `Bearer` with an opaque service credential. Audience `kit-capstone-hrms-api` |
| `X-KIT-Contract-Version` | Required, exactly `1.0.0`. Returned on every response |
| `X-Correlation-ID` | Optional, 1-64 safe characters. Returned, or generated when missing |
| `Cache-Control` | `no-store` on every response |

### Checks, in this order

| # | Condition | Status | Code |
| --- | --- | --- | --- |
| 1 | No valid credential: missing, unknown, expired, revoked, wrong issuer or audience | 401 with a `Bearer` challenge | `INVALID_CREDENTIAL` |
| 2 | Valid, but a human token, the wrong consumer or a missing scope | 403 | `FORBIDDEN` |
| 3 | Invalid correlation ID; the answer has a new one and does not repeat the bad text | 400 | `MALFORMED_REQUEST` |
| 4 | Version header missing | 400 | `MISSING_CONTRACT_VERSION` |
| 5 | Another version | 409 | `CONTRACT_VERSION_UNSUPPORTED` |
| 6 | Bad `pageSize`, unknown parameter, or a changed size with a cursor | 400 | `INVALID_QUERY` |
| 7 | Unknown cursor, or one of another caller or operation | 400 | `INVALID_CURSOR` |
| 8 | Known cursor, snapshot 10 to under 70 minutes old | 409 | `SNAPSHOT_EXPIRED` |
| 9 | More than 10 live snapshots for this caller, with `Retry-After` | 429 | `RATE_LIMITED` |
| 10 | Data store, credential registry or snapshot store unavailable, or the data is inconsistent | 503 | `DEPENDENCY_UNAVAILABLE` |
| 11 | Anything unexpected | 500 | `INTERNAL_ERROR` |

Errors use `application/problem+json` with `type`, `title`, `status`, `detail`, `code`, `correlationId`. An unknown path under `/hrms` gives `404 NOT_FOUND`.

## Operator API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/integration/status` | `integration:read` | Request counts and last successful read per consumer | IR-11 |
| `GET` | `/integration/access-log` | `integration:read:log` | Search. Filters: `correlationId`, `caller`, `operation`, `httpStatus`, `from`, `to`. Sort: `occurredAt` | IR-11 |

These two follow the normal API conventions.

## Rules

1. A request without a cursor creates a snapshot in one `REPEATABLE READ` transaction and stores the allowed fields only. Items are in ascending ASCII order of their external ID.
2. `pageSize` is 1 to 100, default 50. A cursor is random, at most 512 characters, and bound to caller, operation, snapshot, size and position. Repeating it returns the same page.
3. A snapshot lives 10 minutes, without extension, also across a restart. From 70 minutes the cursor is unknown.
4. Every page checks the credential again. A credential revoked after page one is refused on page two.
5. LMS may call only the statuses, even if its credential holds another scope by mistake.
6. The two employee collections hold every registered employee, also `INACTIVE` and `SEPARATED`, from the same row with the same revision. Drafts, planned appointments and future statuses never appear.
7. Units include inactive ones and every parent. Availability holds shared windows only, also past and cancelled ones.
8. A record that cannot form a valid item makes the request fail with 503 and an alert. Nothing is left out silently, and no status is ever assumed to be `ACTIVE`.
9. A read changes no business data. HRMS screens keep working when the credential registry is missing.
10. Fixture loading, clock control and fault injection exist only in the `test` and `conformance` profiles and are off everywhere else. They are not shared endpoints.
11. No employee number, private contact, reporting line, appointment, contract, flag, leave type, quantity, reason or request ID is ever published.

## Integration

- **Uses:** `UnitProjectionSource` (organization), `EmployeeProjectionSource` (employee), `AvailabilityProjectionSource` (leave).
- **Audits:** denied service access. Every request is in the access log.

## Acceptance tests

- IR-HRMS-01: without a version, with `2.0.0` and with a bad correlation ID the answers are 400, 409 and 400.
- IR-HRMS-02: AMS gets 200 four times; LMS gets 200 once and 403 three times; a human HR token gets 403; an expired, foreign or missing credential gets 401.
- IR-HRMS-03: with `pageSize=1`, a rename after page one does not change page two; a new request shows revision 2. At 10 minutes the cursor gives 409, at 70 minutes 400.
- IR-HRMS-05: the raw item has exactly nine fields.
- IR-HRMS-07: after a separation both new snapshots show `SEPARATED`, the same date and revision 2.
- IR-HRMS-10: with the database stopped after page one, page two is 503 or the same captured page.
- IR-HRMS-11: a successful and a refused request can be found by correlation ID, without name, email or credential.
