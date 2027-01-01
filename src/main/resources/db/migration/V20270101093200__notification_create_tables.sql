-- In-app notifications (FR-HRMS-23-01 to 23-03) and announcements (NOT-04).

create table notifications (
    id         uuid         primary key,
    event_key  varchar(200) not null,
    user_id    uuid         not null references users (id),
    type       varchar(40)  not null,
    title      varchar(160) not null,
    body       varchar(500) not null,
    link_path  varchar(200),
    read_at    timestamptz,
    created_at timestamptz  not null,
    constraint uq_notifications_event_user unique (event_key, user_id)
);

create index ix_notifications_user_created on notifications (user_id, created_at desc);
create index ix_notifications_user_unread on notifications (user_id) where read_at is null;

create table announcements (
    id             uuid         primary key,
    title          varchar(160) not null,
    body           text         not null,
    audience       varchar(20)  not null,
    department_ids uuid[]       not null default '{}',
    employee_ids   uuid[]       not null default '{}',
    status         varchar(20)  not null default 'DRAFT',
    published_at   timestamptz,
    expires_on     date,
    created_by     uuid         references users (id),
    created_at     timestamptz  not null,
    updated_at     timestamptz  not null,
    version        bigint       not null default 0,
    constraint ck_announcements_audience check (audience in ('ALL', 'DEPARTMENTS', 'EMPLOYEES')),
    constraint ck_announcements_status check (status in ('DRAFT', 'PUBLISHED', 'WITHDRAWN'))
);

create index ix_announcements_status_published on announcements (status, published_at desc);

create table announcement_recipients (
    announcement_id uuid not null references announcements (id),
    user_id         uuid not null references users (id),
    primary key (announcement_id, user_id)
);

create index ix_announcement_recipients_user on announcement_recipients (user_id);
