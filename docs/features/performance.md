# performance: reviews and improvement plans

**Owner:** Mom Sothireak · **SRS:** 3.10 (PERF-01 to PERF-06) · **Package:** `modules/performance`

> **Extra, kept from the first scope** (HRMS15, optional). The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`).

## Data

| Table | Columns |
| --- | --- |
| `review_cycles` | `name`, `period_start`, `period_end`, `self_due_date`, `manager_due_date`, `scoring_mode`, `status` |
| `review_cycle_criteria` | `review_cycle_id`, `position`, `name`, `description`, `weight` nullable |
| `reviews` | `review_cycle_id`, `employee_id`, `reviewer_employee_id`, `status`, `self_submitted_at`, `self_comment`, `manager_submitted_at`, `manager_comment`, `final_score numeric(4,2)` nullable, `finalized_by`, `finalized_at`. Unique by cycle and employee |
| `review_criteria` | `review_id`, `position`, `name`, `description`, `target`, `weight` nullable |
| `review_scores` | `review_criterion_id`, `rater` (`SELF`, `MANAGER`), `score int` (1-5), `comment`. Unique by criterion and rater |
| `improvement_plans` | `employee_id`, `supervisor_employee_id`, `review_id` nullable, `title`, `start_date`, `due_date`, `status`, `outcome` |
| `improvement_objectives` | `improvement_plan_id`, `position`, `objective`, `due_date`, `progress_percent int` (0-100), `status`, `note` |

| Enum | Values |
| --- | --- |
| `ScoringMode` | `WEIGHTED`, `UNWEIGHTED` |
| `CycleStatus` | `DRAFT`, `OPEN`, `CLOSED` |
| `ReviewStatus` | `IN_PROGRESS`, `FINALIZED` |
| `PlanStatus` | `ACTIVE`, `COMPLETED`, `CANCELLED` |
| `ObjectiveStatus` | `OPEN`, `ACHIEVED`, `NOT_ACHIEVED` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/review-cycles` | `performance:manage` or `:review:department` | List. Filter: `status`. Sort: `periodStart` | PERF-01 |
| `POST` | `/review-cycles` | `performance:manage` | Create a draft with criteria | PERF-01 |
| `GET` | `/review-cycles/{id}` | `performance:manage` or `:review:department` | Detail with progress | PERF-01 |
| `PUT` | `/review-cycles/{id}` | `performance:manage` | Update a draft. When open, due dates only | PERF-01 |
| `POST` | `/review-cycles/{id}/participants` | `performance:manage` | Add employees and reviewers | PERF-01 |
| `POST` | `/review-cycles/{id}/open` | `performance:manage` | Open for submissions | PERF-01 |
| `POST` | `/review-cycles/{id}/close` | `performance:manage` | Close | PERF-01 |
| `GET` | `/reviews` | `performance:manage` or `:review:department` | List. Filters: `cycleId`, `departmentId`, `employeeId`, `status`, `assignedToMe`. Sort: `employeeName`, `finalScore` | PERF-05 |
| `GET` | `/reviews/{id}` | `performance:manage` or reviewer | Detail | PERF-05 |
| `PUT` | `/reviews/{id}/criteria` | `performance:manage` or reviewer | Set KPIs and weights for this employee | PERF-02 |
| `PUT` | `/reviews/{id}/reviewer` | `performance:manage` | Change the reviewer | PERF-01 |
| `PUT` | `/reviews/{id}/manager-evaluation` | Reviewer | Save or submit scores and comments | PERF-03 |
| `POST` | `/reviews/{id}/finalize` | `performance:manage` or reviewer | Calculate and lock | PERF-04 |
| `GET` | `/me/reviews` | Own | Own reviews, not paged | PERF-04, SELF-04 |
| `GET` | `/me/reviews/{id}` | Own | Own review; manager part only after finalization | PERF-04 |
| `PUT` | `/me/reviews/{id}/self-evaluation` | Own | Save or submit a self-evaluation | PERF-03 |
| `GET` | `/improvement-plans` | `performance:manage` or `:review:department` | List. Filters: `employeeId`, `status`, `departmentId`. Sort: `dueDate` | PERF-06 |
| `POST` | `/improvement-plans` | `performance:manage` or `:review:department` | Create | PERF-06 |
| `GET` | `/improvement-plans/{id}` | `performance:manage` or supervisor | Detail | PERF-06 |
| `PUT` | `/improvement-plans/{id}` | `performance:manage` or supervisor | Update details and objectives | PERF-06 |
| `POST` | `/improvement-plans/{id}/close` | `performance:manage` or supervisor | Complete or cancel | PERF-06 |
| `GET` | `/me/improvement-plans` | Own | Own plans, not paged | PERF-06 |

