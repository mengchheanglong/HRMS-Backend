-- Tables that every module depends on. Ownership: docs/module-ownership.md, section 2.

create extension if not exists btree_gist;
create extension if not exists pg_trgm;

-- The application signs in as ${app_user}, which owns nothing. Later tables get the same rights.
grant usage on schema public to ${app_user};
alter default privileges in schema public grant select, insert, update, delete on tables to ${app_user};
alter default privileges in schema public grant usage, select on sequences to ${app_user};

-- organization --------------------------------------------------------------

create table departments (
    id                  uuid primary key,
    code                varchar(20)  not null,
    name                varchar(160) not null,
    description         text,
    parent_id           uuid,
    manager_employee_id uuid,
    archived_at         timestamptz,
    created_at          timestamptz  not null,
    created_by          uuid,
    updated_at          timestamptz  not null,
    updated_by          uuid,
    version             bigint       not null,
    constraint uq_departments_code unique (code),
    constraint fk_departments_parent foreign key (parent_id) references departments (id),
    constraint ck_departments_not_own_parent check (parent_id <> id)
);
create index ix_departments_parent_id on departments (parent_id);
create index ix_departments_manager_employee_id on departments (manager_employee_id);

create table positions (
    id              uuid primary key,
    department_id   uuid         not null,
    title           varchar(160) not null,
    job_description text,
    archived_at     timestamptz,
    created_at      timestamptz  not null,
    created_by      uuid,
    updated_at      timestamptz  not null,
    updated_by      uuid,
    version         bigint       not null,
    constraint uq_positions_department_id_title unique (department_id, title),
    -- Lets assignments prove that the position belongs to the department.
    constraint uq_positions_id_department_id unique (id, department_id),
    constraint fk_positions_department foreign key (department_id) references departments (id)
);

-- employee ------------------------------------------------------------------

create sequence employee_staff_no_seq;

create table employees (
    id              uuid primary key,
    staff_no        varchar(20)  not null,
    full_name       varchar(160) not null,
    khmer_name      varchar(160),
    gender          varchar(40),
    date_of_birth   date,
    work_email      varchar(160),
    personal_email  varchar(160),
    phone           varchar(20)  not null,
    address         varchar(500),
    hire_date       date         not null,
    departure_date  date,
    employment_type varchar(40)  not null,
    status          varchar(40)  not null,
    created_at      timestamptz  not null,
    created_by      uuid,
    updated_at      timestamptz  not null,
    updated_by      uuid,
    version         bigint       not null,
    constraint uq_employees_staff_no unique (staff_no),
    constraint ck_employees_gender check (gender in ('FEMALE', 'MALE', 'OTHER')),
    constraint ck_employees_employment_type check (employment_type in ('FULL_TIME', 'PART_TIME', 'TEMPORARY', 'INTERN')),
    constraint ck_employees_status check (status in
        ('ACTIVE', 'SUSPENDED', 'RESIGNED', 'TERMINATED', 'CONTRACT_ENDED', 'INACTIVE')),
    constraint ck_employees_departure_after_hire check (departure_date >= hire_date)
);
create unique index uq_employees_work_email on employees (lower(work_email));
create index ix_employees_status on employees (status);
create index ix_employees_full_name on employees using gin (full_name gin_trgm_ops);
create index ix_employees_khmer_name on employees using gin (khmer_name gin_trgm_ops);

alter table departments
    add constraint fk_departments_manager foreign key (manager_employee_id) references employees (id);

create table employee_assignments (
    id                   uuid primary key,
    employee_id          uuid        not null,
    department_id        uuid        not null,
    position_id          uuid        not null,
    approver_employee_id uuid,
    effective_from       date        not null,
    effective_to         date,
    reason               varchar(500),
    promotion_request_id uuid, -- The promotion module adds the foreign key with its table.
    created_at           timestamptz not null,
    created_by           uuid,
    updated_at           timestamptz not null,
    updated_by           uuid,
    version              bigint      not null,
    constraint uq_employee_assignments_promotion_request_id unique (promotion_request_id),
    constraint fk_employee_assignments_employee foreign key (employee_id) references employees (id),
    constraint fk_employee_assignments_department foreign key (department_id) references departments (id),
    constraint fk_employee_assignments_position foreign key (position_id, department_id)
        references positions (id, department_id),
    constraint fk_employee_assignments_approver foreign key (approver_employee_id) references employees (id),
    constraint ck_employee_assignments_dates check (effective_to >= effective_from),
    constraint ck_employee_assignments_not_own_approver check (approver_employee_id <> employee_id),
    constraint ex_employee_assignments_overlap exclude using gist
        (employee_id with =, daterange(effective_from, effective_to, '[]') with &&)
);
create index ix_employee_assignments_department_id on employee_assignments (department_id);
create index ix_employee_assignments_position_id on employee_assignments (position_id);
create index ix_employee_assignments_approver_employee_id on employee_assignments (approver_employee_id);

