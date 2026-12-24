# administration: policy values and audit

**Owner:** Hong Thanbrathna · **Requirements:** XR-HRMS-07, 09 · **Package:** `modules/administration`

## Scope

Policy values and the audit log. Accounts are in [auth](auth.md), leave types in [leave](leave.md), the work calendar in [attendance](attendance.md).

## Data

| Table | Columns |
| --- | --- |
| `app_settings` | `key` unique, `category` (`SYSTEM`, `HR`; extra: `PAYROLL`), `value_type` (`TEXT`, `INTEGER`, `DECIMAL`, `BOOLEAN`), `value`, `description`. Rows are seeded; the application never adds or removes keys |
| `audit_events` | `occurred_at`, `actor_user_id` nullable, `actor_service` nullable, `actor_name`, `category` (`BUSINESS`, `TECHNICAL`), `action`, `record_type`, `record_id`, `record_revision` nullable, `subject_employee_id` nullable, `outcome` (`SUCCESS`, `DENIED`, `FAILED`), `changes jsonb`, `reason_category` nullable, `correlation_id`. Append-only, enforced by database rights |

### Settings

| Key | Category | Default | Policy | Used by |
| --- | --- | --- | --- | --- |
| `contract.reminder-lead-days` | HR | `60` | POL-HRMS-06 | contract |
| `employment.reminder-lead-days` | HR | `30` | POL-HRMS-27 | employment |
| `attendance.late-grace-minutes` | HR | `10` | POL-HRMS-10 | attendance |
| `attendance.correction-window-days` | HR | `14` | POL-HRMS-11 | attendance |
| `leave.max-backdate-days` | HR | `30` | POL-HRMS-17 | leave |
| `report.small-group-minimum` | HR | `3` | POL-HRMS-21 | report |
| `report.export-max-rows` | SYSTEM | `5000` | POL-HRMS-22 | report |
| `session.inactivity-minutes` | SYSTEM | `30` | POL-HRMS-23 | auth |
| `file.max-size-mb` | SYSTEM | `5` | POL-HRMS-07 | document |

The campus time zone (POL-HRMS-24) and the snapshot limits (POL-HRMS-25) are application configuration, not rows here. A module that needs a new setting adds the seed row in its own migration and this table in the same pull request.

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/settings` | `setting:system` or `setting:hr` | Settings in the caller's categories, not paged | XR-09 |
| `PUT` | `/settings/{key}` | Permission of the setting's category | Change one value | XR-09 |
| `GET` | `/audit-events` | `audit:read:business` or `audit:read:technical` | Search in the caller's category. Filters: `from`, `to`, `actorUserId`, `action`, `recordType`, `recordId`, `subjectEmployeeId`, `correlationId`. Sort: `occurredAt` | XR-07 |
| `GET` | `/audit-events/{id}` | Same as the list | One event | XR-07 |

There is no endpoint to create, change or delete audit events.

## Requests and responses

**`SettingResponse`**: `key`, `category`, `valueType`, `value` (string), `description`, `policyId`, `updatedAt`, `version` · **`UpdateSettingRequest`**: `value`*, `version`*

**`AuditEventResponse`**: `id`, `occurredAt`, `actor` (`Ref` or null), `service`, `action`, `recordType`, `recordId`, `recordRevision`, `subjectEmployee` (`Ref`), `outcome`, `reasonCategory`, `correlationId`; the detail adds `changes[]` (`field`, `before`, `after`)

## Rules

1. Values are checked against their type and range. An invalid value in configuration stops the start; the application never falls back silently.
2. A change applies to later actions only. It never recalculates an approved quantity, a ledger entry or a recorded attendance day.
3. A business audit event is written in the same transaction as the change. If it cannot be written, the change is not saved.
4. For restricted and contract fields, `changes` holds the field name only. Free-text reasons stay on the business record; the event holds a safe `reasonCategory`.
5. `AuditRecorder` removes fields named `password`, `token`, `hash` or `secret` as a second guard. Modules must not send them.
6. An HR officer without `document:restricted` sees that an event about a restricted record happened, but not the record's title.
7. Audited actions are listed under "Audits" in each feature file. They include every opening of a restricted or contract file or field group, every export, and every denied access.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 422 | `SETTING_VALUE_INVALID` | Rule 1 |

## Integration

- **Provides:** `AppSettings`, and the implementation of `common.audit.AuditRecorder`.
- **Uses:** `EmployeeLookup` for names.
- **Audits:** setting changes.

## Acceptance tests

- XR-HRMS-07: an attendance correction, a leave approval and the opening of a contract file can be found with actor, record, time and outcome, and show no private value.
- XR-HRMS-07: `UPDATE` and `DELETE` on `audit_events` fail for the application's database user.
- XR-HRMS-07: when the audit insert fails, the business change is rolled back.
- XR-HRMS-09: with the grace period changed from 10 to 5, a new check-in 7 minutes late is flagged and an old one is not.
