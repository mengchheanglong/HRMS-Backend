# employee: staff records and academic profiles

**Owner:** Khemrak Pasey · **SRS:** 3.2 (EMP-01 to EMP-05, ACAD-01 to ACAD-04) · **Package:** `modules/employee`

## Scope

Staff profile, emergency contacts, status history, staff documents, lecturer rank, degrees, subjects and certifications. Department and position come from `organization`; contracts from `contract`; salary from `payroll`.

## Data

| Table | Columns |
| --- | --- |
| `employees` | `staff_no varchar(20)` unique, `full_name varchar(160)`, `khmer_name varchar(160)`, `gender` nullable (`FEMALE`, `MALE`, `OTHER`), `date_of_birth` nullable, `work_email` unique nullable, `personal_email`, `phone`, `address`, `hire_date`, `departure_date`, `employment_type`, `status` |
| `emergency_contacts` | `employee_id`, `name`, `relationship`, `phone` |
| `employee_status_history` | `employee_id`, `from_status`, `to_status`, `effective_date`, `reason`. Append-only |
| `employee_documents` | `employee_id`, `category`, `title`, `visible_to_employee bool`, file columns, `archived_at` |
| `academic_profiles` | `employee_id`, `lecturer_rank`, `employment_type`, `effective_from`, `effective_to` |
| `academic_degrees` | `employee_id`, `level`, `title`, `field`, `institution`, `graduation_year int`, `is_highest bool`; at most one highest per employee |
| `subjects` | `code` unique, `name`, `active bool` |
| `employee_subjects` | `employee_id`, `subject_id`, unique pair |
| `certifications` | `employee_id`, `name`, `issuer`, `issued_on`, `expires_on` nullable, file columns nullable |

