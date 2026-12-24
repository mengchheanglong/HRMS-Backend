# employee: employee information (HRMS01)

**Owner:** Khemrak Pasey · **Requirements:** FR-HRMS-01-01 to 01-05, IR-HRMS-07 · **Package:** `modules/employee`

## Scope

One record per employee, with the shared work fields kept apart from the private fields. Unit, position title and status are stored here because they are published, but they change only through [employment](employment.md). Documents are in [document](document.md). Lecturer ranks, degrees, subjects and certifications are an extra: [academic profiles](employee-academic.md).

**Never add** national ID, birth date, gender, home address, family, bank, health, religion, salary or biometric fields, not even as optional ones.

## Data

| Table | Columns |
| --- | --- |
| `employees` | `external_id` unique (`emp_...`), `staff_no varchar(40)` unique ignoring case, `full_name varchar(160)`, `work_email varchar(254)` nullable, `record_state`, `academic_scheduling bool default false`; published by `employment`: `department_id` nullable, `position_id` nullable, `position_title`, `status` nullable, `status_effective_date`; `revision`, `wire_updated_at` |
| `employees`, local | `khmer_name`, `hire_date`, `departure_date`, `employment_type`, all nullable, for the extras. `gender`, `date_of_birth` and `address` still exist, but nothing may use them |
| `employee_private_profiles` | `employee_id` unique, `private_contact varchar(500)`, `internal_note varchar(500)` |
| `employee_field_history` | `employee_id`, `field`, `old_value`, `new_value`, `effective_date`, `reason`, `revision`. Append-only. Restricted fields record that they changed, without values |

| Enum | Values |
| --- | --- |
| `RecordState` | `DRAFT`, `REGISTERED`, `DISCARDED` |
| `EmployeeStatus` | `ACTIVE`, `INACTIVE`, `SEPARATED`; null for a draft |

| Name in the specification | Name here |
| --- | --- |
| employeeId | `external_id`; the internal key is a UUID |
| employeeNumber | `staff_no`, `staffNo` |
| displayName | `full_name`, `fullName` |
| unit | `department` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/employees` | `employee:read:all` | Search. Filters: `q` (number, name), `departmentId`, `status`, `recordState`. Sort: `fullName`, `staffNo` | 01-05 |
| `GET` | `/employees/lookup` | `employee:lookup` | Registered employees for pickers; returns `EmployeeSummary`. Filters: `q`, `departmentId`, `status` | 01-05 |
| `POST` | `/employees/duplicate-check` | `employee:write` | Look for the same number, name or work email before saving | 01-02 |
| `POST` | `/employees` | `employee:write` | Create a draft | 01-01, 01-02 |
| `GET` | `/employees/{id}` | `employee:read:all` | Work profile | 01-03 |
| `PUT` | `/employees/{id}` | `employee:write` | Change name, work email, staff number (draft only) or the scheduling flag | 01-03 |
| `POST` | `/employees/{id}/discard` | `employee:write` | Discard an unused draft; reason required | 01-01 |
| `GET` | `/employees/{id}/private-profile` | `employee:restricted` | Private contact and internal note; audited | 01-04 |
| `PUT` | `/employees/{id}/private-profile` | `employee:restricted` | Change them | 01-04 |
| `GET` | `/employees/{id}/history` | `employee:read:all` | One dated list of field, appointment, status and reporting-line changes, not paged | 01-05 |

## Requests and responses

**`CreateEmployeeRequest`**: `staffNo`* (1-40), `fullName`* (1-160, any script), `workEmail` (up to 254), `duplicateReason` (required when the check warns)

**`DuplicateCheckRequest`**: `staffNo`, `fullName`, `workEmail` · **`DuplicateCheckResponse`**: `numberTaken`, `matches[]` (`staffNo`, `fullName`, `status`)

**`UpdateEmployeeRequest`**: `fullName`*, `workEmail`, `staffNo`, `academicScheduling`*, `duplicateReason`, `version`*

**`PrivateProfile`**: `privateContact`, `internalNote`, `version`

**`EmployeeResponse`**: `id`, `externalId`, `staffNo`, `fullName`, `workEmail`, `recordState`, `status`, `statusEffectiveFrom`, `department` (`Ref`), `position` (`Ref`), `supervisor` (`Ref`), `academicScheduling`, `hasAccount`, `privateProfileAccess` (`ALLOWED` or `RESTRICTED`), `revision`, `version`

**`HistoryEntry`**: `date`, `kind` (`FIELD`, `APPOINTMENT`, `STATUS`, `REPORTING_LINE`), `field`, `before`, `after`, `actor` (`Ref`), `reason`, `recordedAt`

## Rules

1. `external_id` is random, encodes nothing and is never reused, also after a discard.
2. The staff number is compared after trimming and without regard to case. A used number is always refused. The same normalized name or work email is only a warning, and saving then needs a reason (POL-HRMS-03).
3. A returning person keeps the old record; see [employment](employment.md).
4. `revision` rises by exactly 1 in each transaction that changes the name, work email, unit, position title, status or status date, however many of them change. `wire_updated_at` moves with it and with nothing else.
5. A change to the staff number, the scheduling flag, the private profile or any local field leaves `revision` alone.
6. Turning the scheduling flag on calls `AvailabilitySharing`, so windows that have not ended become shared.
7. An HR officer without `employee:restricted` receives `privateProfileAccess: RESTRICTED` and nothing about whether the fields are filled.
8. Restricted text is never searched, listed, reported or exported.
9. A registered employee is never deleted. An HR officer cannot change their own record.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `DUPLICATE` | Staff number already used |
| 409 | `POSSIBLE_DUPLICATE` | Name or email matches and no reason was given |
| 409 | `INVALID_STATE` | Discarding a registered employee, or changing the number of one |

## Integration

- **Provides:** `EmployeeLookup`, `EmployeePublication` (used by `employment` and `organization` to change published fields), `EmployeeProjectionSource` (used by `integration`).
- **Uses:** `EmploymentLookup`, `ReportingLines`, `OrganizationLookup`, `UserAccounts`, `AvailabilitySharing`.
- **Audits:** create, discard, field changes, every read and change of the private profile.

## Acceptance tests

- FR-HRMS-01-01: a new draft has an `emp_` ID, no account, and is in neither published employee list.
- FR-HRMS-01-02: `demo-e-0001` is refused when `DEMO-E-0001` exists; a second person with the same name needs a reason.
- FR-HRMS-01-03: changing the email gives revision 2 in both projections; changing the private contact afterwards leaves it at 2.
- FR-HRMS-01-04: raw responses for an officer without the permission, the supervisor and the employee hold neither field, neither field, and only the private contact.
- FR-HRMS-01-05: Khmer and Japanese names can be searched and are returned unchanged.
