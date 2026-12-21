# administration: settings and audit

**Owner:** Hong Thanbrathna · **SRS:** 3.17 (ADM-01 to ADM-04) · **Package:** `modules/administration`

## Scope

Business settings and the audit log. Accounts and roles are in `auth`. Calendars and work schedules are in `attendance`.

## Data

| Table | Columns |
| --- | --- |
| `app_settings` | `key varchar(80)` unique, `category`, `value_type`, `value text`, `description`. Rows are seeded; the application never adds or removes keys |
| `audit_events` | `occurred_at`, `actor_user_id` nullable (null means a system job), `actor_name`, `action`, `record_type`, `record_id`, `subject_employee_id` nullable, `before jsonb`, `after jsonb`, `reason`, `request_id`. Append-only, enforced by database permissions |

| Enum | Values |
| --- | --- |
| `SettingCategory` | `SYSTEM`, `HR`, `PAYROLL` |
| `SettingValueType` | `TEXT`, `INTEGER`, `DECIMAL`, `BOOLEAN` |

### Settings

| Key | Category | Default | Used by |
| --- | --- | --- | --- |
| `organization.name` | SYSTEM | `Kirirom Institute of Technology` | Payslip, page header |
| `organization.address` | SYSTEM | empty | Payslip |
| `organization.contact-email` | SYSTEM | empty | Careers page |
| `contract.reminder-lead-days` | HR | `30` | contract |
| `attendance.late-grace-minutes` | HR | `0` | attendance |
| `leave.max-backdate-days` | HR | `7` | leave |
| `reminder.task-days` | HR | `2` | lifecycle |
| `reminder.training-days` | HR | `3` | training |
| `reminder.review-days` | HR | `3` | performance |
| `payroll.default-currency` | PAYROLL | `USD` | Payroll forms |

A module that needs a new setting adds the seed row in its own migration and this table in the same pull request.

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/settings/organization` | Signed in | Organization name, address and contact email | ADM-01 |
| `GET` | `/settings` | `setting:system`, `setting:hr` or `setting:payroll` | Settings in the caller's categories, not paged | ADM-01 |
| `PUT` | `/settings/{key}` | Permission of the setting's category | Change one value | ADM-01, ADM-04 |
| `GET` | `/audit-events` | `audit:read` | Search. Filters: `from`, `to`, `actorUserId`, `action`, `recordType`, `recordId`, `subjectEmployeeId`. Sort: `occurredAt` | ADM-03 |
| `GET` | `/audit-events/{id}` | `audit:read` | Detail with before and after | ADM-03 |

There is no endpoint to create, change or delete audit events.

## Requests and responses

**`SettingResponse`**: `key`, `category`, `valueType`, `value` (string), `description`, `updatedBy`, `updatedAt`, `version`

**`UpdateSettingRequest`**: `value`*, `version`*

**`AuditEventResponse`**: `id`, `occurredAt`, `actor` (`Ref` or null), `action`, `recordType`, `recordId`, `subjectEmployee` (`Ref`), `reason`, `requestId`; detail adds `before`, `after`

## Rules

1. Values are checked against their type and range: day counts from 0 to 365, currency `USD` or `KHR`.
2. A setting change applies to later operations only. It never recalculates history.
3. An audit event is written in the same transaction as the change.
4. `AuditRecorder` removes fields named `password`, `token`, `hash` or `secret`. For `compensation.*` and `payroll.*` actions it keeps field names and drops values. This is a second guard; modules must not send them.
5. Audited actions are listed under "Audits" in each feature file. ADM-02 requires: accounts, roles, compensation, contracts, attendance, leave, promotions, transfers, benefit enrollment, reviews and payroll decisions.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 422 | `SETTING_VALUE_INVALID` | Rule 1 |

## Integration

- **Provides:** `AppSettings`, and the implementation of `common.audit.AuditRecorder`.
- **Uses:** `EmployeeLookup` for names.

## Acceptance tests

- ADM-01: HR cannot see or change a `SYSTEM` or `PAYROLL` setting.
- ADM-02: one test per area in rule 5 finds the event with actor, time and record.
- ADM-03: `UPDATE` and `DELETE` on `audit_events` fail for the application's database user.
- A payroll line change is audited without its amount.
