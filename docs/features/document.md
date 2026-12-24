# document: employee documents (HRMS05)

**Owner:** Mom Sothireak · **Requirements:** FR-HRMS-05-01 to 05-04 · **Package:** `modules/document` (new)

## Scope

One safe place for files: employee documents, contract files and the documents HR attaches to a request. Only fictional files are allowed. Malware scanning is not in the required version and is recorded as a limitation.

## Data

| Table | Columns |
| --- | --- |
| `documents` | `employee_id`, `title varchar(160)`, `category`, `classification`, `employee_visible bool default false`, `state`, `withdraw_reason` |
| `document_versions` | `document_id`, `version_number`, file columns, `uploaded_by`. Unique by document and number, and by storage key |

| Enum | Values |
| --- | --- |
| `DocumentCategory` | `QUALIFICATION`, `CERTIFICATE`, `EMPLOYMENT`, `CONTRACT`, `HR_RESPONSE` |
| `Classification` | `STANDARD`, `RESTRICTED` |
| `DocumentState` | `AVAILABLE`, `WITHDRAWN` |

| Who may open it | Standard | Restricted | Contract |
| --- | --- | --- | --- |
| HR officer | Yes | No | No |
| HR officer with `document:restricted` | Yes | Yes | Only with `contract:manage` as well |
| The employee, own file | If marked visible | If an officer with `document:restricted` marked it visible | No |
| Supervisor, leadership viewer, operator, other employees, AMS, LMS | No | No | No |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/employees/{id}/documents` | `document:manage` | Documents the caller may open, not paged. Filters: `category`, `state` | 05-02 |
| `POST` | `/employees/{id}/documents` | `document:manage` | Upload (multipart) | 05-01, 05-02 |
| `GET` | `/documents/{id}` | `document:manage` | Metadata and versions | 05-02, 05-04 |
| `PUT` | `/documents/{id}` | `document:manage` | Title, category, class, visibility | 05-02 |
| `POST` | `/documents/{id}/versions` | `document:manage` | Add a version (multipart) | 05-04 |
| `POST` | `/documents/{id}/withdraw` | `document:manage` | Withdraw; reason required | 05-04 |
| `GET` | `/documents/{id}/versions/{number}/file` | `document:manage` | Download any version, also of a withdrawn document | 05-03, 05-04 |
| `GET` | `/me/documents` | Own | Own visible documents, not paged | 05-03, 12-03 |
| `GET` | `/me/documents/{id}/file` | Own | Newest version of an available, visible document | 05-03, 12-03 |

## Requests and responses

**`DocumentRequest`** (part `data`; part `file`*): `title`*, `category`*, `classification`*, `employeeVisible` · **`UpdateDocumentRequest`**: the same fields plus `reason` and `version`*

**`DocumentResponse`**: `id`, `title`, `category`, `classification`, `employeeVisible`, `state`, `current` (`FileInfo`), `versions[]` (`number`, `file`, `uploadedBy`, `uploadedAt`), `version`

**`DocumentListResponse`**: `documents[]`, `restrictedNotShown` (bool). It is true whenever the caller lacks `document:restricted`, whether or not hidden documents exist

**`MyDocumentResponse`**: `id`, `title`, `category`, `file` (`FileInfo`)

## Rules

1. Allowed types are PDF, PNG, JPEG and TXT, up to 5 MB, one file per version (POL-HRMS-07). Extension, declared type and real content must agree. An empty file is refused.
2. The original name is stored as text without path characters. The storage key is random and never leaves the server.
3. A failed save leaves nothing reachable; a failed new version leaves the old one in place.
4. "Not visible to the employee" is the default.
5. Changing to or from `RESTRICTED` needs `document:restricted`, and lowering also needs a reason.
6. `CONTRACT` is always `RESTRICTED`, never visible to the employee, and cannot be moved to another category. It can be created only through [contract](contract.md).
7. Session, permission, scope and state are checked on every download. An unknown, foreign, withdrawn or older version gives the employee the same `404`.
8. Files are sent as attachments with `nosniff` and `no-store`. No address opens a file without a session.
9. No count, title or type of a hidden document is ever returned.
10. HR officers cannot upload or change documents of their own record.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 413, 415 | `FILE_TOO_LARGE`, `FILE_TYPE_NOT_ALLOWED` | Rule 1 |
| 422 | `FILE_EMPTY` | Rule 1 |
| 403 | `ACCESS_DENIED` | Rule 5 without the permission |
| 422 | `CLASSIFICATION_NOT_ALLOWED` | Rule 6 |

## Integration

- **Provides:** `DocumentStore`, used by `contract` and `selfservice`.
- **Uses:** `FileStorage`, `EmployeeLookup`, `AppSettings`.
- **Audits:** upload, change, withdrawal, and every opening of a restricted or contract file.

## Acceptance tests

- FR-HRMS-05-01: an executable renamed to `diploma.pdf` and a 6 MB PDF are refused; `../../x.pdf` is stored under a random key.
- FR-HRMS-05-02: an officer without `document:restricted` receives only the standard document and `restrictedNotShown`.
- FR-HRMS-05-03: the owner opens a visible certificate; another employee, the supervisor, a leadership viewer and a visitor are refused.
- FR-HRMS-05-04: after version 2 and a withdrawal, the employee is refused and HR can open both versions.
