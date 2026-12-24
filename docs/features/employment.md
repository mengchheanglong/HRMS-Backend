# employment: appointments and employment status (HRMS03)

**Owner:** Khemrak Pasey · **Requirements:** FR-HRMS-03-01 to 03-05 · **Package:** `modules/employment` (new)

## Scope

In which position and unit a person works, and which employment status applies. People decide both. No date, absence, leave or contract changes them.

## Data

| Table | Columns |
| --- | --- |
| `appointments` | `employee_id`, `appointment_type` (`FULL_TIME`, `PART_TIME`, `TEMPORARY`), `department_id` nullable, `position_id`, `start_date`, `end_date` nullable, `probation_end_date` nullable, `state`, `reason`, `promotion_request_id` nullable and unique (extra: [promotion](promotion.md)). Partial unique index: one `CURRENT` per employee |
| `employment_status_history` | `employee_id`, `from_status` nullable, `to_status`, `effective_date`, `reason`, `employee_revision`. Append-only. Unique by employee and revision |

| Enum | Values |
| --- | --- |
| `AppointmentState` | `PLANNED`, `CURRENT`, `ENDED`, `CANCELLED` |

```mermaid
stateDiagram-v2
  [*] --> ACTIVE : first appointment applied
  ACTIVE --> INACTIVE : reason
  INACTIVE --> ACTIVE : current appointment exists
  ACTIVE --> SEPARATED : reason, appointment ends
  INACTIVE --> SEPARATED : reason, appointment ends
  SEPARATED --> ACTIVE : same person returns with a new appointment
```

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/appointments` | `employment:write` | List. Filters: `employeeId`, `departmentId`, `positionId`, `state`. Sort: `startDate` | 03-01 |
| `POST` | `/appointments` | `employment:write` | Record an appointment as `PLANNED` | 03-01 |
| `PUT` | `/appointments/{id}` | `employment:write` | Change a planned one, or correct a current one with a reason | 03-01 |
| `POST` | `/appointments/{id}/cancel` | `employment:write` | Cancel a planned one | 03-01 |
| `POST` | `/appointments/{id}/apply` | `employment:write` | Make it current: registers a draft, or replaces the current one | 03-02, 03-03 |
| `GET` | `/employees/{id}/status-changes/preview` | `employment:write` | Consequences of a new status. Parameter: `status`* | 03-04, 03-05 |
| `POST` | `/employees/{id}/status-changes` | `employment:write` | Apply a new status | 03-04 |
| `GET` | `/employees/{id}/open-matters` | `employment:write` | What still needs a decision for this person | 03-05 |

## Requests and responses

**`AppointmentRequest`**: `employeeId`*, `appointmentType`*, `positionId`*, `departmentId`, `startDate`*, `endDate`, `probationEndDate`, `reason`; `version`* on update

**`AppointmentResponse`**: `id`, `employee`, `appointmentType`, `position` (`Ref`), `department` (`Ref`), `startDate`, `endDate`, `probationEndDate`, `state`, `reason`, `version`

**`StatusChangeRequest`**: `status`*, `effectiveDate`* (not in the future, not before the previous one), `reason`*, `appointmentId` (required for a return from `SEPARATED`), `version`*

**`StatusChangePreview`**: `from`, `to`, `accessEnds` (bool), `openMatters[]` (`AttentionItem`)

## Rules

1. The end and probation dates are not before the start. Position and unit must be active.
2. A planned appointment changes nothing in the profile or in the published lists.
3. An appointment can be applied on or after its start date only.
4. Applying the first appointment registers the draft: record state, appointment, status `ACTIVE` with the start date, revision 1 and history are saved together.
5. Applying a later one ends the current one on the day before. Its start must be after the start of the current one. The employee's revision rises once if a published value changed.
6. An appointment ends only through a successor or a separation, so an `ACTIVE` employee always has one.
7. Only the transitions in the diagram are allowed. A separation planned for later is kept as the appointment's end date and shows as a reminder; HR applies it on or after that date.
8. A separation ends the current appointment in the same transaction. The employee keeps the last unit and title for the published lists.
9. The confirmation shows the consequences: access to HRMS ends, pending items, future approved leave, direct reports.
10. Nothing is decided automatically. Pending items stay pending and cannot be approved while the employee is not `ACTIVE`; future approved leave stays until HR cancels it.
11. HR officers cannot change their own appointment or status.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `APPOINTMENT_NOT_DUE` | Rule 3 |
| 409 | `INVALID_STATE` | A second current appointment, or a transition that is not allowed |
| 422 | `EFFECTIVE_DATE_INVALID` | In the future, or before the previous status date |
| 422 | `APPOINTMENT_REQUIRED` | Return without a new appointment |

## Integration

- **Provides:** `EmploymentLookup`, and an `AttentionSource` for probation and appointment dates.
- **Uses:** `EmployeeLookup`, `EmployeePublication`, `OrganizationLookup`, every `AttentionSource`.
- **Audits:** appointments, registration, status changes.

## Acceptance tests

- FR-HRMS-03-02: a draft whose appointment starts tomorrow cannot be registered today; tomorrow both published lists show it with revision 1.
- FR-HRMS-03-03: moving to another unit gives revision 2, an unchanged status date, two appointments and one `CURRENT`.
- FR-HRMS-03-03: a forced failure leaves the old appointment `CURRENT`.
- FR-HRMS-03-04: a separation dated today shows `SEPARATED` and revision 2 in both lists; one dated next month is refused.
- FR-HRMS-03-05: expired contract, probation and missing attendance leave the status and revision unchanged.
