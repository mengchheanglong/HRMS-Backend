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
- Use the fixed clock. A test must not depend on today's date.
- Extend `support/IntegrationTest`. `accounts.asRole("HR_ADMIN")` signs a request, and `clock` moves time.
- Each integration test creates its own data through `support/` fixtures and does not rely on order.
- All integration tests share one application context and one set of containers to stay fast. A new `@MockitoBean` or property starts another context, so avoid them.
- Names and amounts are fictional.

## 3. Required cases

| Case | Where |
| --- | --- |
| The six access tests in [security.md](security.md#8-tests-every-module-must-have) | Every module |
| Two threads perform the same action; exactly one succeeds | Leave approval, check-in, promotion apply, applicant hire, payroll finalization |
| Decimal and rounding | Payroll: USD and KHR |
| Date boundaries | Contracts, assignments, compensation, leave across a holiday |
| Upload with a false extension, too large, empty | Every upload |
| Migrations run on an empty database | CI, every build |

## 4. Acceptance flows

From SRS section 5. Each needs an automated test or a recorded demonstration.

| # | Flow | Expected | Owner |
| --- | --- | --- | --- |
| A1 | Create and assign an employee, repeat the staff ID, renew a contract, use a deactivated account | Duplicate rejected, contract history kept, access denied | Khemrak Pasey, Hong Thanbrathna |
| A2 | Check in and out, check in twice, leave a day open, correct it, approve overtime | Duplicate rejected, missing checkout flagged, correction audited, overtime approved once | Hong Thanbrathna |
| A3 | Balance 5 days, submit 2, approve | Balance 3. Overlap, insufficient balance and self-approval rejected | Hong Thanbrathna |
| A4 | Base 800, overtime 100, bonus 50, allowance 30, deductions 95 | Gross 980, net 885. Finalized entry cannot be edited; the payslip is private | Long Mengchheang |
| A5 | Publish a vacancy, apply publicly, hire, onboard, complete exit clearance | Exactly one employee; history preserved | Mom Sothireak |
| A6 | Record a degree, enter weights of 90, finalize a review, add an improvement plan | Weights rejected; access restricted | Mom Sothireak, Khemrak Pasey |
| A7 | Receive a payslip notice, submit a document request, try another person's record | Notice has no amount; other record not found | Vy Seoul |
| A8 | Filter and export turnover and training, view payroll totals in two currencies | Totals stay separate; audit events cannot be changed | Mom Sothireak, Hong Thanbrathna |
| A9 | Approve training and add a certificate, apply a transfer twice, link a benefit allowance twice | Transfer applied once; second allowance rejected | Mom Sothireak, Khemrak Pasey, Long Mengchheang |

## 5. Non-functional checks

| Requirement | Check |
| --- | --- |
| NFR-07 | 100 seeded employees, 5 concurrent users for 60 seconds on employee list and search. 95th percentile under 2 seconds. Record the machine used |
| NFR-09 | Restore a backup into an empty environment, sign in, and open an employee and a payslip. Record the date and result |
| NFR-03 | Search test logs for passwords, tokens and salary values |