## Requests and responses

**`ReviewCycleRequest`**: `name`*, `periodStart`*, `periodEnd`*, `selfDueDate`*, `managerDueDate`* (on or after the self due date), `scoringMode`*, `criteria`* (1-20: `name`*, `description`, `weight`); `version`* on update

**`AddCycleParticipantsRequest`**: `participants`* (`employeeId`*, `reviewerEmployeeId`; empty uses the approver)

**`ReviewCriteriaRequest`**: `criteria`* (`name`*, `description`, `target`, `weight`), `version`*

**`EvaluationRequest`** (self and manager): `submit`* (false saves a draft), `comment`, `scores`* (`criterionId`*, `score`* 1-5, `comment`)

**`ReviewResponse`**: `id`, `cycle` (`Ref`), `employee`, `reviewer` (`Ref`), `status`, `criteria[]` (`id`, `name`, `description`, `target`, `weight`, `self`, `manager`), `selfSubmittedAt`, `selfComment`, `managerSubmittedAt`, `managerComment`, `finalScore`, `finalizedAt`, `version`

**`ImprovementPlanRequest`**: `employeeId`*, `supervisorEmployeeId`*, `reviewId`, `title`*, `startDate`*, `dueDate`*, `objectives`* (1-20: `objective`*, `dueDate`*, `progressPercent`, `status`, `note`); `version`* on update

**`ClosePlanRequest`**: `status`* (`COMPLETED`, `CANCELLED`), `outcome`*

## Rules

1. With `WEIGHTED`, weights must total exactly `100.00`. With `UNWEIGHTED`, weights must be empty. This is checked when criteria are saved and when the cycle opens.
2. Adding a participant copies the cycle's criteria to the review. KPIs can be changed until the first submission.
3. Nobody reviews themselves. An employee without an approver needs an explicit reviewer.
4. Evaluations can be saved while the cycle is `OPEN`. After a due date the relevant part is locked; HR can move the date.
5. Submitting needs a score for every criterion. A submitted part cannot be changed.
6. The manager sees self scores only after the employee submits. The employee sees manager scores only after finalization.
7. Finalizing needs the manager's submission. A missing self-evaluation is allowed only after its due date.
8. Weighted score = sum of `score × weight ÷ 100`, rounded `HALF_UP` to 2 decimals. `UNWEIGHTED` cycles have no final score.
9. A finalized review never changes, even when the reviewer or department changes.
10. A manager sees reviews and plans where they are the reviewer or supervisor. Changing department does not reveal earlier reviews to the new manager.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `CYCLE_NOT_OPEN` | |
| 409 | `EVALUATION_SUBMITTED` | Changing a submitted part |
| 409 | `EVALUATION_WINDOW_CLOSED` | Past the due date |
| 409 | `REVIEW_FINALIZED` | |
| 409 | `EVALUATION_INCOMPLETE` | Finalizing too early |
| 422 | `WEIGHTS_NOT_100` | Rule 1 |
| 422 | `SCORES_MISSING` | Rule 5 |
| 422 | `REVIEWER_REQUIRED` | Rule 3 |

## Integration

- **Uses:** `EmployeeLookup`, `OrganizationLookup`, `ApproverResolver`, `UserAccounts`, `AppSettings`, `NotificationSender`.
- **Provides:** nothing.
- **Notifies:** `REVIEW_OPEN`, `REVIEW_DUE`, `REVIEW_FINALIZED`, without scores.
- **Audits:** criteria changes, finalize, reviewer change, plan create and close.

## Acceptance tests

- PERF-02: weights of 90 or 100.01 are refused; 33.33, 33.33 and 33.34 are accepted.
- PERF-04: scores 4, 3 and 5 with weights 50, 30 and 20 give 3.90.
- PERF-05: another manager gets `404`; the employee cannot see manager comments early.
- PERF-06: only HR, the supervisor and the employee can read a plan.
