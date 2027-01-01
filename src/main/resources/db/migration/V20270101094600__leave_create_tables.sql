-- Leave types, append-only ledger, requests, half-day overlap guard, cancellations, and availability windows (FR-HRMS-10, IR-HRMS-08, 09).

create table leave_types (
    id              uuid         primary key,
    code            varchar(40)  not null unique,
    name            varchar(120) not null,
    balance_tracked boolean      not null default true,
    confidential    boolean      not null default false,
    status          varchar(20)  not null default 'ACTIVE',
    created_at      timestamptz  not null,
    updated_at      timestamptz  not null,
    version         bigint       not null default 0,
    constraint ck_leave_types_status check (status in ('ACTIVE', 'INACTIVE'))
);

create table leave_requests (
    id              uuid          primary key,
    external_id     varchar(64)   not null unique,
    request_key     uuid          not null,
    employee_id     uuid          not null references employees (id),
    leave_type_id   uuid          not null references leave_types (id),
    start_date      date          not null,
    end_date        date          not null,
    day_part        varchar(20)   not null,
    quantity        numeric(6, 2) not null check (quantity > 0),
    approver_note   varchar(500),
    private_reason  varchar(500),
    state           varchar(20)   not null default 'PENDING',
    decided_by      uuid          references users (id),
    decided_at      timestamptz,
    decision_reason varchar(500),
    takeover_reason varchar(500),
    submitted_at    timestamptz   not null,
    updated_at      timestamptz   not null,
    version         bigint        not null default 0,
    constraint ck_lr_dates check (start_date <= end_date),
    constraint ck_lr_day_part check (day_part in ('FULL', 'FIRST_HALF', 'SECOND_HALF')),
    constraint ck_lr_state check (state in ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'CANCELLED')),
    constraint uq_lr_emp_request_key unique (employee_id, request_key)
);

create index ix_leave_requests_emp_dates on leave_requests (employee_id, start_date, end_date);
create index ix_leave_requests_state on leave_requests (state, start_date);

create table leave_request_halves (
    id               uuid    primary key,
    leave_request_id uuid    not null references leave_requests (id),
    employee_id      uuid    not null references employees (id),
    leave_date       date    not null,
    half             integer not null check (half in (1, 2)),
    active           boolean not null default true
);

create unique index uq_leave_request_halves_active on leave_request_halves (employee_id, leave_date, half) where active = true;
create index ix_leave_request_halves_req on leave_request_halves (leave_request_id);

create table leave_balance_locks (
    employee_id   uuid    not null references employees (id),
    leave_type_id uuid    not null references leave_types (id),
    leave_year    integer not null,
    primary key (employee_id, leave_type_id, leave_year)
);

create table leave_ledger_entries (
    id               uuid          primary key,
    employee_id      uuid          not null references employees (id),
    leave_type_id    uuid          not null references leave_types (id),
    leave_year       integer       not null,
    kind             varchar(20)   not null,
    quantity         numeric(6, 2) not null,
    leave_request_id uuid          references leave_requests (id),
    actor_user_id    uuid          references users (id),
    reason           varchar(500)  not null,
    created_at       timestamptz   not null,
    constraint ck_lle_kind check (kind in ('OPENING', 'ADJUSTMENT', 'DEBIT', 'REVERSAL'))
);

create unique index uq_lle_opening on leave_ledger_entries (employee_id, leave_type_id, leave_year) where kind = 'OPENING';
create unique index uq_lle_debit on leave_ledger_entries (leave_request_id) where kind = 'DEBIT';
create unique index uq_lle_reversal on leave_ledger_entries (leave_request_id) where kind = 'REVERSAL';
create index ix_lle_emp_type_year on leave_ledger_entries (employee_id, leave_type_id, leave_year);

revoke update, delete, truncate on leave_ledger_entries from ${app_user};

create table leave_cancellations (
    id               uuid         primary key,
    leave_request_id uuid         not null references leave_requests (id),
    requested_by     uuid         not null references users (id),
    direct           boolean      not null default false,
    reason           varchar(500) not null,
    state            varchar(20)  not null default 'PENDING',
    decided_by       uuid         references users (id),
    decided_at       timestamptz,
    decision_reason  varchar(500),
    takeover_reason  varchar(500),
    created_at       timestamptz  not null,
    updated_at       timestamptz  not null,
    version          bigint       not null default 0,
    constraint ck_lc_state check (state in ('PENDING', 'ACCEPTED', 'DECLINED'))
);

create unique index uq_leave_cancellations_pending on leave_cancellations (leave_request_id) where state = 'PENDING';

create table availability_windows (
    id               uuid        primary key,
    external_id      varchar(64) not null unique,
    leave_request_id uuid        unique references leave_requests (id),
    employee_id      uuid        not null references employees (id),
    start_at         timestamptz not null,
    end_at           timestamptz not null,
    status           varchar(20) not null,
    revision         bigint      not null default 1,
    wire_updated_at  timestamptz not null,
    shared           boolean     not null default false,
    constraint ck_aw_status check (status in ('UNAVAILABLE', 'CANCELLED')),
    constraint ck_aw_range check (start_at < end_at)
);

create index ix_availability_windows_shared on availability_windows (shared, employee_id);

-- Seed demonstration leave types (docs/features/leave.md)
insert into leave_types (id, code, name, balance_tracked, confidential, status, created_at, updated_at, version) values
    (gen_random_uuid(), 'DEMO-ANNUAL', 'Annual Leave (Demo)', true, false, 'ACTIVE', now(), now(), 0),
    (gen_random_uuid(), 'DEMO-PERSONAL', 'Personal Leave (Demo)', true, false, 'ACTIVE', now(), now(), 0),
    (gen_random_uuid(), 'DEMO-PRIVATE', 'Confidential Leave (Demo)', true, true, 'ACTIVE', now(), now(), 0)
on conflict (code) do nothing;
