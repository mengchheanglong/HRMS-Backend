# leave: calendar and other extras

**Owner:** Hong Thanbrathna · **SRS v0.4:** LV-02, LV-07 · **Package:** `modules/leave`

> **Extra, kept from the first scope.** The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`).

## Scope

A calendar of who is away, one action that records the yearly entitlement for many employees, and an attachment on a request.

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/leave-calendar` | `leave:read:all` or `:department` | Pending and approved leave, not paged. `from`*, `to`* (up to 62 days), `departmentId` | LV-07 |
| `POST` | `/leave-ledger/openings/bulk` | `leave-balance:adjust` | Record the opening of a year for every active employee who has none. Replaces `/leave-balances/grant` | LV-02 |
| `GET` | `/leave-requests/{id}/attachment` | `leave:read:all`, approver or own | Download the attachment | LV-02 |

## Requests and responses

**`LeaveCalendarItem`**: `requestId`, `employee`, `startDate`, `endDate`, `dayPart`, `status`. It has no leave type or reason.

**`BulkOpeningRequest`**: `leaveTypeId`*, `year`*, `quantity`*, `reason`*. The answer counts `created` and `skipped`.

## Rules

1. The calendar never shows a leave type or a reason. Confidential leave appears only as "away".
2. The bulk action writes one normal `OPENING` entry per employee. Running it again creates nothing new.
3. **Attachments are on hold.** A leave document can hold health data, which the specification forbids in the required version. The endpoint stays reserved until the team decides who may open such a file.

## Acceptance tests

- LV-07: a supervisor's calendar shows no reasons and nobody outside the current team.
- The bulk action run twice gives one opening per employee.
