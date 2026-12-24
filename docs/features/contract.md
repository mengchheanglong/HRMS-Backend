# contract: contract metadata (HRMS04)

**Owner:** Mom Sothireak · **Requirements:** FR-HRMS-04-01 to 04-04 · **Package:** `modules/contract`

## Scope

That a contract exists, for which period, and what happens next. HRMS does not write contracts, judge them, sign them or hold salary terms.

## Data

| Table | Columns |
| --- | --- |
| `contracts` | `employee_id`, `appointment_id`, `contract_type` (demonstration label), `start_date`, `end_date` nullable, `state`, `renewal_status`, `previous_contract_id` nullable and unique, `document_id` nullable, `end_reason`. Exclusion constraint: `CURRENT` contracts of one employee do not overlap |

| Enum | Values |
| --- | --- |
| `ContractState` | `DRAFT`, `CURRENT`, `SUPERSEDED`, `ENDED`, `DISCARDED` |
| `RenewalStatus` | `NOT_STARTED`, `IN_REVIEW`, `RENEWED`, `NOT_RENEWED` |

"Expired" is calculated from the end date. It is not a state.

## API

Every endpoint needs `contract:manage`. The file also needs `document:restricted`.

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/contracts` | `contract:manage` | List. Filters: `employeeId`, `state`, `renewalStatus`, `endsBefore`. Sort: `endDate`, `startDate` | 04-01 |
| `POST` | `/contracts` | `contract:manage` | Record a draft, or a successor with `previousContractId` | 04-01, 04-03 |
| `GET` | `/contracts/{id}` | `contract:manage` | Detail with the chain | 04-01 |
| `PUT` | `/contracts/{id}` | `contract:manage` | Change a draft, or correct a current one with a reason | 04-01, 04-03 |
| `POST` | `/contracts/{id}/confirm` | `contract:manage` | Make it current; a predecessor becomes `SUPERSEDED` | 04-01, 04-03 |
| `POST` | `/contracts/{id}/discard` | `contract:manage` | Discard a draft | 04-01 |
| `PUT` | `/contracts/{id}/renewal-status` | `contract:manage` | Set `IN_REVIEW` or `NOT_RENEWED` | 04-03 |
| `POST` | `/contracts/{id}/end` | `contract:manage` | End it; reason required | 04-03 |
| `POST` | `/contracts/{id}/file` | `contract:manage` and `document:restricted` | Attach the file (multipart) | 04-02 |
| `GET` | `/contracts/{id}/file` | `contract:manage` and `document:restricted` | Download; audited | 04-02 |
| `GET` | `/contracts/expiring` | `contract:manage` | Current contracts that expire within the reminder period or have expired, not paged | 04-04 |

## Requests and responses

**`ContractRequest`**: `employeeId`*, `appointmentId`*, `contractType`* (1-40), `startDate`*, `endDate` (empty means open-ended), `previousContractId`, `correctionReason`; `version`* on update

**`ContractResponse`**: `id`, `employee`, `appointment` (`Ref`), `contractType`, `startDate`, `endDate`, `state`, `renewalStatus`, `expired`, `daysLeft`, `previousContractId`, `nextContractId`, `filePresent`, `file` (`FileInfo`; null without `document:restricted`), `version`

**`EndContractRequest`**: `endedOn`*, `reason`* · **`RenewalStatusRequest`**: `renewalStatus`*, `version`*

## Rules

1. The appointment belongs to the same employee, and the start is before the end.
2. An HR officer without `contract:manage` gets `403` for every path here and cannot learn whether a contract exists. The same holds for the employee and the supervisor.
3. The file is stored through `document` with category `CONTRACT` and class `RESTRICTED`, for the same employee. With `contract:manage` only, the officer sees `filePresent` and no name or link.
4. A successor starts after its predecessor ends, and a contract has at most one successor. Confirming it sets the predecessor to `SUPERSEDED` and `RENEWED`. The old file does not change.
5. Correcting a confirmed contract needs a reason and keeps the earlier values in the audit history.
6. Expiry changes no status, appointment, access or balance.
7. The expiring list is calculated when it is opened. Open-ended contracts are not in it. Other officers see neither the list nor its count.
8. There is no field for salary, allowance, tax or signature.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `CONTRACT_OVERLAP` | Overlaps a current contract |
| 409 | `SUCCESSOR_EXISTS` | Rule 4 |
| 422 | `APPOINTMENT_MISMATCH` | Rule 1 |

## Integration

- **Provides:** an `AttentionSource` for expiry, visible only with `contract:manage`.
- **Uses:** `EmployeeLookup`, `EmploymentLookup`, `DocumentStore`, `AppSettings`.
- **Audits:** every change, with field names only, and every opening of a file.

## Acceptance tests

- FR-HRMS-04-01: an officer without the permission, the supervisor and the employee are refused without learning whether a contract exists.
- FR-HRMS-04-02: an officer with the contract permission only sees the metadata; the file address is refused and audited.
- FR-HRMS-04-03: confirming a successor leaves the employee's status and revision unchanged.
- FR-HRMS-04-04: with a 60-day period, a contract that ends in 45 days shows 45 days left; 50 days later it is expired and the employee is still `ACTIVE`.
