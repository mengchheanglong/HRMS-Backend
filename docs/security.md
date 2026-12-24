# Security and permissions

Reviewer for every change: Hong Thanbrathna. Code for authorization, files, the leave ledger and the published lists also needs a second reviewer; see [module-ownership.md](module-ownership.md#6-shared-files).

## 1. Authentication

| Item | Rule |
| --- | --- |
| Password hashing | Spring Security `DelegatingPasswordEncoder` with bcrypt, strength 12 |
| Password policy | 12 to 64 characters, at most 72 bytes in UTF-8 (the bcrypt limit), not equal to the username or email |
| Access token | Signed JWT, 15 minutes. Claims: `sub`, `sid`, `iat`, `exp`, `iss`. No roles or personal data |
| Refresh token | Random 256-bit value, rotated on every use. Only its SHA-256 hash is stored |
| Inactivity | A session ends 30 minutes after the last activity (POL-HRMS-23). Refreshing the token and polling the unread count are not activity |
| Refresh cookie | `hrms_refresh`; `HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/api/v1/auth`. `Secure` is off only in the local `dev` profile |
| Token storage in the client | Access token in memory only. Never in `localStorage` or `sessionStorage` |
| Failed logins | 5 failures lock the account for 15 minutes. The response is the same for every reason |
| Request check | Every request loads the session, account, roles, employee link and employment status from the database |

**CSRF.** Normal endpoints use the `Authorization` header and are not exposed to CSRF. `/auth/refresh` and `/auth/logout` use the cookie, so they also require an `Origin` header that matches the configured frontend origin.

**CORS.** Disabled, because Nginx and the Angular development proxy keep everything on one origin.

**Service callers.** AMS and LMS use opaque credentials from a protected registry, in a separate filter chain that serves `/api/v1/hrms/**` only. A human token is refused there, and a service credential is refused everywhere else. See [integration](features/integration.md).

## 2. Public endpoints

Everything else requires a token.

- `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`
- `GET /actuator/health` (outside `/api/v1`)
- Extra: `GET /public/jobs`, `GET /public/jobs/{slug}`, `POST /public/jobs/{slug}/applications`, limited to 5 applications per hour per IP and vacancy

## 3. Roles

A user can hold several roles; permissions add up. The matrix is fixed and seeded by migration. An operator assigns roles but does not edit the matrix. A position, a job title or a reporting line never gives a role.

| Code | Role | May be unlinked to an employee |
| --- | --- | --- |
| `EMPLOYEE` | Own record, attendance, leave, requests, visible documents | No |
| `SUPERVISOR` | Current direct reports: work data and decisions | No |
| `HR_OFFICER` | HR work for every employee except themselves | Yes |
| `LEADERSHIP_VIEWER` | Combined figures only, without names | Yes |
| `TECH_OPERATOR` | Accounts, technical settings, logs. No HR records | Yes |

Three add-on roles hold the local permissions of an HR officer. They can be given only together with `HR_OFFICER`.

| Code | Gives |
| --- | --- |
| `HR_CONTRACT` | Contract metadata. The contract file also needs `HR_RESTRICTED` |
| `HR_RESTRICTED` | Private contact, internal note, restricted documents, confidential leave and private leave reasons |
| `HR_SETUP` | Leave types, opening balances and adjustments, the work calendar, HR policy values |

The extras keep two more roles, `PAYROLL_OFFICER` and `PAYROLL_REPORT_VIEWER`. Both are on hold with payroll.

| First scope | Now |
| --- | --- |
| `SYSTEM_ADMIN` | `TECH_OPERATOR` |
| `HR_ADMIN` | `HR_OFFICER` with the add-on roles |
| `DEPARTMENT_MANAGER` | `SUPERVISOR`, by reporting line instead of department |
| `MANAGEMENT` | `LEADERSHIP_VIEWER` |

## 4. Permission matrix

SU = supervisor, HR = HR officer, HC = `HR_CONTRACT`, HX = `HR_RESTRICTED`, HS = `HR_SETUP`, LV = leadership viewer, TO = technical operator. Employees need no code: a `/me` endpoint is open to a signed-in user linked to an `ACTIVE` employee with the `EMPLOYEE` role, and returns only that person's records.

| Permission | SU | HR | HC | HX | HS | LV | TO |
| --- | :-: | :-: | :-: | :-: | :-: | :-: | :-: |
| `user:manage` | | | | | | | ✓ |
| `role:assign` | | | | | | | ✓ |
| `employee:lookup` | | ✓ | | | | | ✓ |
| `employee:read:all` | | ✓ | | | | | |
| `employee:write` | | ✓ | | | | | |
| `employee:restricted` | | | | ✓ | | | |
| `organization:write` | | ✓ | | | | | |
| `employment:write` | | ✓ | | | | | |
| `contract:manage` | | | ✓ | | | | |
| `document:manage` | | ✓ | | | | | |
| `document:restricted` | | | | ✓ | | | |
| `schedule:manage` | | ✓ | | | | | |
| `calendar:manage` | | | | | ✓ | | |
| `attendance:read:all` | | ✓ | | | | | |
| `attendance:read:team` | ✓ | | | | | | |
| `attendance:decide:team` | ✓ | | | | | | |
| `attendance:correct` | | ✓ | | | | | |
| `leave-type:manage` | | | | | ✓ | | |
| `leave-balance:adjust` | | | | | ✓ | | |
| `leave:read:all` | | ✓ | | | | | |
| `leave:read:team` | ✓ | | | | | | |
| `leave:decide:all` | | ✓ | | | | | |
| `leave:decide:team` | ✓ | | | | | | |
| `leave:cancel-approved` | | ✓ | | | | | |
| `leave:confidential` | | | | ✓ | | | |
| `team:read` | ✓ | | | | | | |
| `hr-request:manage` | | ✓ | | | | | |
| `reminder:read` | | ✓ | | | | | |
| `report:hr` | | ✓ | | | | | |
| `report:aggregate` | | | | | | ✓ | |
| `integration:read` | | ✓ | | | | | ✓ |
| `integration:read:log` | | | | | | | ✓ |
| `setting:hr` | | | | | ✓ | | |
| `setting:system` | | | | | | | ✓ |
| `audit:read:business` | | ✓ | | | | | |
| `audit:read:technical` | | | | | | | ✓ |

`EmployeeSummary` from `employee:lookup` is all an operator sees of an employee; it is needed to link accounts. "Signed in" means any active account. `:team` after another code is short for the same permission with that ending.

### Permissions of the extras

These codes already exist in both repositories and stay.

| Permission | Holder |
| --- | --- |
| `announcement:manage`, `recruitment:manage`, `lifecycle:manage`, `performance:manage`, `training:manage`, `benefit:manage`, `benefit:read` | HR officer |
| `overtime:decide:all`, `promotion:request:all`, `promotion:decide` | HR officer |
| `employee:lookup`, `benefit:read` | Also payroll officer, to choose a person and to read benefit deductions |
| `overtime:decide:department`, `promotion:request:department`, `performance:review:department` | Supervisor; checked against the reporting line. Rename to `:team` when the extra is built |
| `compensation:manage`, `payroll:manage`, `promotion:salary-review`, `setting:payroll` | Payroll officer; on hold |
| `report:payroll` | Payroll officer and payroll report viewer; on hold |

## 5. Record-level access

The permission answers "may this role do this?". The scope answers "to this record, now?". Both are required, for reads, writes, searches, counts, files and exports.

| Scope | Check |
| --- | --- |
| Employment active | A user linked to an employee is refused everything while that employee is not `ACTIVE`, whatever roles they hold |
| Own | `record.employeeId == currentUser.employeeId`. The ID comes from the session, never from the request |
| Team | The caller is the **current** supervisor on the employee's reporting line. The unit is not used |
| Decision maker | Section 6 |
| Not self | The caller is not the employee concerned. Applies to every decision and every HR change: status, appointment, reporting line, contract, schedule, balance, document, private field, role. No role, setting or bulk action turns it off |

- Role, supervisor, unit, status and employee values sent by a client are ignored.
- For lists, the scope is part of the query. Never load everything and filter afterwards, because counts and page totals would leak.
- A record outside the scope returns `404`, and the denial is logged without record content. Use `403` only when the caller may know that the record exists.
- The checks run again inside the transaction that saves a decision. A page opened earlier gives no right.

## 6. Who decides

One rule serves leave requests, leave cancellations and attendance corrections. `DecisionRouter` implements it once.

| Case | Decision maker |
| --- | --- |
| Confidential leave type | An HR officer with `leave:confidential`, other than the requester. This rule comes first |
| A current supervisor who is `ACTIVE` and has the `SUPERVISOR` role | That supervisor. An HR officer may take over with a recorded reason |
| No such supervisor | Any HR officer other than the requester |
| HR request | The assigned HR officer, never the requester |
| Nobody qualifies | The item stays pending. There is no override |

The decision maker is worked out when a list is shown and again when the decision is saved. It is never stored on the item. There is one level only.

## 7. Information classes

| Class | Data | Who |
| --- | --- | --- |
| Published | Exactly the fields in [integration](features/integration.md#fields) | AMS, LMS as listed there |
| Work | Schedule, attendance, leave dates, appointment basics | Employee, current supervisor, HR |
| Restricted | Private contact, internal note, private leave reason, confidential leave type, restricted files | HR with the matching permission; the employee sees their own private contact, reason and type |
| Contract | Contract metadata and file | HR with `contract:manage`; the file also needs `document:restricted` |

- The server leaves out a field the caller may not see. It never sends it to be hidden on the screen.
- When a section is restricted, say so. Never say or hint whether it holds anything.
- National ID, birth date, address, family, bank, health, religion, salary and biometric data are not stored in the required version. This is a rule of the specification, so the extras follow it too.
- Logs, errors, notices, exports and search results hold no restricted or contract value.

## 8. Input and transport

- HTTPS only when hosted, with HSTS. Nginx redirects HTTP.
- Headers: `Content-Security-Policy`, `X-Content-Type-Options`, `Referrer-Policy: same-origin`, `X-Frame-Options: DENY`.
- Login is limited to 10 attempts per minute per IP. Read the client IP from the header that Nginx sets, and accept it only from the proxy.
- Queries use bound parameters. Sort fields come from an allow-list.
- Secrets come from environment variables. The application does not start in `prod` when the JWT secret is missing, short or a known development value.

## 9. Tests every module must have

1. No token, an expired session and a signed-out session return `401`.
2. A role without the permission returns `403`.
3. An employee asking for another employee's record by ID returns `404`, and that record is in no list or count.
4. A supervisor asking for someone who is not a current direct report returns `404`, also for a person in the same unit.
5. Acting on one's own record as HR or supervisor returns `403 SELF_ACTION_FORBIDDEN`.
6. After the employee becomes `INACTIVE` or `SEPARATED`, or the role or line is removed, the next request is refused.
7. Compare raw responses for each role: a field the role may not see is absent.
8. A service credential is refused on human endpoints.

Skip a case only when the module has no such access path.
