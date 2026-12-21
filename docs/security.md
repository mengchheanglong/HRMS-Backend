# Security and permissions

Reviewer for every change: Hong Thanbrathna.

## 1. Authentication

| Item | Rule |
| --- | --- |
| Password hashing | Spring Security `DelegatingPasswordEncoder` with bcrypt, strength 12 |
| Password policy | 12 to 64 characters, at most 72 bytes in UTF-8 (the bcrypt limit), not equal to the username or email |
| Access token | Signed JWT, 15 minutes. Claims: `sub` (user id), `sid` (session id), `iat`, `exp`, `iss`. No roles or personal data |
| Refresh token | Random 256-bit value, 7 days, rotated on every use. Only its SHA-256 hash is stored |
| Refresh cookie | `hrms_refresh`; `HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/api/v1/auth`. `Secure` is off only in the local `dev` profile |
| Token storage in the client | Access token in memory only. Never in `localStorage` or `sessionStorage` |
| Reuse of an old refresh token | Revokes the whole session |
| Failed logins | 5 failures lock the account for 15 minutes. The response is the same for an unknown user, a wrong password and a locked account |
| Request check | Every request loads the session and account status, so deactivation works at once (AUTH-05) |
| Permission changes | Loaded from the database on each request, so they also apply at once |

**CSRF.** Normal endpoints use the `Authorization` header and are not exposed to CSRF. `/auth/refresh` and `/auth/logout` use the cookie, so they also require an `Origin` header that matches the configured frontend origin.

**CORS.** Disabled by default because Nginx and the Angular development proxy keep everything on one origin.

## 2. Public endpoints

Everything else requires a token.

- `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`
- `GET /public/jobs`, `GET /public/jobs/{slug}`, `POST /public/jobs/{slug}/applications`
- `GET /actuator/health` (outside `/api/v1`)

## 3. Roles

A user can hold several roles; permissions add up. The matrix is fixed and seeded by migration. The administration screen assigns roles but does not edit the matrix.

| Code | SRS role |
| --- | --- |
| `SYSTEM_ADMIN` | System administrator. No payroll access |
| `HR_ADMIN` | HR administrator. No salary access |
| `DEPARTMENT_MANAGER` | Department manager, limited to assigned departments |
| `PAYROLL_OFFICER` | Payroll officer |
| `EMPLOYEE` | Every staff account has this role |
| `MANAGEMENT` | Aggregate reports only |
| `PAYROLL_REPORT_VIEWER` | Add-on for management who are allowed to see payroll totals. SRS 2.1 requires this to be a separate permission |

## 4. Permission matrix

SA = system administrator, HR = HR administrator, DM = department manager, PO = payroll officer, MG = management, PV = payroll report viewer. Employees need no code: every `/me` endpoint is open to any signed-in user linked to an employee, and returns only that person's records.

