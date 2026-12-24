# employee: academic profiles

**Owner:** Khemrak Pasey · **SRS v0.4:** ACAD-01 to ACAD-04 · **Package:** `modules/employee`

> **Extra, kept from the first scope.** The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`).

## Scope

Lecturer rank, degrees, teachable subjects and certifications. This is HR information about a person. Teaching assignments belong to AMS.

## Data

| Table | Columns |
| --- | --- |
| `academic_profiles` | `employee_id`, `lecturer_rank`, `employment_type`, `effective_from`, `effective_to` |
| `academic_degrees` | `employee_id`, `level`, `title`, `field`, `institution`, `graduation_year int`, `is_highest bool`; at most one highest per employee |
| `subjects` | `code` unique, `name`, `active bool` |
| `employee_subjects` | `employee_id`, `subject_id`, unique pair |
| `certifications` | `employee_id`, `name`, `issuer`, `issued_on`, `expires_on` nullable, file columns nullable |

| Enum | Values |
| --- | --- |
| `LecturerRank` | `ASSISTANT_LECTURER`, `LECTURER`, `SENIOR_LECTURER`, `ASSISTANT_PROFESSOR`, `ASSOCIATE_PROFESSOR`, `PROFESSOR` |
| `DegreeLevel` | `ASSOCIATE`, `BACHELOR`, `MASTER`, `DOCTORATE`, `OTHER` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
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

**`DegreeRequest`**: `level`*, `title`*, `field`*, `institution`*, `graduationYear`* (1950 to this year), `highest`

**`LecturerRankRequest`**: `rank`*, `employmentType`*, `effectiveFrom`*

**`CertificationRequest`**: `name`*, `issuer`*, `issuedOn`*, `expiresOn`

## Rules

1. Marking a degree as highest clears the previous one.
2. A new rank closes the previous rank the day before it starts.
3. None of these fields is published to AMS or LMS, and changing them leaves the employee's `revision` alone.
4. Certificate files are stored through [document](document.md) with category `CERTIFICATE`.

## Acceptance tests

- ACAD-04: filter lecturers in a unit whose certification expires within 60 days.
