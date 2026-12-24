# auth: accounts, sessions and roles

**Owner:** Hong Thanbrathna · **Requirements:** XR-HRMS-01, 02, 03, 10 · **Package:** `modules/auth`, with the filter chain in `security/`

## Scope

Local sign-in for people, sessions, accounts, the link between an account and one employee, and role assignment. The permission matrix is fixed; see [security.md](../security.md). Service callers (AMS, LMS) are not accounts; see [integration](integration.md). Self-registration, SSO and email reset are out of scope.

## Data

| Table | Columns |
| --- | --- |
| `users` | `external_id` unique (`usr_...`), `username` and `email` unique ignoring case, `password_hash`, `employee_id` nullable and unique, `status` (`ACTIVE`, `DEACTIVATED`), `must_change_password`, `failed_attempts`, `locked_until`, `last_login_at` |
| `roles`, `permissions`, `role_permissions`, `user_roles` | Seeded by migration. See [security.md](../security.md#3-roles) |
| `auth_sessions` | `user_id`, `refresh_token_hash` unique, `previous_token_hash`, `last_used_at`, `expires_at`, `revoked_at`, `revoked_reason`, `user_agent` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `POST` | `/auth/login` | Public | Sign in; sets the refresh cookie | XR-01 |
| `POST` | `/auth/refresh` | Public (cookie) | New access token; rotates the cookie | XR-01 |
| `POST` | `/auth/logout` | Public (cookie) | Revoke this session, clear the cookie; `204` | XR-01 |
| `GET` | `/auth/me` | Signed in | Current user, roles, permissions, employment state | XR-01 |
| `POST` | `/auth/change-password` | Signed in | Change own password; revokes other sessions; `204` | XR-01 |
| `GET` | `/users` | `user:manage` | List accounts. Filters: `q`, `status`, `role`. Sort: `username`, `lastLoginAt` | XR-10 |
| `POST` | `/users` | `user:manage` | Create an account with a temporary password | XR-01 |
| `GET` | `/users/{id}` | `user:manage` | Account detail | XR-10 |
| `PUT` | `/users/{id}` | `user:manage` | Change username, email or linked employee | XR-10 |
| `POST` | `/users/{id}/deactivate` | `user:manage` | Block access and revoke all sessions | XR-01 |
| `POST` | `/users/{id}/activate` | `user:manage` | Restore access | XR-01 |
| `POST` | `/users/{id}/reset-password` | `user:manage` | Issue a new temporary password; revoke sessions | XR-01 |
| `PUT` | `/users/{id}/roles` | `role:assign` | Replace the user's roles | XR-02 |
| `GET` | `/roles` | `role:assign` | Roles with their permissions, not paged | XR-02 |

## Requests and responses

**`LoginRequest`**: `username`* (username or email), `password`*

**`TokenResponse`**: `accessToken`, `tokenType`, `expiresIn`, `mustChangePassword`

**`CurrentUserResponse`**: `id`, `username`, `displayName`, `employee` (`EmployeeSummary` or null), `roles[]`, `permissions[]`, `employmentActive` (true for an unlinked account), `mustChangePassword`

**`CreateUserRequest`**: `username`* (3-60, letters, digits, `.`, `_`, `-`), `email`*, `employeeId`, `roles`* (at least one)

**`CreateUserResponse`, `ResetPasswordResponse`**: `user`, `temporaryPassword`, returned once with `Cache-Control: no-store` and never logged

**`UpdateUserRequest`**: `username`*, `email`*, `employeeId`, `version`* · **`UpdateRolesRequest`**: `roles`* · **`ChangePasswordRequest`**: `currentPassword`*, `newPassword`*

**`UserResponse`**: `id`, `externalId`, `username`, `email`, `employee`, `roles[]`, `status`, `lockedUntil`, `lastLoginAt`, `version`

## Rules

1. A login failure always returns the same message and takes similar time. After 5 failures the account locks for 15 minutes.
2. A session ends after 30 minutes without activity (POL-HRMS-23). `/auth/refresh` and the unread notice count do not count as activity; every other authenticated request does.
3. Session, account, roles, employee link and employment status are read from the database on every request (XR-HRMS-03).
4. An account linked to an employee who is not `ACTIVE` gets `403 EMPLOYMENT_NOT_ACTIVE` everywhere except `/auth/me` and `/auth/logout`, whatever its roles. For such an account `/auth/me` returns no employee data.
5. An account without an employee has no self-service and no supervisor function. It works by its other roles only.
6. The link uses the employee ID, never the email or the name. Nobody changes their own link or roles.
7. Creating an employee creates no account.
8. `HR_CONTRACT`, `HR_RESTRICTED` and `HR_SETUP` can be given only together with `HR_OFFICER`.
9. Reusing a rotated refresh token revokes the session, except within 10 seconds, so two browser tabs can refresh together.
10. While `mustChangePassword` is true, only `/auth/me`, `/auth/change-password` and `/auth/logout` work.
11. The last active `TECH_OPERATOR` cannot be deactivated or lose the role.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 401 | `INVALID_CREDENTIALS` | Any login failure, including a locked account |
| 403 | `EMPLOYMENT_NOT_ACTIVE` | Rule 4 |
| 409 | `EMPLOYEE_ALREADY_LINKED` | The employee has another account |
| 409 | `LAST_OPERATOR` | Rule 11 |
| 422 | `PASSWORD_POLICY` | The new password breaks the policy |
| 422 | `ROLE_COMBINATION_INVALID` | Rule 8 |

## Integration

- **Provides:** `UserAccounts`, and in `security/`: `CurrentUser`, `AccessScope`, `Permissions`.
- **Uses:** `EmployeeLookup`, `AuditRecorder`.
- **Audits:** account, link and role changes.

## Acceptance tests

- XR-HRMS-01: a page endpoint, a data endpoint and a file return `401` without a session, with an expired session and after logout.
- XR-HRMS-01: polling the unread count for 31 minutes does not keep a session alive.
- XR-HRMS-03: when an employee becomes `SEPARATED`, the next read and write are refused, also with a valid access token.
- XR-HRMS-10: linking a second account to one employee is refused.
- Adding or removing a role applies to the next request without a new login.
