-- Work schedules, attendance events/days/corrections (FR-HRMS-08, FR-HRMS-09) and overtime (ATT-06).

create table work_patterns (
    id             uuid        primary key,
    name           varchar(120) not null unique,
    weekly_minutes integer     not null check (weekly_minutes >= 0),
    status         varchar(20) not null default 'ACTIVE',
    created_at     timestamptz not null,
    updated_at     timestamptz not null,
    version        bigint      not null default 0,
    constraint ck_work_patterns_status check (status in ('ACTIVE', 'INACTIVE'))
);

create table work_pattern_intervals (
    id              uuid    primary key,
    work_pattern_id uuid    not null references work_patterns (id) on delete cascade,
    day_of_week     integer not null check (day_of_week between 1 and 7),
    position        integer not null check (position in (1, 2)),
    start_time      time    not null,
    end_time        time    not null,
    constraint ck_wpi_times check (start_time < end_time),
    constraint uq_wpi_day_pos unique (work_pattern_id, day_of_week, position)
);

create table schedule_assignments (
    id              uuid        primary key,
    employee_id     uuid        not null references employees (id),
    work_pattern_id uuid        not null references work_patterns (id),
    valid_from      date        not null,
    valid_to        date,
    created_at      timestamptz not null,
    updated_at      timestamptz not null,
    version         bigint      not null default 0,
    constraint ck_sa_dates check (valid_to is null or valid_from <= valid_to),
    constraint ex_schedule_assignments_overlap exclude using gist (
        employee_id with =,
        daterange(valid_from, coalesce(valid_to, 'infinity'::date), '[]') with &&
    )
);

create index ix_schedule_assignments_employee on schedule_assignments (employee_id, valid_from desc);

create table calendar_entries (
    id         uuid         primary key,
    entry_date date         not null,
    name       varchar(160) not null,
    state      varchar(20)  not null default 'ACTIVE',
    created_at timestamptz  not null,
    updated_at timestamptz  not null,
    version    bigint       not null default 0,
    constraint ck_calendar_entries_state check (state in ('ACTIVE', 'WITHDRAWN'))
);

create unique index uq_calendar_entries_active_date on calendar_entries (entry_date) where state = 'ACTIVE';

create table schedule_exceptions (
    id             uuid         primary key,
    employee_id    uuid         not null references employees (id),
    exception_date date         not null,
    intervals      jsonb        not null default '[]',
    reason         varchar(500) not null,
    active         boolean      not null default true,
    created_by     uuid         references users (id),
    created_at     timestamptz  not null,
    updated_at     timestamptz  not null
);

create unique index uq_schedule_exceptions_active on schedule_exceptions (employee_id, exception_date) where active = true;

create table attendance_events (
    id          uuid        primary key,
    employee_id uuid        not null references employees (id),
    work_date   date        not null,
    type        varchar(10) not null,
    occurred_at timestamptz not null,
    created_at  timestamptz not null,
    constraint ck_attendance_events_type check (type in ('IN', 'OUT')),
    constraint uq_attendance_events_emp_date_type unique (employee_id, work_date, type)
);

revoke update, delete, truncate on attendance_events from ${app_user};

create table attendance_days (
    id                 uuid        primary key,
    employee_id        uuid        not null references employees (id),
    work_date          date        not null,
    effective_in       timestamptz,
    effective_out      timestamptz,
    late_grace_minutes integer     not null default 10,
    source             varchar(20) not null,
    created_at         timestamptz not null,
    updated_at         timestamptz not null,
    version            bigint      not null default 0,
    constraint ck_attendance_days_source check (source in ('EVENTS', 'CORRECTION')),
    constraint uq_attendance_days_emp_date unique (employee_id, work_date)
);

create index ix_attendance_days_date on attendance_days (work_date);

create table attendance_corrections (
    id              uuid         primary key,
    employee_id     uuid         not null references employees (id),
    work_date       date         not null,
    kind            varchar(20)  not null,
    old_in          timestamptz,
    old_out         timestamptz,
    new_in          timestamptz,
    new_out         timestamptz,
    no_attendance   boolean      not null default false,
    reason          varchar(500) not null,
    state           varchar(20)  not null default 'PENDING',
    decided_by      uuid         references users (id),
    decided_at      timestamptz,
    decision_reason varchar(500),
    takeover_reason varchar(500),
    submitted_at    timestamptz  not null,
    updated_at      timestamptz  not null,
    version         bigint       not null default 0,
    constraint ck_ac_kind check (kind in ('REQUEST', 'DIRECT')),
    constraint ck_ac_state check (state in ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN'))
);

create unique index uq_attendance_corrections_pending on attendance_corrections (employee_id, work_date) where state = 'PENDING';
create index ix_attendance_corrections_emp on attendance_corrections (employee_id, work_date desc);

-- Overtime requests (ATT-06, kept extra #4)
create table overtime_requests (
    id              uuid          primary key,
    employee_id     uuid          not null references employees (id),
    work_date       date          not null,
    start_time      time          not null,
    end_time        time          not null,
    hours           numeric(5, 2) not null check (hours > 0 and hours <= 12),
    reason          varchar(500)  not null,
    status          varchar(20)   not null default 'PENDING',
    decided_by      uuid          references users (id),
    decided_at      timestamptz,
    decision_reason varchar(500),
    takeover_reason varchar(500),
    created_at      timestamptz   not null,
    updated_at      timestamptz   not null,
    version         bigint        not null default 0,
    constraint ck_ot_times check (start_time < end_time),
    constraint ck_ot_status check (status in ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'))
);

create index ix_overtime_requests_emp_date on overtime_requests (employee_id, work_date desc);