-- auth ----------------------------------------------------------------------

create table users (
    id                   uuid primary key,
    username             varchar(60)  not null,
    email                varchar(160) not null,
    password_hash        varchar(200) not null,
    employee_id          uuid,
    status               varchar(40)  not null,
    must_change_password boolean      not null,
    failed_attempts      integer      not null default 0,
    locked_until         timestamptz,
    last_login_at        timestamptz,
    created_at           timestamptz  not null,
    created_by           uuid,
    updated_at           timestamptz  not null,
    updated_by           uuid,
    version              bigint       not null,
    constraint uq_users_employee_id unique (employee_id),
    constraint fk_users_employee foreign key (employee_id) references employees (id),
    constraint ck_users_status check (status in ('ACTIVE', 'DEACTIVATED'))
);
create unique index uq_users_username on users (lower(username));
create unique index uq_users_email on users (lower(email));

create table roles (
    id          uuid primary key,
    code        varchar(40)  not null,
    name        varchar(80)  not null,
    description varchar(200) not null,
    constraint uq_roles_code unique (code)
);

create table permissions (
    id   uuid primary key,
    code varchar(60) not null,
    constraint uq_permissions_code unique (code)
);

create table role_permissions (
    role_id       uuid not null,
    permission_id uuid not null,
    constraint pk_role_permissions primary key (role_id, permission_id),
    constraint fk_role_permissions_role foreign key (role_id) references roles (id),
    constraint fk_role_permissions_permission foreign key (permission_id) references permissions (id)
);
create index ix_role_permissions_permission_id on role_permissions (permission_id);

create table user_roles (
    user_id    uuid        not null,
    role_id    uuid        not null,
    created_at timestamptz not null default now(),
    created_by uuid,
    constraint pk_user_roles primary key (user_id, role_id),
    constraint fk_user_roles_user foreign key (user_id) references users (id),
    constraint fk_user_roles_role foreign key (role_id) references roles (id)
);
create index ix_user_roles_role_id on user_roles (role_id);

create table auth_sessions (
    id                  uuid primary key,
    user_id             uuid         not null,
    refresh_token_hash  varchar(64)  not null,
    previous_token_hash varchar(64),
    expires_at          timestamptz  not null,
    revoked_at          timestamptz,
    revoked_reason      varchar(40),
    user_agent          varchar(255),
    last_used_at        timestamptz  not null,
    created_at          timestamptz  not null,
    created_by          uuid,
    updated_at          timestamptz  not null,
    updated_by          uuid,
    version             bigint       not null,
    constraint uq_auth_sessions_refresh_token_hash unique (refresh_token_hash),
    constraint fk_auth_sessions_user foreign key (user_id) references users (id)
);
create index ix_auth_sessions_user_id on auth_sessions (user_id);
create index ix_auth_sessions_previous_token_hash on auth_sessions (previous_token_hash);

-- administration ------------------------------------------------------------

create table app_settings (
    id          uuid primary key,
    key         varchar(80)  not null,
    category    varchar(40)  not null,
    value_type  varchar(40)  not null,
    value       text         not null,
    description varchar(200) not null,
    created_at  timestamptz  not null,
    created_by  uuid,
    updated_at  timestamptz  not null,
    updated_by  uuid,
    version     bigint       not null,
    constraint uq_app_settings_key unique (key),
    constraint ck_app_settings_category check (category in ('SYSTEM', 'HR', 'PAYROLL')),
    constraint ck_app_settings_value_type check (value_type in ('TEXT', 'INTEGER', 'DECIMAL', 'BOOLEAN'))
);

create table audit_events (
    id                  uuid primary key,
    occurred_at         timestamptz not null,
    actor_user_id       uuid,
    actor_name          varchar(160),
    action              varchar(80) not null,
    record_type         varchar(80) not null,
    record_id           uuid        not null,
    subject_employee_id uuid,
    before              jsonb       not null,
    after               jsonb       not null,
    reason              text,
    request_id          varchar(64)
);
create index ix_audit_events_occurred_at on audit_events (occurred_at desc);
create index ix_audit_events_record_id on audit_events (record_id);
create index ix_audit_events_subject_employee_id on audit_events (subject_employee_id);
create index ix_audit_events_actor_user_id on audit_events (actor_user_id);

-- The audit log is append-only for the application (ADM-03).
revoke update, delete, truncate on audit_events from ${app_user};
