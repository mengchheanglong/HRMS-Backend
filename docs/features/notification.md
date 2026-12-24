# notification: notices (HRMS23)

**Owner:** Vy Seoul · **Requirements:** FR-HRMS-23-01 to 23-03 · **Package:** `modules/notification`

## Scope

In-app notices with neutral text, and the HR reminder list. Email, push and scheduled reminders are optional later work. Announcements are an extra: [announcements](notification-announcements.md).

## Data

| Table | Columns |
| --- | --- |
| `notifications` | `event_key varchar(200)`, `user_id`, `type`, `title varchar(160)`, `body varchar(500)`, `link_path varchar(200)`, `read_at`. Unique by event key and user |

## API

| Method | Path | Access | Purpose | Req |
| --- | --- | --- | --- | --- |
| `GET` | `/me/notifications` | Signed in | Own notices, newest first. Filters: `unread`, `type` | 23-02 |
| `GET` | `/me/notifications/unread-count` | Signed in | `{ "count": 3 }`. Does not extend the session | 23-02 |
| `POST` | `/me/notifications/{id}/read` | Signed in | Mark one read; `204` | 23-02 |
| `POST` | `/me/notifications/read-all` | Signed in | Mark all read; `204` | 23-02 |
| `GET` | `/reminders` | `reminder:read` | Contract, probation and appointment dates, calculated now, not paged. Filter: `kind` | 23-03 |

## Requests and responses

**`NotificationResponse`**: `id`, `type`, `title`, `body`, `linkPath`, `read`, `createdAt`

**`ReminderResponse`**: `kind` (`CONTRACT_EXPIRY`, `PROBATION_END`, `APPOINTMENT_END`), `employee`, `date`, `daysLeft`, `linkPath`

| Type | Sent by | Recipient | Event key |
| --- | --- | --- | --- |
| `LEAVE_SUBMITTED` | leave | Supervisor who decides | `leave.submitted:<id>` |
| `LEAVE_DECIDED` | leave | Requester | `leave.decided:<id>` |
| `LEAVE_CANCELLATION_SUBMITTED` | leave | Supervisor who decides | `leave.cancellation.submitted:<id>` |
| `LEAVE_CANCELLATION_DECIDED` | leave | Requester | `leave.cancellation.decided:<id>` |
| `CORRECTION_SUBMITTED` | attendance | Supervisor who decides | `correction.submitted:<id>` |
| `CORRECTION_DECIDED` | attendance | Requester | `correction.decided:<id>` |
| `HR_REQUEST_IN_REVIEW` | selfservice | Requester | `hrrequest.review:<id>` |
| `HR_REQUEST_DECIDED` | selfservice | Requester | `hrrequest.decided:<id>` |

## Rules

1. A notice names the kind of item and that something happened: "Your leave request was decided". It never has a leave type, reason, balance, file name or another person's name.
2. HR officers see open items in their queue and get no personal notice.
3. Notices are saved after the business transaction commits, in a new transaction, once per event key and user. A failure is logged and changes nothing else.
4. A notice gives no right to the record. The page behind `linkPath` checks access again.
5. Another person's notice returns `404`.
6. Reminders come from every `AttentionSource` with a date. Contract reminders need `contract:manage`; without it nothing about them is returned.
7. A reminder disappears when the matter is resolved, not when it is read, and never changes a record.
8. The client asks for the unread count every 60 seconds while the page is visible.

## Integration

- **Provides:** `NotificationSender`.
- **Uses:** `UserAccounts`, `AttentionSource`.

## Acceptance tests

- FR-HRMS-23-01: the stored text and the log of a rejected confidential request hold neither type nor reason.
- FR-HRMS-23-01: when saving the notice fails, the approval, debit and window still exist.
- FR-HRMS-23-02: after the reporting line moved, the link of an old notice is refused.
- FR-HRMS-23-03: an officer without `contract:manage` receives only the probation reminder.
