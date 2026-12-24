# recruitment: job openings, applicants and interviews

**Owner:** Mom Sothireak · **SRS:** 3.8 (REC-01 to REC-07) · **Package:** `modules/recruitment`

> **Extra, kept from the first scope** (HRMS06, optional). The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`).

## Scope

Job openings, public careers page, applications, stages, interviews and hiring. Applicants have no accounts and cannot look up their application.

## Data

| Table | Columns |
| --- | --- |
| `job_openings` | `slug` unique, `title`, `department_id`, `position_id` nullable, `description text`, `requirements text`, `employment_type`, `closing_date` nullable, `status`, `published_at`, `closed_at` |
| `applicants` | `job_opening_id`, `reference_no varchar(20)` unique, `full_name`, `email`, `phone`, `cover_note`, `source` (`PUBLIC`, `HR`), `applied_at`, `stage`, `employee_id` nullable unique, `hired_at`. Unique by opening and lowercase email |
| `applicant_files` | `applicant_id`, `kind` (`CV`, `SUPPORTING`), file columns |
| `applicant_stage_history` | `applicant_id`, `from_stage`, `to_stage`, `note`. Append-only |
| `interviews` | `applicant_id`, `scheduled_at timestamptz`, `duration_minutes`, `location`, `interviewer_employee_ids uuid[]`, `status`, `outcome`, `notes text` |

| Enum | Values |
| --- | --- |
| `JobOpeningStatus` | `DRAFT`, `PUBLISHED`, `CLOSED` |
| `ApplicantStage` | `APPLIED`, `SHORTLISTED`, `INTERVIEW`, `OFFER`, `HIRED`, `REJECTED` |
| `InterviewStatus` | `SCHEDULED`, `COMPLETED`, `CANCELLED`, `NO_SHOW` |
| `InterviewOutcome` | `PASS`, `HOLD`, `FAIL` |

```mermaid
stateDiagram-v2
  [*] --> APPLIED
  APPLIED --> SHORTLISTED
  SHORTLISTED --> INTERVIEW
  INTERVIEW --> OFFER
  OFFER --> HIRED : hire action only
  APPLIED --> REJECTED
  SHORTLISTED --> REJECTED
  INTERVIEW --> REJECTED
  OFFER --> REJECTED
  REJECTED --> APPLIED : HR reopens with a note
```

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/public/jobs` | Public | Published vacancies. Filters: `q`, `departmentId`, `employmentType` | REC-06 |
| `GET` | `/public/jobs/{slug}` | Public | One published vacancy | REC-06 |
| `POST` | `/public/jobs/{slug}/applications` | Public | Apply (multipart, rate limited) | REC-06, REC-07 |
| `GET` | `/job-openings` | `recruitment:manage` | List. Filters: `q`, `departmentId`, `status`. Sort: `createdAt`, `closingDate`, `title` | REC-01 |
| `POST` | `/job-openings` | `recruitment:manage` | Create a draft | REC-01 |
| `GET` | `/job-openings/{id}` | `recruitment:manage` | Detail with applicant count per stage | REC-01 |
| `PUT` | `/job-openings/{id}` | `recruitment:manage` | Update | REC-01 |
| `POST` | `/job-openings/{id}/publish` | `recruitment:manage` | Show on the careers page | REC-06 |
| `POST` | `/job-openings/{id}/close` | `recruitment:manage` | Stop applications | REC-06 |
| `GET` | `/applicants` | `recruitment:manage` | Queue. Filters: `jobOpeningId`, `stage`, `q`, `source`, `from`, `to`. Sort: `appliedAt`, `fullName` | REC-02, REC-07 |
| `POST` | `/applicants` | `recruitment:manage` | Add an applicant by hand (multipart) | REC-02 |
| `GET` | `/applicants/{id}` | `recruitment:manage` | Detail with files, history and interviews | REC-02, REC-03 |
| `PUT` | `/applicants/{id}` | `recruitment:manage` | Correct contact details | REC-02 |
| `GET` | `/applicants/{id}/files/{fileId}` | `recruitment:manage` | Download a file | REC-02 |
| `POST` | `/applicants/{id}/stage` | `recruitment:manage` | Move to another stage | REC-03 |
| `POST` | `/applicants/{id}/hire` | `recruitment:manage` | Convert to an employee, once | REC-05 |
| `POST` | `/applicants/{id}/interviews` | `recruitment:manage` | Schedule an interview | REC-04 |
| `GET` | `/interviews` | `recruitment:manage` | Calendar list, not paged. `from`*, `to`* (up to 62 days) | REC-04 |
| `PUT` | `/interviews/{id}` | `recruitment:manage` | Reschedule | REC-04 |
| `POST` | `/interviews/{id}/result` | `recruitment:manage` | Record status, outcome and notes | REC-04 |
| `POST` | `/interviews/{id}/cancel` | `recruitment:manage` | Cancel; reason required | REC-04 |

