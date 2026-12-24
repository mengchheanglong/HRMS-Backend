# Testing

## 1. Levels

| Level | Tools | Covers |
| --- | --- | --- |
| Unit | JUnit 5, Mockito | Rules and calculations in services. Other modules' interfaces are mocked |
| Integration | Spring Boot Test, Testcontainers (PostgreSQL) | HTTP to database, security, constraints, transactions |
| End to end | Playwright, in HRMS-Frontend | The acceptance flows in section 4 |

Do not use H2. The schema relies on PostgreSQL features. Repository tests that only repeat Spring Data behaviour are not needed.

## 2. Conventions

- Unit tests end in `Test`; integration tests end in `IT` and run in `./mvnw verify`.
- Start `@DisplayName` with the requirement ID.
- Use the fixed clock. The fixture time is `2026-12-23T03:00:00Z`, Wednesday 10:00 in Phnom Penh. A test must not depend on today's date.
- Extend `support/IntegrationTest`. `accounts.asRole("HR_OFFICER")` signs a request, and `clock` moves time.
- Each integration test creates its own data through `support/` fixtures and does not rely on order.
- All integration tests share one application context and one set of containers to stay fast. A new `@MockitoBean` or property starts another context, so avoid them.
- Names and amounts are fictional.

## 3. Required cases

| Case | Where |
| --- | --- |
| The access tests in [security.md](security.md#9-tests-every-module-must-have) | Every module |
| Two threads do the same thing; one effect | Check-in, leave submit, approve and cancel, correction decision, taking an HR request, unit moves |
| A forced failure in the middle leaves nothing | Registration, status change, leave approval and cancellation, file upload |
| Raw responses compared per role | Employee profile, confidential leave, documents, contracts, reports |
| Decimals and time | Leave quantity and window; work minutes; dates in another browser time zone |
| Upload with a false extension, too large, empty, path in the name | `document` |
| Migrations run on an empty database | CI, every build |

Automated tests of leave approval and cancellation, of access, and of the service API are mandatory.

## 4. Fixtures

| Fixture | Holds |
| --- | --- |
| BASE | The shared records of the contract: two units, two employees, one window. Do not load others when a test counts BASE records |
| LF-HRMS-01 | HR accounts with all three add-on roles, and with none |
| LF-HRMS-02 | An HR officer who is also an employee, for the own-record rule |
| LF-HRMS-03 | A second team, one separated and one inactive employee |
| LF-HRMS-04 | Schedules, leave types, opening balances, reporting line |
| LF-HRMS-05 | Valid and broken files |
| LF-HRMS-06 | Ten weekdays of attendance for the report |
| LF-HRMS-07 | A contract that ends in 45 days and a probation that ends in 20 |

The IDs and values are in the specification, section 9.1. Performance uses a separate seed: 30 employees, three months of attendance, a year of leave.

## 5. Acceptance flows

| # | Flow | Passes when | Owner |
| --- | --- | --- | --- |
| E2E-01 | Unit and position, new employee, appointment, supervisor, contract and file, schedule, attendance and correction, leave approval, HR request, reports | Each step uses records of the step before. The employee is in both published lists. One debit and one window | Khemrak Pasey, Mom Sothireak, Hong Thanbrathna |
| E2E-02 | Cancel that leave, with a read by the AMS caller before and after | Balance restored once; same window, `CANCELLED`, higher revision; no type or reason anywhere | Hong Thanbrathna, Long Mengchheang |
| E2E-03 | Separate an employee while a request, an open page and future leave exist | Both lists agree; access ends at once; items move; history stays | Khemrak Pasey, Vy Seoul |
| E2E-04 | Clean setup, seed, short run of 01 and 02, restart, restore of data and files | Someone else can do it from the documents | Mom Sothireak, Long Mengchheang |

Contract tests against the service API: CT-02, 03, 08, 09 and 11 to 18. Long Mengchheang owns them.

Each extra keeps the acceptance tests of its feature file.

## 6. Quality checks

| Requirement | Check |
| --- | --- |
| NFR-02, NFR-03 | 10 sessions with mixed roles on the performance seed. 95th percentile under 2 seconds. Record the machine, warm-up and sample size |
| NFR-10 | Restore a backup of data and files into an empty environment. Record the date and result |
| NFR-06 | Search test logs for passwords, tokens and restricted values |
