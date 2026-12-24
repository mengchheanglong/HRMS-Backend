# benefit: benefit types and enrollment

**Owner:** Long Mengchheang · **SRS:** 3.13 (BEN-01 to BEN-04) · **Package:** `modules/benefit`

> **Extra, kept from the first scope** (HRMS18, later phase). The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`). Its links to salary are on hold together with [payroll](payroll.md).

## Scope

Benefit types, eligibility, effective-dated enrollment, insurance reference details and history. There is no insurer integration. Allowance amounts are entered in `payroll` and linked to an enrollment.

## Data

| Table | Columns |
| --- | --- |
| `benefit_types` | `code` unique, `name`, `category`, `description`, `eligible_employment_types varchar[]` (empty means all), `min_service_months int`, `active bool` |
| `benefit_enrollments` | `employee_id`, `benefit_type_id`, `effective_from`, `effective_to`, `provider_name`, `policy_reference`, `notes`, `eligibility_override_reason` nullable, `end_reason`, `previous_enrollment_id` nullable, `cancelled_at`. Non-cancelled date ranges cannot overlap for one employee and type |

| Enum | Values |
| --- | --- |
| `BenefitCategory` | `INSURANCE`, `ALLOWANCE`, `OTHER` |
| `EnrollmentStatus` | From the dates: `UPCOMING`, `ACTIVE`, `ENDED`, `CANCELLED` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/benefit-types` | `benefit:read` | List, not paged. Filter: `active` | BEN-01 |
| `POST` | `/benefit-types` | `benefit:manage` | Create | BEN-01 |
| `PUT` | `/benefit-types/{id}` | `benefit:manage` | Update or deactivate | BEN-01 |
| `GET` | `/benefit-types/{id}/eligible-employees` | `benefit:read` | Eligible employees and whether they are enrolled | BEN-04 |
| `GET` | `/benefit-enrollments` | `benefit:read` | List. Filters: `employeeId`, `departmentId`, `benefitTypeId`, `category`, `status`. Sort: `employeeName`, `effectiveFrom` | BEN-02, BEN-04 |
| `POST` | `/benefit-enrollments` | `benefit:manage` | Enroll an employee | BEN-02, BEN-03 |
| `GET` | `/benefit-enrollments/{id}` | `benefit:read` | Detail | BEN-02 |
| `POST` | `/benefit-enrollments/{id}/revise` | `benefit:manage` | Change details from a date, keeping the old record | BEN-02 |
| `POST` | `/benefit-enrollments/{id}/end` | `benefit:manage` | End on a date; reason required | BEN-02 |
| `POST` | `/benefit-enrollments/{id}/cancel` | `benefit:manage` | Cancel one that has not started; reason required | BEN-02 |
| `GET` | `/me/benefits` | Own | Own current and past benefits, not paged | BEN-03 |

## Requests and responses

**`BenefitTypeRequest`**: `code`*, `name`*, `category`*, `description`, `eligibleEmploymentTypes[]`, `minServiceMonths`* (0 or more); `active`* and `version`* on update

**`CreateEnrollmentRequest`**: `employeeId`*, `benefitTypeId`*, `effectiveFrom`*, `effectiveTo`, `providerName` (required for `INSURANCE`), `policyReference`, `notes`, `eligibilityOverrideReason`

**`ReviseEnrollmentRequest`**: `effectiveFrom`*, `effectiveTo`, `providerName`, `policyReference`, `notes`

**`EndEnrollmentRequest`**: `effectiveTo`*, `reason`*

**`EnrollmentResponse`**: `id`, `employee`, `benefitType` (`id`, `name`, `category`), `effectiveFrom`, `effectiveTo`, `status`, `providerName`, `policyReference`, `notes`, `eligibilityOverrideReason`, `endReason`, `version`

**`MyBenefitResponse`**: the same without `notes` and `eligibilityOverrideReason`

## Rules

1. Eligibility is checked on `effectiveFrom`. HR may enroll an ineligible employee only with a reason.
2. An employee cannot have two overlapping enrollments of one type.
3. Revising ends the old enrollment the day before and creates a linked new one, in one transaction.
4. Ending an enrollment does not end a linked payroll allowance. The response returns `linkedAllowanceNotice: true` for `ALLOWANCE` types, so HR can tell the payroll officer. HR never sees the amount.
5. Enrollments are never deleted.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 409 | `ENROLLMENT_OVERLAP` | Rule 2 |
| 409 | `ENROLLMENT_STARTED` | Cancelling a started enrollment |
| 422 | `NOT_ELIGIBLE` | Rule 1 without a reason |
| 422 | `PROVIDER_REQUIRED` | Insurance without a provider |

## Integration

- **Provides:** `BenefitEnrollmentLookup`.
- **Uses:** `EmployeeLookup`, `OrganizationLookup`.
- **Audits:** type changes, enroll, revise, end, cancel.

## Acceptance tests

- BEN-01: an employee with 2 months of service is not eligible for a type that needs 3.
- BEN-02: revising keeps both records with adjacent dates.
- BEN-03: an employee sees only their own benefits, without HR notes.
- BEN-04: one enrollment cannot fund two payroll allowances at the same time.
