# selfservice: employee portal and document requests

**Owner:** Vy Seoul · **SRS:** 3.14 (SELF-01 to SELF-05) · **Package:** `modules/selfservice`

## Scope

The employee's own profile, contact details, contract summary and schedule, plus HR document requests. Own attendance, leave, payslips, checklists, reviews, training and benefits are served by their own modules:

| Need | Endpoint | Module |
| --- | --- | --- |
| Attendance, overtime | `/me/attendance`, `/me/overtime-requests` | attendance |
| Leave | `/me/leave-balances`, `/me/leave-requests` | leave |
| Payslips | `/me/payslips` | payroll |
| Checklists and tasks | `/me/checklists`, `/me/checklist-tasks` | lifecycle |
| Reviews and plans | `/me/reviews`, `/me/improvement-plans` | performance |
| Training | `/me/training`, `/me/development-activities` | training |
| Benefits | `/me/benefits` | benefit |
| Notifications | `/me/notifications` | notification |

## Data

| Table | Columns |
| --- | --- |
| `document_requests` | `employee_id`, `type`, `other_type_text`, `reason`, `status`, `decided_by`, `decided_at`, `decision_reason`, `fulfilled_by`, `fulfilled_at`, file columns nullable |

| Enum | Values |
| --- | --- |
| `DocumentRequestType` | `EMPLOYMENT_CERTIFICATE`, `SALARY_CERTIFICATE`, `EXPERIENCE_LETTER`, `CONTRACT_COPY`, `OTHER` |
| `DocumentRequestStatus` | `PENDING`, `APPROVED`, `REJECTED`, `FULFILLED`, `CANCELLED` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/me` | Own | Own profile | SELF-01 |
| `PUT` | `/me/contact` | Own | Update own contact details | SELF-02 |
| `GET` | `/me/contract` | Own | Current contract summary | SELF-01 |
| `GET` | `/me/work-schedule` | Own | Schedule for a range. `from`*, `to`* (up to 62 days) | SELF-01 |
| `GET` | `/me/document-requests` | Own | Own requests. Filter: `status` | SELF-05 |
| `POST` | `/me/document-requests` | Own | Submit a request | SELF-05 |
| `POST` | `/me/document-requests/{id}/cancel` | Own | Cancel while pending | SELF-05 |
| `GET` | `/me/document-requests/{id}/file` | Own | Download the finished document | SELF-05 |
| `GET` | `/document-requests` | `document-request:manage` | HR queue. Filters: `status`, `type`, `departmentId`, `employeeId`. Sort: `createdAt` | SELF-05 |
| `GET` | `/document-requests/{id}` | `document-request:manage` | Detail | SELF-05 |
| `POST` | `/document-requests/{id}/approve` | `document-request:manage` | Accept | SELF-05 |
| `POST` | `/document-requests/{id}/reject` | `document-request:manage` | Reject; reason required | SELF-05 |
| `POST` | `/document-requests/{id}/fulfill` | `document-request:manage` | Upload the document (multipart) and finish | SELF-05 |

## Requests and responses

**`MyProfileResponse`**: `id`, `staffNo`, `fullName`, `khmerName`, `workEmail`, `hireDate`, `employmentType`, `status`, `department`, `position`, `approver`, `contact` (`personalEmail`, `phone`, `address`, `emergencyContacts[]`, `version`)

**`UpdateMyContactRequest`**: `personalEmail`, `phone`*, `address`, `emergencyContacts` (up to 3), `version`*

**`MyContractResponse`**: `contractNo`, `type`, `startDate`, `endDate`, `status`. `data` is null when there is no active contract.

**`MyScheduleResponse`**: `days[]` (`date`, `kind`, `start`, `end`)

**`CreateDocumentRequest`**: `type`*, `otherTypeText` (required for `OTHER`), `reason`* (up to 500)

**`DocumentRequestResponse`**: `id`, `employee`, `type`, `otherTypeText`, `reason`, `status`, `decision`, `fulfilledAt`, `file` (`FileInfo`), `createdAt`

## Rules

1. Employees change only the contact fields above. Any other field in the request is refused as unknown.
2. Status moves `PENDING` → `APPROVED` → `FULFILLED`, or `PENDING` → `REJECTED` or `CANCELLED`.
3. HR staff cannot decide or fulfil their own request.
4. `SALARY_CERTIFICATE`: HR cannot see salaries, so HR records the request and uploads a document prepared by a payroll officer outside the system.
5. The finished file is available only to the requester and HR.

## Errors

Only the common codes: `STALE_VERSION`, `INVALID_STATE`, `SELF_ACTION_FORBIDDEN` and `VALIDATION_FAILED`.

## Integration

- **Uses:** `EmployeeLookup`, `EmployeeSelfUpdate`, `OrganizationLookup`, `ContractLookup`, `WorkCalendar`, `UserAccounts`, `FileStorage`, `NotificationSender`.
- **Provides:** nothing.
- **Notifies:** `DOCUMENT_REQUEST_SUBMITTED`, `DOCUMENT_REQUEST_DECIDED`.
- **Audits:** decisions and fulfilment. Contact changes are audited by `employee`.

## Acceptance tests

- SELF-02: sending `hireDate` or `status` in the contact update returns `400` and changes nothing.
- SELF-05: another employee's document returns `404`; a pending request has no file.
- An account without a linked employee gets `403 NO_EMPLOYEE_PROFILE` on `/me` endpoints.
