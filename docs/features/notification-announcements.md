# notification: announcements

**Owner:** Vy Seoul · **SRS v0.4:** NOT-04 · **Package:** `modules/notification`

> **Extra, kept from the first scope.** The required modules come first; see [module-ownership.md](../module-ownership.md#4-build-order). Before you start, bring this file in line with the current [roles and record scope](../security.md) and [interfaces](../module-interfaces.md): where it says `:department`, use the reporting line (`:team`).

## Scope

HR writes a message for everyone, some units or some employees. The screens already exist in HRMS-Frontend.

## Data

| Table | Columns |
| --- | --- |
| `announcements` | `title`, `body text`, `audience`, `department_ids uuid[]`, `employee_ids uuid[]`, `status`, `published_at`, `expires_on` nullable |

| Enum | Values |
| --- | --- |
| `AnnouncementAudience` | `ALL`, `DEPARTMENTS`, `EMPLOYEES` |
| `AnnouncementStatus` | `DRAFT`, `PUBLISHED`, `WITHDRAWN` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/me/announcements` | Signed in | Current announcements for me | NOT-04 |
| `GET` | `/announcements` | `announcement:manage` | List. Filters: `status`, `q`. Sort: `publishedAt` | NOT-04 |
| `POST` | `/announcements` | `announcement:manage` | Create a draft | NOT-04 |
| `GET` | `/announcements/{id}` | `announcement:manage` | Detail with recipient and read counts | NOT-04 |
| `PUT` | `/announcements/{id}` | `announcement:manage` | Edit a draft | NOT-04 |
| `POST` | `/announcements/{id}/publish` | `announcement:manage` | Publish and notify | NOT-04 |
| `POST` | `/announcements/{id}/withdraw` | `announcement:manage` | Hide a published one | NOT-04 |

## Requests and responses

**`AnnouncementRequest`**: `title`* (up to 160), `body`* (up to 5000, plain text), `audience`*, `departmentIds[]`, `employeeIds[]`, `expiresOn`; `version`* on update

**`AnnouncementResponse`**: request fields plus `id`, `status`, `publishedAt`, `recipientCount`, `readCount`, `version`

**`MyAnnouncementResponse`**: `id`, `title`, `body`, `publishedAt`

## Rules

1. `DEPARTMENTS` needs at least one unit and `EMPLOYEES` at least one employee. Recipients are fixed at publication.
2. Only a draft can be edited. A withdrawn announcement is hidden, not deleted.
3. Publishing sends one `ANNOUNCEMENT` notice to each recipient with an active account.
4. The text is plain text. It must not hold private information about a person.

## Integration

- **Uses:** `UserAccounts`, `EmployeeLookup`, `NotificationSender`.
- **Audits:** publish and withdraw.

## Acceptance tests

- NOT-04: an announcement for one unit reaches only its active staff.