| Enum | Values |
| --- | --- |
| `EmployeeStatus` | `ACTIVE`, `SUSPENDED`, `RESIGNED`, `TERMINATED`, `CONTRACT_ENDED`, `INACTIVE` |
| `EmploymentType` | `FULL_TIME`, `PART_TIME`, `TEMPORARY`, `INTERN` |
| `DocumentCategory` | `IDENTITY`, `CONTRACT`, `EDUCATION`, `CERTIFICATE`, `MEDICAL`, `OTHER` |
| `LecturerRank` | `ASSISTANT_LECTURER`, `LECTURER`, `SENIOR_LECTURER`, `ASSISTANT_PROFESSOR`, `ASSOCIATE_PROFESSOR`, `PROFESSOR` |
| `DegreeLevel` | `ASSOCIATE`, `BACHELOR`, `MASTER`, `DOCTORATE`, `OTHER` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/employees` | `employee:read:all` or `:department` | Search. Filters: `q` (name, staff number, email), `departmentId`, `positionId`, `status`, `employmentType`. Sort: `fullName`, `staffNo`, `hireDate` | EMP-02 |
| `GET` | `/employees/lookup` | `employee:lookup` | Active employees for pickers; returns `EmployeeSummary`. Filters: `q`, `departmentId` | EMP-02 |
| `POST` | `/employees` | `employee:write` | Create an employee and first assignment | EMP-01, ORG-02 |
| `GET` | `/employees/{id}` | `employee:read:all` or `:department` | Full profile. A manager gets work details only | EMP-01 |
| `PUT` | `/employees/{id}` | `employee:write` | Update the profile | EMP-01 |
| `POST` | `/employees/{id}/status-changes` | `employee:write` | Change status with an effective date | EMP-04, EMP-05 |
| `GET` | `/employees/{id}/status-history` | `employee:read:all` | Status history, not paged | EMP-04 |
| `GET` | `/employees/{id}/documents` | `employee-document:manage` | Staff documents, not paged | EMP-03 |
| `POST` | `/employees/{id}/documents` | `employee-document:manage` | Upload a document (multipart) | EMP-03 |
| `GET` | `/employees/{id}/documents/{documentId}/file` | `employee-document:manage` | Download | EMP-03 |
| `POST` | `/employees/{id}/documents/{documentId}/archive` | `employee-document:manage` | Hide without deleting | EMP-03 |
| `GET` | `/employees/{id}/academic-profile` | `employee:read:all` or `:department` | Rank history, degrees, subjects, certifications | ACAD-01 to ACAD-04 |
| `POST` | `/employees/{id}/lecturer-ranks` | `employee:write` | Record a rank from a date | ACAD-01 |
| `POST` | `/employees/{id}/degrees` | `employee:write` | Add a degree | ACAD-02 |
| `PUT` | `/employees/{id}/degrees/{degreeId}` | `employee:write` | Update a degree | ACAD-02 |
| `DELETE` | `/employees/{id}/degrees/{degreeId}` | `employee:write` | Remove a wrong entry; audited | ACAD-02 |
| `PUT` | `/employees/{id}/subjects` | `employee:write` | Replace teachable subjects | ACAD-03 |
| `POST` | `/employees/{id}/certifications` | `employee:write` | Add a certification (multipart, file optional) | ACAD-04 |
| `PUT` | `/employees/{id}/certifications/{certificationId}` | `employee:write` | Update a certification | ACAD-04 |
| `GET` | `/employees/{id}/certifications/{certificationId}/file` | `employee:read:all` | Download the certificate | ACAD-04 |
| `DELETE` | `/employees/{id}/certifications/{certificationId}` | `employee:write` | Remove a wrong entry; audited | ACAD-04 |
| `GET` | `/subjects` | Signed in | Subject list, not paged. Filter: `active` | ACAD-03 |
| `POST` | `/subjects` | `employee:write` | Add a subject | ACAD-03 |
| `PUT` | `/subjects/{id}` | `employee:write` | Rename or deactivate | ACAD-03 |
| `GET` | `/lecturer-qualifications` | `employee:read:all` or `:department` | Filters: `departmentId`, `degreeLevel`, `rank`, `subjectId`, `certificationExpiresBefore`. Sort: `fullName` | ACAD-04 |

## Requests and responses

**`CreateEmployeeRequest`**

| Field | Type | Rules |
| --- | --- | --- |
| `fullName`* | string | 2-160 |
| `khmerName` | string | up to 160 |
| `gender`, `dateOfBirth` | enum, date | optional; birth date in the past |
| `workEmail`, `personalEmail` | email | work email unique |
| `phone`* | string | 8-20 digits, optional `+` |
| `address` | string | up to 500 |
| `hireDate`* | date | |
| `employmentType`* | enum | |
| `departmentId`*, `positionId`* | UUID | not archived; the position belongs to the department |
| `approverEmployeeId` | UUID | active; not the employee |
| `emergencyContacts` | list | up to 3, each `name`*, `relationship`*, `phone`* |

**`UpdateEmployeeRequest`**: the same without `departmentId`, `positionId` and `approverEmployeeId`, plus `version`*. Department changes go through `organization` or `promotion`.

**`EmployeeSummaryResponse`** (list): `EmployeeSummary` plus `workEmail`, `phone`, `status`, `employmentType`, `hireDate`

**`EmployeeResponse`**: every field above, plus `id`, `staffNo`, `status`, `departureDate`, `department` (`Ref`), `position` (`Ref`), `approver` (`Ref`), `hasAccount`, `version`. For managers, `gender`, `dateOfBirth`, `personalEmail`, `address` and `emergencyContacts` are null.

**`StatusChangeRequest`**: `status`*, `effectiveDate`* (not in the future), `reason`*

**Document upload**: part `file`*, part `data`: `category`*, `title`*, `visibleToEmployee`

**`DegreeRequest`**: `level`*, `title`*, `field`*, `institution`*, `graduationYear`* (1950 to this year), `highest`

**`LecturerRankRequest`**: `rank`*, `employmentType`*, `effectiveFrom`*

**`CertificationRequest`**: `name`*, `issuer`*, `issuedOn`*, `expiresOn`

## Rules

1. `staffNo` is generated as `KIT-000001` from a database sequence and never changes or repeats.
2. Creating an employee and the first assignment is one transaction.
3. Every status change adds a history row. Rows are never edited.
4. Moving to `RESIGNED`, `TERMINATED`, `CONTRACT_ENDED` or `INACTIVE` deactivates the account in the same transaction. Planned departures use `lifecycle`.
5. Nothing is deleted when an employee is deactivated.
6. Marking a degree as highest clears the previous one.
7. A new rank closes the previous rank the day before it starts.
8. A manager's `POST` attempts return `403`; records outside their departments return `404`.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `DUPLICATE` | Work email or subject code already used |
| 409 | `EMPLOYEE_NOT_ACTIVE` | The action needs an active employee |
| 422 | `POSITION_NOT_IN_DEPARTMENT` | |
| 422 | `ASSIGNMENT_TARGET_ARCHIVED` | Department or position is archived |

## Integration

- **Provides:** `EmployeeLookup`, `EmployeeRegistration`, `EmployeeDepartures`, `EmployeeSelfUpdate`.
- **Uses:** `OrganizationLookup`, `AssignmentCommands`, `UserAccounts`, `FileStorage`.
- **Audits:** profile, status, document and academic changes.

## Acceptance tests

- EMP-01: two employees created at the same time get different staff numbers.
- EMP-02: search by Khmer and Latin name; combined filters; page totals respect manager scope.
- EMP-03: a renamed `.exe` is refused; a file over 10 MB is refused.
- EMP-05: a deactivated employee keeps every earlier record and cannot sign in.
- ACAD-04: filter lecturers in a department whose certification expires within 60 days.
- NFR-07: list and search meet the target with 100 employees.
