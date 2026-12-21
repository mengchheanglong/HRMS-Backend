# Decisions, assumptions and open questions

Add new entries at the end of a table. Do not rewrite old ones; mark them as replaced.

## Decisions

| # | Decision | Reason |
| --- | --- | --- |
| D1 | Angular, Spring Boot and PostgreSQL replace the Next.js and NestJS suggestion in SRS 2.2 | The team agreed a new stack. SRS 2.2 calls its own stack a suggestion. The SRS should be updated |
| D2 | Two repositories, no monorepo | Team decision |
| D3 | Modular monolith | 12 weeks and five people do not justify distributed services |
| D4 | Contract-first: feature files define the API before the code | Lets backend and frontend work in parallel |
| D5 | The API contract lives only in HRMS-Backend | Two copies would drift |
| D6 | `api/` and `mapper/` folders added to each backend module | Makes boundaries visible and gives MapStruct a place |
| D7 | Session and permissions are checked in the database on every request | AUTH-05 requires immediate denial. A JWT alone cannot do that |
| D8 | Files stream through the API instead of presigned URLs | NFR-08 requires authorization before download |
| D9 | Money is a string in JSON | JavaScript numbers are floating point; NFR-05 requires decimal arithmetic |
| D10 | Timestamped migration names | Two people cannot pick the same version |
| D11 | `report` reads other modules' tables through its own views | Avoids adding report methods to 13 modules. A breaking column change fails in CI |
| D12 | The payroll total permission is an add-on role, `PAYROLL_REPORT_VIEWER` | SRS 2.1 requires a separate permission while the role matrix stays predefined |
| D13 | The audit log does not store salary amounts | System administrators read the audit log but must not see payroll |
| D14 | HR applies a promotion with an explicit action on or after the effective date | PROM-03 says HR shall apply it. A reminder is sent when it is due |

## Assumptions

KIT has not confirmed its HR policies. These defaults are configurable or easy to change.

| # | Assumption | Where |
| --- | --- | --- |
| A1 | Leave year is the calendar year; unused leave does not carry over automatically | leave |
| A2 | A half-day counts as 0.5 of a scheduled workday, whatever its hours | leave, payroll |
| A3 | A manager's scope covers only departments they are assigned to, not child departments | security |
| A4 | Unpaid absence is reported but not deducted automatically. The payroll officer adds a deduction if needed | payroll |
| A5 | Overtime is paid at one configured hourly rate per employee | payroll |
| A6 | Joining or leaving mid-month is flagged for manual adjustment, not prorated automatically | payroll |
| A7 | An employee is paid in one currency per period, USD or KHR | payroll |
| A8 | A payslip becomes visible when the run is finalized, not when it is paid | payroll |
| A9 | Scheduled working days for prorating exclude holidays, so a full month of unpaid leave deducts exactly the base salary | payroll |
| A10 | The departure date is the last working day, and access ends at 23:55 that day | lifecycle |

## Open questions

| # | Question | Owner | Needed by |
| --- | --- | --- | --- |
| Q1 | **Which object storage image do we run?** On 21 December 2026 the official MinIO server repository was archived, and neither `minio/minio` on Docker Hub nor the tested `quay.io` tags could be pulled. The community build `pgsty/minio` was available and uses the same API. Proposal: pin a `pgsty/minio` release. The code uses only the S3 API, so the server can be replaced later | Long Mengchheang | Foundation |
| Q2 | May this repository stay public? It names team members and describes the security design | Team | Now |
| Q3 | Who approves the payroll officer's own compensation and payroll entry? The SRS does not say | Long Mengchheang | Payroll start |
| Q4 | What entitlement values and holidays should the demo use? | Hong Thanbrathna | Week 3 |
| Q5 | Do payslips need Khmer names? PDFBox does not shape complex scripts fully, so this needs an early trial | Long Mengchheang | Week 6 |
| Q6 | How long are rejected applicants' CVs kept? | Mom Sothireak | Week 6 |
| Q7 | Which domain and VPS will host the demo? | Long Mengchheang | Week 10 |
