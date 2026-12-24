# API conventions

These rules apply to every endpoint except the four service operations under `/hrms`, which follow [their own contract](features/integration.md). Feature files describe only what is specific to them.

## 1. Basics

| Topic | Rule |
| --- | --- |
| Base URL | `/api/v1` |
| Format | JSON, UTF-8, `camelCase` fields; `multipart/form-data` for uploads |
| Paths | Plural nouns in kebab-case: `/leave-requests/{id}` |
| Identifiers | UUID. Published records also have an `externalId` such as `emp_...`; only the service API uses it as the key. Human-readable numbers such as `staffNo` are display fields |
| Authentication | `Authorization: Bearer <accessToken>`, except the [public endpoints](security.md#2-public-endpoints) |
| Dates | `2027-01-15` for HR dates; `2027-01` for a month in extras |
| Times | `08:00` for schedule times |
| Instants | `2027-01-15T01:30:00Z`, always UTC. The client displays Asia/Phnom_Penh |
| Money | `{"amount": "800.00", "currency": "USD"}`. The amount is a **string** |
| Decimals | Strings for hours, days, weights and scores: `"7.50"` |
| Nulls | Optional fields are present with `null`, never omitted |
| Unknown request fields | Rejected with `400 MALFORMED_REQUEST` |

## 2. Methods

| Method | Use | Success |
| --- | --- | --- |
| `GET` | Read, no side effects | `200` |
| `POST /things` | Create | `201` with `Location` header and body |
| `PUT /things/{id}` | Replace the editable fields | `200` with body |
| `POST /things/{id}/<verb>` | State change such as `approve` | `200` with body |
| `DELETE` | Only where a feature file lists it | `204` |

History is kept, so most records are archived, cancelled or ended rather than deleted.

## 3. Success body

One record:

```json
{ "data": { "id": "0f8c5a52-0d7e-4d0e-9a35-1f3f0b8f2a11", "name": "Computer Science" } }
```

A list:

```json
{
  "data": [ { "id": "0f8c5a52-0d7e-4d0e-9a35-1f3f0b8f2a11", "name": "Computer Science" } ],
  "meta": { "page": 0, "size": 20, "totalElements": 1, "totalPages": 1 }
}
```

Lists marked "not paged" return `data` without `meta`. File downloads return the raw file. An action with nothing to return uses `204`.

## 4. Error body

```json
{
  "error": {
    "code": "VALIDATION_FAILED",
    "message": "Some fields are not valid.",
    "fieldErrors": [
      { "field": "endDate", "code": "DATE_RANGE_INVALID", "message": "End date must be on or after the start date." }
    ],
    "requestId": "b1c9f0e2",
    "timestamp": "2027-01-15T01:30:00Z"
  }
}
```

Clients decide by `code`, never by `message`. `fieldErrors` is an empty list when it does not apply. Stack traces, SQL and class names are never returned.

| Status | Code | Meaning |
| --- | --- | --- |
| 400 | `MALFORMED_REQUEST` | The body or a parameter cannot be read |
| 405 | `METHOD_NOT_ALLOWED` | The path exists, but not with this method |
| 401 | `UNAUTHENTICATED` | Token missing, invalid or expired. The client refreshes once |
| 401 | `SESSION_REVOKED` | Signed out, account deactivated or password reset. The client goes to login |
| 403 | `ACCESS_DENIED` | The permission is missing |
| 403 | `PASSWORD_CHANGE_REQUIRED` | A temporary password must be changed first |
| 403 | `EMPLOYMENT_NOT_ACTIVE` | The linked employee is not `ACTIVE`. The client shows a neutral page |
| 403 | `NO_EMPLOYEE_PROFILE` | A `/me` endpoint was called by an account with no linked employee |
| 403 | `SELF_ACTION_FORBIDDEN` | Acting on one's own request or record where that is forbidden |
| 404 | `NOT_FOUND` | Does not exist, **or is outside the caller's scope** |
| 409 | `STALE_VERSION` | Someone else changed the record. Reload it |
| 409 | `INVALID_STATE` | The action is not allowed in the current status |
| 409 | `DUPLICATE` | A unique value already exists; `fieldErrors` names it |
| 413 | `FILE_TOO_LARGE` | |
| 415 | `FILE_TYPE_NOT_ALLOWED` | |
| 422 | `VALIDATION_FAILED` | Well-formed but not valid; see `fieldErrors` |
| 429 | `RATE_LIMITED` | See the `Retry-After` header |
| 500 | `INTERNAL_ERROR` | Unexpected; quote the `requestId` |

An out-of-scope record returns `404`, so a caller cannot discover that it exists. Codes specific to a feature are listed in its file.

## 5. Lists

| Parameter | Rule |
| --- | --- |
| `page` | Starts at 0. Default 0 |
| `size` | Default 20, maximum 100 |
| `sort` | `field,asc` or `field,desc`; repeatable. Only fields listed in the feature file; otherwise `400` |
| `q` | Case-insensitive text search, at least 2 characters |
| Filters | Exact match by field name. Repeat a parameter for several values: `status=PENDING&status=APPROVED` |
| Date ranges | `from` and `to`, both inclusive |

Every list has a stable final sort by `id`.

## 6. Concurrent edits

Editable records return `version`. A `PUT` must send the version it read; a mismatch returns `409 STALE_VERSION`. State changes lock the row and check its status, so repeating one has no second effect. Leave approval also sends the `version` and quantity that the decision maker saw. A repeated leave decision or submission by the same authorized person returns the result already reached; everywhere else it returns `409 INVALID_STATE`. Access is always checked first, so a repeat never tells an outsider what was decided.

## 7. Files

| Category | Types | Maximum size |
| --- | --- | --- |
| Every required upload | PDF, PNG, JPEG, TXT | 5 MB, one file per version |
| Extra: CV | PDF | 5 MB |
| Extra: applicant supporting documents | PDF, JPEG, PNG | 5 MB each, 3 files |

- The upload part is named `file` unless the feature file says otherwise. JSON sent with it goes in a part named `data`, with content type `application/json`.
- The server checks the real content type, not only the extension.
- Responses carry `FileInfo`, never a storage key.
- Downloads send `Content-Disposition: attachment`, `X-Content-Type-Options: nosniff` and `Cache-Control: no-store`.

## 8. CSV exports

`GET .../export` accepts the same filters as its list or report. It returns `text/csv; charset=utf-8` with a byte order mark so Excel shows Khmer text. Text cells starting with `=`, `+`, `-`, `@`, tab or carriage return are prefixed with `'` to block formula injection. The export contains only what the caller may see on screen. Above 5,000 rows it is refused, never cut short.

## 9. Shared shapes

| Name | Fields |
| --- | --- |
| `Ref` | `id`, `name` |
| `EmployeeSummary` | `id`, `staffNo`, `fullName`, `departmentName`, `positionTitle` |
| `Money` | `amount`, `currency` (`USD` or `KHR`) |
| `FileInfo` | `id`, `fileName`, `contentType`, `sizeBytes`, `uploadedAt` |
| `Decision` | `decidedBy` (`Ref`), `decidedAt`, `reason`, `takeoverReason` |
| `ReasonRequest` | `reason`, at most 500 characters. Optional for `approve`; required for `reject`, `cancel` and anything a feature file marks |

## 10. Versioning and documentation

- Adding an endpoint or an optional field is compatible. Renaming, removing, retyping or making a field required is breaking and needs coordinated pull requests in both repositories.
- Swagger UI is available in `dev` and `staging`, and disabled in `prod`.
- Each controller has one `@Tag` named after its module. Each operation has a summary that starts with its requirement ID, for example `FR-HRMS-10-05 Approve a leave request`.
