# selfservice: portals and HR requests (HRMS12, HRMS13, HRMS14)

**Owner:** Vy Seoul · **Requirements:** FR-HRMS-12-01 to 12-04, 13-01 to 13-04, 14-01 to 14-04 · **Package:** `modules/selfservice`

## Scope

The employee's own profile, the supervisor's team view and decision queue, and HR service requests. The portals reuse the rules of other modules and own no data except HR requests. Leave and attendance corrections are not HR requests.

## Data

| Table | Columns |
| --- | --- |
| `hr_requests` | `external_id` unique (`hrr_...`), `request_key`, unique with `employee_id`, `category`, `subject varchar(160)`, `details varchar(4000)`, `state`, `assigned_to` nullable (user), `takeover_reason`, `response_text varchar(4000)`, `document_id` nullable, `decision_reason varchar(500)`, `review_started_at`, `closed_at` |

| Enum | Values |
| --- | --- |
| `HrRequestCategory` | `CONFIRMATION_LETTER`, `PROFILE_CORRECTION`, `OTHER_HR` |
| `HrRequestState` | `SUBMITTED`, `IN_REVIEW`, `COMPLETED`, `REJECTED`, `WITHDRAWN` |

```mermaid
stateDiagram-v2
  [*] --> SUBMITTED
  SUBMITTED --> IN_REVIEW : one officer takes it
  IN_REVIEW --> COMPLETED : text or document
  IN_REVIEW --> REJECTED : reason
  SUBMITTED --> WITHDRAWN : by the employee
  IN_REVIEW --> WITHDRAWN : by the employee
```

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/me` | Own | Own work profile and private contact, read-only | 12-01 |
| `GET` | `/me/hr-requests` | Own | Own requests. Filter: `state` (repeatable) | 12-03, 14-04 |
| `POST` | `/me/hr-requests` | Own | Submit | 14-01 |
| `POST` | `/me/hr-requests/{id}/withdraw` | Own | Withdraw before a final state | 14-04 |
| `GET` | `/me/hr-requests/{id}/file` | Own | Download the response document | 14-03 |
| `GET` | `/hr-requests` | `hr-request:manage` | HR queue. Filters: `state`, `category`, `departmentId`, `employeeId`. Sort: `createdAt` | 14-02 |
| `GET` | `/hr-requests/{id}` | `hr-request:manage` | Detail | 14-02 |
| `POST` | `/hr-requests/{id}/take` | `hr-request:manage` | Take into review, or take over with a reason | 14-02 |
| `POST` | `/hr-requests/{id}/complete` | `hr-request:manage`, assigned | Complete (multipart) | 14-03 |
| `POST` | `/hr-requests/{id}/reject` | `hr-request:manage`, assigned | Reject; reason required | 14-03 |
| `GET` | `/team` | `team:read` | Current direct reports with today's status, not paged | 13-01 |
| `GET` | `/team/summary` | `team:read` | Attendance and approved leave per person. `from`*, `to`* | 13-04 |
| `GET` | `/decisions` | `team:read` or `leave:decide:all` | Pending leave, cancellations and corrections the caller decides now. Filter: `type` | 13-02 |

A decision itself is made on the endpoint of [leave](leave.md) or [attendance](attendance.md). There is no second approval function (13-03).

## Requests and responses

**`MyProfileResponse`**: `id`, `staffNo`, `fullName`, `workEmail`, `status`, `statusEffectiveFrom`, `department` (`Ref`), `position` (`Ref`), `supervisor` (`Ref`), `privateContact`

**`CreateHrRequest`**: `requestKey`* (UUID, created once per form), `category`*, `subject`* (up to 160), `details`* (up to 4,000)

**`TakeHrRequest`**: `reason` (required for a takeover)

**`CompleteHrRequest`** (part `data`: `responseText`; optional part `file`). At least one of the two

**`HrRequestResponse`**: `id`, `employee` (`EmployeeSummary`), `category`, `subject`, `details`, `state`, `assignedTo` (`Ref`, a user; null for the requester), `responseText`, `file` (`FileInfo`), `decisionReason`, `createdAt`, `reviewStartedAt`, `closedAt`

**`TeamMemberResponse`**: `employee`, `status`, `today` (`DayStatus` and `flags[]`)

**`TeamSummaryResponse`**: `employee`, `scheduledDays`, `daysByStatus`, `lateDays`, `workMinutes`, `leave[]` (`startDate`, `endDate`, `quantity`, `leaveType` or null)

**`PendingDecision`**: `type` (`LEAVE`, `LEAVE_CANCELLATION`, `ATTENDANCE_CORRECTION`), `id`, `employee`, `from`, `to`, `submittedAt`, `routedTo`, `routeReason`

## Rules

1. `/me` never mentions the internal note, a contract or a hidden document, not even as restricted.
2. An employee who is not `ACTIVE` is refused everywhere. All records stay, and access returns with the status, without repair.
3. The team comes from current reporting lines, not from the unit. It never holds private fields, contracts, documents, balances or HR requests.
4. `/decisions` asks every `DecisionSource`. Items of the caller never appear. HR requests are not in it.
5. The same `requestKey` returns the existing request and creates nothing.
6. One officer is assigned while a request is in review. Two officers who take it at once: one wins, the other gets `REQUEST_ALREADY_TAKEN` with the name.
7. The requester sees the state, never the officer or a remark. The supervisor and other employees see nothing.
8. An officer cannot take, complete or reject their own request.
9. A response is shown with "Synthetic demonstration, not an official letter". The document is stored with category `HR_RESPONSE`, visible to that employee only.
10. Completing a `PROFILE_CORRECTION` changes no employee data.
11. Withdrawal and completion at the same moment leave one result. Final states are not reopened.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `REQUEST_ALREADY_TAKEN` | Rule 6 |
| 409 | `NOT_ASSIGNED` | The caller is not the assigned officer |
| 422 | `RESPONSE_REQUIRED` | Neither text nor file |
| 422 | `TAKEOVER_REASON_REQUIRED` | Taking over without a reason |

## Integration

- **Uses:** `EmployeeLookup`, `EmploymentLookup`, `ReportingLines`, `AttendanceDays`, `ApprovedLeave`, `DocumentStore`, every `DecisionSource`, `NotificationSender`.
- **Provides:** an `AttentionSource` for open HR requests.
- **Notifies:** `HR_REQUEST_IN_REVIEW`, `HR_REQUEST_DECIDED`.
- **Audits:** submit, take, takeover, complete, reject, withdraw.

## Acceptance tests

- FR-HRMS-12-01: the raw profile holds no internal note, contract or document field.
- FR-HRMS-12-04: after a separation the next page, file and action are refused; after a return, access works again.
- FR-HRMS-13-01: a person in the same unit but with another supervisor is not listed.
- FR-HRMS-13-03: a request withdrawn while the page was open cannot be approved.
- FR-HRMS-14-02: an officer cannot take their own request; two officers at once: one succeeds.
- FR-HRMS-14-03: completing a profile correction leaves the name and revision unchanged.
