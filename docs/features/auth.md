# auth: accounts, sessions and roles

**Owner:** Hong Thanbrathna · **SRS:** 3.1 (AUTH-01 to AUTH-05) · **Package:** `modules/auth`, with the filter chain in `security/`

## Scope

Sign in and out, token refresh, password change and reset, account administration, role assignment. The permission matrix is fixed; see [security.md](../security.md). Self-registration, SSO and email-based reset are out of scope.

## Data

| Table | Columns |
| --- | --- |
| `users` | `username varchar(60)` unique ignoring case, `email varchar(160)` unique ignoring case, `password_hash`, `employee_id` nullable unique FK, `status` (`ACTIVE`, `DEACTIVATED`), `must_change_password bool`, `failed_attempts int`, `locked_until timestamptz`, `last_login_at` |
| `roles` | `code` unique, `name`, `description` |
| `permissions` | `code` unique, `description` |
| `role_permissions` | `role_id`, `permission_id`, unique pair |
| `user_roles` | `user_id`, `role_id`, unique pair |
| `auth_sessions` | `user_id`, `refresh_token_hash` unique, `previous_token_hash`, `expires_at`, `revoked_at`, `revoked_reason`, `user_agent`, `last_used_at` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `POST` | `/auth/login` | Public | Sign in; sets the refresh cookie | AUTH-01 |
| `POST` | `/auth/refresh` | Public (cookie) | New access token; rotates the cookie | AUTH-01 |
| `POST` | `/auth/logout` | Public (cookie) | Revoke this session, clear the cookie; `204` | AUTH-01 |
| `GET` | `/auth/me` | Signed in | Current user, roles, permissions | AUTH-04 |
| `POST` | `/auth/change-password` | Signed in | Change own password; revokes other sessions; `204` | AUTH-02 |
| `GET` | `/users` | `user:manage` | List accounts. Filters: `q`, `status`, `role`. Sort: `username`, `lastLoginAt` | AUTH-02 |
| `POST` | `/users` | `user:manage` | Create an account with a temporary password | AUTH-02 |
| `GET` | `/users/{id}` | `user:manage` | Account detail | AUTH-02 |
| `PUT` | `/users/{id}` | `user:manage` | Change username, email or linked employee | AUTH-02 |
| `POST` | `/users/{id}/deactivate` | `user:manage` | Block access and revoke all sessions | AUTH-02, AUTH-05 |
| `POST` | `/users/{id}/activate` | `user:manage` | Restore access | AUTH-02 |
| `POST` | `/users/{id}/reset-password` | `user:manage` | Issue a new temporary password; revoke sessions | AUTH-02 |
| `PUT` | `/users/{id}/roles` | `role:assign` | Replace the user's roles | AUTH-03 |
| `GET` | `/roles` | `role:assign` | Roles with their permissions, not paged | AUTH-03 |

## Requests and responses

**`LoginRequest`**: `username`* (username or email), `password`*

**`TokenResponse`** (login, refresh):

```json
{ "data": { "accessToken": "eyJ...", "tokenType": "Bearer", "expiresIn": 900, "mustChangePassword": false } }
```

**`CurrentUserResponse`**: `id`, `username`, `email`, `employee` (`EmployeeSummary` or null), `roles[]`, `permissions[]`, `managedDepartmentIds[]`, `mustChangePassword`

**`ChangePasswordRequest`**: `currentPassword`*, `newPassword`*

**`CreateUserRequest`**: `username`* (3-60, letters, digits, `.`, `_`, `-`), `email`*, `employeeId`, `roles`* (at least one)

**`CreateUserResponse`, `ResetPasswordResponse`**: `user`, `temporaryPassword`. The password is returned once, with `Cache-Control: no-store`, and is never stored in plain text or logged.

**`UpdateUserRequest`**: `username`*, `email`*, `employeeId`, `version`*

**`UpdateRolesRequest`**: `roles`* (role codes)

**`UserResponse`**: `id`, `username`, `email`, `employee`, `roles[]`, `status`, `lockedUntil`, `lastLoginAt`, `version`

## Rules

1. Login failure always returns the same message and takes similar time, whatever the reason.
2. After 5 failures the account locks for 15 minutes. A success resets the counter.
3. While `mustChangePassword` is true, only `/auth/me`, `/auth/change-password` and `/auth/logout` work. Others return `403 PASSWORD_CHANGE_REQUIRED`.
4. Using a refresh token that was already rotated revokes the session. Allow the previous token for 10 seconds, so that two browser tabs refreshing together do not sign the user out; within that window, return a new access token without rotating again.
5. Deactivation and password reset revoke every session in the same transaction.
6. An account linked to an employee always keeps the `EMPLOYEE` role.
7. An administrator cannot deactivate themselves or change their own roles.
8. The last active `SYSTEM_ADMIN` cannot be deactivated or lose the role.

## Errors

| Status | Code | When |
| --- | --- | --- |
| 401 | `INVALID_CREDENTIALS` | Any login failure, including a locked account |
| 409 | `EMPLOYEE_ALREADY_LINKED` | The employee has another account |
| 409 | `LAST_ADMIN` | Rule 8 |
| 422 | `PASSWORD_POLICY` | The new password breaks the policy or equals the current one |

## Integration

- **Provides:** `UserAccounts`, and in `security/`: `CurrentUser`, `AccessScope`, `Permissions`.
- **Uses:** `EmployeeLookup` for names, `AuditRecorder`.
- **Audits:** account create, update, activate, deactivate, reset, role change.
- **Job:** remove sessions that expired more than 30 days ago.

## Acceptance tests

- AUTH-01: sign in, refresh, sign out; the old refresh token then fails.
- AUTH-03: adding a role takes effect on the next request without a new login.
- AUTH-04: a role without the permission gets `403` for one endpoint of each module.
- AUTH-05: a valid, unexpired access token is refused immediately after deactivation.
- Reusing a rotated refresh token after the 10-second window revokes the session.
