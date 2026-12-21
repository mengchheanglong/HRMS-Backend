# notification: notifications, reminders and announcements

**Owner:** Vy Seoul · **SRS:** 3.15 (NOT-01 to NOT-04) · **Package:** `modules/notification`

## Scope

Stores and serves in-app notifications, and publishes HR announcements. Other modules decide when to notify; this module guarantees delivery once. Email, Telegram and push are optional later work.

## Data

| Table | Columns |
| --- | --- |
| `notifications` | `event_key varchar(200)`, `user_id`, `type`, `title varchar(160)`, `body varchar(500)`, `link_path varchar(200)`, `read_at`. Unique by event key and user |
| `announcements` | `title`, `body text`, `audience`, `department_ids uuid[]`, `employee_ids uuid[]`, `status`, `published_at`, `expires_on` nullable |

| Enum | Values |
| --- | --- |
| `NotificationType` | See [module-interfaces.md](../module-interfaces.md#2-notification-types) |
| `AnnouncementAudience` | `ALL`, `DEPARTMENTS`, `EMPLOYEES` |
| `AnnouncementStatus` | `DRAFT`, `PUBLISHED`, `WITHDRAWN` |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/me/notifications` | Signed in | Own notifications, newest first. Filters: `unread`, `type` | NOT-03 |
| `GET` | `/me/notifications/unread-count` | Signed in | `{ "count": 3 }` | NOT-03 |
| `POST` | `/me/notifications/{id}/read` | Signed in | Mark one read; `204` | NOT-03 |
| `POST` | `/me/notifications/read-all` | Signed in | Mark all read; `204` | NOT-03 |
| `GET` | `/me/announcements` | Signed in | Current announcements for me | NOT-04 |
| `GET` | `/announcements` | `announcement:manage` | List. Filters: `status`, `q`. Sort: `publishedAt` | NOT-04 |
| `POST` | `/announcements` | `announcement:manage` | Create a draft | NOT-04 |
| `GET` | `/announcements/{id}` | `announcement:manage` | Detail with recipient and read counts | NOT-04 |
| `PUT` | `/announcements/{id}` | `announcement:manage` | Edit a draft | NOT-04 |
| `POST` | `/announcements/{id}/publish` | `announcement:manage` | Publish and notify | NOT-04 |
| `POST` | `/announcements/{id}/withdraw` | `announcement:manage` | Hide a published one | NOT-04 |

## Requests and responses

**`NotificationResponse`**: `id`, `type`, `title`, `body`, `linkPath`, `read`, `createdAt`

**`AnnouncementRequest`**: `title`* (up to 160), `body`* (up to 5000, plain text), `audience`*, `departmentIds[]`, `employeeIds[]`, `expiresOn`; `version`* on update

**`AnnouncementResponse`**: request fields plus `id`, `status`, `publishedAt`, `recipientCount`, `readCount`, `version`

## Rules

1. Notifications are inserted after the business transaction commits, in a new transaction, with `ON CONFLICT DO NOTHING`. A failure is logged and does not undo the business change.
2. Recipients without an active account are skipped.
3. `linkPath` is a path inside the frontend, starting with `/`. The page it opens checks access again.
4. Text never includes salary, scores, leave type or reason, or file contents.
5. Reading is idempotent. Another user's notification returns `404`.
6. `DEPARTMENTS` needs at least one department and `EMPLOYEES` at least one employee. Recipients are fixed at publication.
7. The client asks for the unread count every 60 seconds while the page is visible. There is no WebSocket in this release.

## Errors

Only the common codes: `INVALID_STATE`, `STALE_VERSION`, `VALIDATION_FAILED` and `NOT_FOUND`.

## Integration

- **Provides:** `NotificationSender`.
- **Uses:** `UserAccounts`, `OrganizationLookup`, `EmployeeLookup`.
- **Audits:** publish and withdraw.

## Acceptance tests

- NOT-01: a rolled-back leave request creates no notification.
- NOT-02: the payslip notice contains no digits from the salary.
- NOT-03: sending the same event key twice, at the same time, delivers one notification.
- NOT-04: a department announcement reaches only its active staff.
