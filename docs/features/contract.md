# contract: employment contracts

**Owner:** Khemrak Pasey · **SRS:** 3.4 (CON-01 to CON-05) · **Package:** `modules/contract`

## Scope

Contract records, renewal, replacement, ending and expiry reminders. Compensation (CON-02) is stored in `payroll` and linked by `contractId`, because HR may not see salaries.

## Data

| Table | Columns |
| --- | --- |
| `contracts` | `contract_no varchar(20)` unique, `employee_id`, `type`, `start_date`, `end_date` nullable, `original_end_date` nullable, `terms text`, `status`, `previous_contract_id` nullable, `end_reason`, file columns nullable. Non-cancelled date ranges cannot overlap for one employee |

| Enum | Values |
| --- | --- |
| `ContractType` | `PERMANENT`, `FIXED_TERM`, `PROBATION`, `PART_TIME`, `INTERNSHIP` |
| `ContractStatus` | Stored: `CONFIRMED`, `CANCELLED`. Returned, from the dates: `UPCOMING`, `ACTIVE`, `EXPIRED`, `CANCELLED` |

Deriving the status from the dates means it can never be out of date.

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/contracts` | `contract:read:all` | List. Filters: `employeeId`, `departmentId`, `type`, `status`, `endsFrom`, `endsTo`. Sort: `startDate`, `endDate` | CON-01 |
| `POST` | `/contracts` | `contract:write` | Create | CON-01, CON-04 |
| `GET` | `/contracts/{id}` | `contract:read:all` | Detail with previous and next contract | CON-01, CON-03 |
| `PUT` | `/contracts/{id}` | `contract:write` | Correct a contract that has not started | CON-01 |
| `POST` | `/contracts/{id}/renew` | `contract:write` | New contract that follows this one | CON-03 |
| `POST` | `/contracts/{id}/replace` | `contract:write` | End this contract early and start another | CON-03 |
| `POST` | `/contracts/{id}/end` | `contract:write` | End early without a successor | CON-03 |
| `POST` | `/contracts/{id}/cancel` | `contract:write` | Cancel one that has not started; reason required | CON-03 |
| `PUT` | `/contracts/{id}/file` | `contract:write` | Attach the signed copy (multipart) | CON-01 |
| `GET` | `/contracts/{id}/file` | `contract:write` | Download the signed copy | CON-01 |
| `GET` | `/contracts/expiring` | `contract:read:all` | Contracts ending soon, not paged. `withinDays`, default from settings | CON-05 |

## Requests and responses

**`CreateContractRequest`**: `employeeId`*, `type`*, `startDate`*, `endDate`, `terms`

**`UpdateContractRequest`**: the same without `employeeId`, plus `version`*

**`RenewContractRequest`**: `type`*, `startDate`* (after this contract's end date), `endDate`, `terms`

**`ReplaceContractRequest`**: the renew fields plus `reason`*. `startDate` must fall inside the current contract.

**`EndContractRequest`**: `endDate`* (from the start date to the current end date), `reason`*

**`ContractResponse`**: `id`, `contractNo`, `employee`, `type`, `startDate`, `endDate`, `originalEndDate`, `terms`, `status`, `daysUntilEnd`, `previousContractId`, `nextContractId`, `endReason`, `file`, `version`

A payroll officer reads contracts to link compensation but does not receive `terms` or `file`.

## Rules

1. `FIXED_TERM`, `PROBATION` and `INTERNSHIP` need an end date.
2. The end date is on or after the start date; the start date is on or after the hire date.
3. Contracts of one employee never overlap. Both the service and the database check this.
4. A started contract is never edited. It is renewed, replaced or ended.
5. Replacing ends the old contract the day before the new one starts, in one transaction, and keeps the old end date in `originalEndDate`.
6. The reminder job uses the setting `contract.reminder-lead-days` and skips contracts that already have a successor.
7. An expired contract does not deactivate the employee. HR decides.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `CONTRACT_OVERLAP` | Dates clash; the error names the other contract |
| 409 | `CONTRACT_STARTED` | Editing or cancelling a started contract |
| 422 | `END_DATE_REQUIRED` | Rule 1 |
| 422 | `DATE_RANGE_INVALID` | Rule 2 |

## Integration

- **Provides:** `ContractLookup`.
- **Uses:** `EmployeeLookup`, `AppSettings`, `UserAccounts`, `NotificationSender`, `FileStorage`.
- **Notifies:** `CONTRACT_EXPIRING`.
- **Audits:** create, update, renew, replace, end, cancel.

## Acceptance tests

- CON-03: renewing twice leaves three linked contracts, and the first is unchanged.
- CON-04: overlap is refused, including two requests at the same moment; adjacent dates are accepted.
- CON-05: running the job twice on one day sends one reminder.
- A payroll officer cannot see terms or change a contract.