## Requests and responses

**`JobOpeningRequest`**: `title`*, `departmentId`*, `positionId`, `description`*, `requirements`, `employmentType`*, `closingDate`; `version`* on update

**`PublicJobResponse`**: `slug`, `title`, `departmentName`, `description`, `requirements`, `employmentType`, `closingDate`, `publishedAt`. No internal IDs or counts.

**`PublicApplicationRequest`** (parts `data`*, `cv`*, `documents` up to 3): `fullName`*, `email`*, `phone`*, `coverNote` (up to 2000), `privacyAccepted`* (must be true)

**`PublicApplicationResponse`**: `referenceNo` only

**`CreateApplicantRequest`**: `jobOpeningId`*, `fullName`*, `email`*, `phone`*, `appliedOn`*, `coverNote`, with the same file parts

**`ApplicantResponse`**: `id`, `referenceNo`, `jobOpening` (`Ref`), `fullName`, `email`, `phone`, `coverNote`, `source`, `appliedAt`, `stage`, `files[]`, `stageHistory[]`, `interviews[]`, `employeeId`, `version`

**`ChangeStageRequest`**: `stage`* (not `HIRED`), `note` (required for `REJECTED` and for reopening)

**`HireRequest`**: `hireDate`*, `employmentType`*, `departmentId`*, `positionId`*, `approverEmployeeId`, `checklistTemplateId`

**`HireResponse`**: `employeeId`, `staffNo`, `checklistId`

**`InterviewRequest`**: `scheduledAt`*, `durationMinutes`* (15-480), `location`*, `interviewerEmployeeIds`* (1-5)

**`InterviewResultRequest`**: `status`* (`COMPLETED`, `NO_SHOW`), `outcome` (required for `COMPLETED`), `notes`

## Rules

1. An opening accepts applications only while `PUBLISHED` and before the end of `closingDate` in Phnom Penh. Otherwise public endpoints return `404`.
2. Public responses never reveal other applicants or whether an email has applied before. A repeated email for the same opening returns a normal `201` with a new-looking reference, stores nothing, and logs the event without personal data.
3. Limits: 5 applications per hour per IP and opening. Files are checked by real type and size before storage.
4. Stages move one step forward, or to `REJECTED`. Moving to `INTERVIEW` does not need a scheduled interview.
5. Hiring needs stage `OFFER`. It locks the applicant, registers the employee, starts onboarding, and sets `HIRED` and `employee_id`, in one transaction.
6. Hiring does not create an account. An administrator does that through the onboarding task.
7. A closed opening keeps its applicants. It can be published again.
8. Interviewers are notified by HR outside the system in this release; interview notes are visible to HR only.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `STAGE_TRANSITION_INVALID` | The move is not in the diagram |
| 409 | `ALREADY_HIRED` | The applicant is already an employee |
| 409 | `APPLICANT_EXISTS` | HR adds the same email to the same opening |
| 409 | `OPENING_NOT_EDITABLE` | Changing the department of an opening that has applicants |
| 422 | `CV_REQUIRED` | |
| 422 | `INTERVIEW_IN_PAST` | |
| 429 | `RATE_LIMITED` | Rule 3 |

## Integration

- **Uses:** `EmployeeLookup`, `EmployeeRegistration`, `OrganizationLookup`, `OnboardingStarter`, `UserAccounts`, `FileStorage`, `NotificationSender`.
- **Provides:** nothing.
- **Notifies:** `APPLICATION_RECEIVED`, `APPLICANT_STAGE_CHANGED` to HR.
- **Audits:** publish, close, stage changes, hire.

## Acceptance tests

- REC-05: two simultaneous hires create one employee and one checklist. If the checklist fails, no employee remains.
- REC-06: an unpublished or closed vacancy returns `404` publicly.
- REC-07: the sixth application within an hour returns `429` with `Retry-After`; a script renamed to `.pdf` is refused.
- REC-03: every move appears in the history with the actor and time.