| Permission | SA | HR | DM | PO | MG | PV |
| --- | :-: | :-: | :-: | :-: | :-: | :-: |
| `user:manage` | ✓ | | | | | |
| `role:assign` | ✓ | | | | | |
| `employee:lookup` | ✓ | ✓ | ✓ | ✓ | | |
| `employee:read:all` | | ✓ | | | | |
| `employee:read:department` | | | ✓ | | | |
| `employee:write` | | ✓ | | | | |
| `employee-document:manage` | | ✓ | | | | |
| `organization:write` | | ✓ | | | | |
| `contract:read:all` | | ✓ | | ✓ | | |
| `contract:write` | | ✓ | | | | |
| `calendar:manage` | ✓ | ✓ | | | | |
| `schedule:manage` | ✓ | ✓ | | | | |
| `attendance:read:all` | | ✓ | | | | |
| `attendance:read:department` | | | ✓ | | | |
| `attendance:correct` | | ✓ | | | | |
| `overtime:decide:all` | | ✓ | | | | |
| `overtime:decide:department` | | | ✓ | | | |
| `leave-type:manage` | | ✓ | | | | |
| `leave-balance:adjust` | | ✓ | | | | |
| `leave:read:all` | | ✓ | | | | |
| `leave:read:department` | | | ✓ | | | |
| `leave:decide:all` | | ✓ | | | | |
| `leave:decide:department` | | | ✓ | | | |
| `leave:cancel-approved` | | ✓ | | | | |
| `compensation:manage` | | | | ✓ | | |
| `payroll:manage` | | | | ✓ | | |
| `recruitment:manage` | | ✓ | | | | |
| `lifecycle:manage` | | ✓ | | | | |
| `performance:manage` | | ✓ | | | | |
| `performance:review:department` | | | ✓ | | | |
| `training:manage` | | ✓ | | | | |
| `promotion:request:all` | | ✓ | | | | |
| `promotion:request:department` | | | ✓ | | | |
| `promotion:decide` | | ✓ | | | | |
| `promotion:salary-review` | | | | ✓ | | |
| `benefit:manage` | | ✓ | | | | |
| `benefit:read` | | ✓ | | ✓ | | |
| `document-request:manage` | | ✓ | | | | |
| `announcement:manage` | | ✓ | | | | |
| `report:workforce` | | ✓ | | | ✓ | |
| `report:operations:all` | | ✓ | | | | |
| `report:operations:department` | | | ✓ | | | |
| `report:operations:aggregate` | | | | | ✓ | |
| `report:payroll` | | | | ✓ | | ✓ |
| `setting:system` | ✓ | | | | | |
| `setting:hr` | | ✓ | | | | |
| `setting:payroll` | | | | ✓ | | |
| `audit:read` | ✓ | | | | | |

In feature files, access columns use these codes. "Signed in" means any active account, and "Own" means a `/me` endpoint.

`GET /departments`, `/positions` and `/organization-tree` are open to every signed-in user because forms need them. They contain no personal data beyond manager names.

## 5. Resource-level access

The permission answers "may this role do this?". The scope answers "to this record?". Both are required.

| Scope | Check |
| --- | --- |
| Own | `record.employeeId == currentUser.employeeId`. The ID comes from the session, never from the request |
| Department | The employee's assignment is in a department the caller manages. Child departments are not included automatically |
| Assigned approver | The caller is the result of `ApproverResolver`, or holds the `:all` permission |
| Not self | The caller is not the subject. Applies to every approval, correction, role assignment and review, for all roles |
| Reviewer | The caller is the reviewer named on the review |

For lists, scope is added to the query. Never load everything and filter afterwards, because the page totals would leak.

An assigned approver can be someone who does not hold `DEPARTMENT_MANAGER`. Endpoints that decide a request therefore also accept the resolved approver without the `:department` permission.

## 6. Sensitive data

| Data | Who may see it |
| --- | --- |
| Salary, payroll entry, payslip | The employee (finalized only) and payroll officers |
| Payroll totals | Holders of `report:payroll` |
| Leave reason and attachment | The employee, the approver and HR. The department calendar shows only the name, dates and "On leave" |
| Staff documents | HR. An employee sees documents marked visible to them |
| Interview notes | HR |
| Review before finalization | The reviewer and HR. The employee sees only their own self-evaluation |
| Audit events | System administrators, without salary amounts |

HR does not see compensation. The contract screen shows employment terms, and compensation lives in payroll (CON-02).

## 7. Input and transport

- HTTPS only when hosted, with HSTS. Nginx redirects HTTP.
- Headers: `Content-Security-Policy`, `X-Content-Type-Options`, `Referrer-Policy: same-origin`, `X-Frame-Options: DENY`.
- Rate limits: login 10 per minute per IP (`hrms.session.logins-per-minute`, higher in `dev` for end-to-end tests); public applications 5 per hour per IP and vacancy. Read the client IP from the header that Nginx sets, and accept it only from the proxy.
- Queries use bound parameters. Sort fields come from an allow-list.
- Secrets come from environment variables. The application fails to start in `prod` when the JWT secret is missing, short or a known development value.

## 8. Tests every module must have

1. No token returns `401`.
2. A role without the permission returns `403`.
3. An employee asking for another employee's record returns `404`.
4. A manager asking for another department's record returns `404`.
5. Deciding on one's own request returns `403 SELF_ACTION_FORBIDDEN`.
6. A system administrator calling payroll endpoints returns `403`.

Skip a case only when the module has no such access path.
