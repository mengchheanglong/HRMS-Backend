-- Lifecycle: onboarding/offboarding templates, checklists, tasks, departures, and equipment (LIFE-01 to LIFE-05).

create table checklist_templates (
    id         uuid         primary key,
    name       varchar(160) not null,
    type       varchar(20)  not null,
    is_default boolean      not null default false,
    active     boolean      not null default true,
    created_at timestamptz  not null,
    updated_at timestamptz  not null,
    version    bigint       not null default 0,
    constraint ck_ct_type check (type in ('ONBOARDING', 'OFFBOARDING'))
);

create unique index uq_checklist_templates_default on checklist_templates (type) where is_default = true;

create table checklist_template_items (
    id               uuid         primary key,
    template_id      uuid         not null references checklist_templates (id) on delete cascade,
    position         integer      not null check (position >= 1),
    title            varchar(160) not null,
    category         varchar(20)  not null,
    default_assignee varchar(20)  not null,
    due_offset_days  integer      not null,
    constraint ck_cti_category check (category in ('DOCUMENT', 'ORIENTATION', 'EQUIPMENT', 'ACCESS', 'CLEARANCE', 'OTHER')),
    constraint ck_cti_assignee check (default_assignee in ('EMPLOYEE', 'MANAGER', 'HR', 'SYSTEM_ADMIN'))
);

create table checklists (
    id           uuid        primary key,
    employee_id  uuid        not null references employees (id),
    type         varchar(20) not null,
    template_id  uuid        references checklist_templates (id),
    start_date   date        not null,
    status       varchar(20) not null default 'IN_PROGRESS',
    completed_at timestamptz,
    created_at   timestamptz not null,
    updated_at   timestamptz not null,
    version      bigint      not null default 0,
    constraint ck_cl_type check (type in ('ONBOARDING', 'OFFBOARDING')),
    constraint ck_cl_status check (status in ('IN_PROGRESS', 'COMPLETED', 'CANCELLED'))
);

create unique index uq_checklists_in_progress on checklists (employee_id, type) where status = 'IN_PROGRESS';

create table checklist_tasks (
    id               uuid         primary key,
    checklist_id     uuid         not null references checklists (id) on delete cascade,
    position         integer      not null check (position >= 1),
    title            varchar(160) not null,
    category         varchar(20)  not null,
    assignee_user_id uuid         references users (id),
    due_date         date         not null,
    status           varchar(20)  not null default 'PENDING',
    completed_by     uuid         references users (id),
    completed_at     timestamptz,
    waive_reason     varchar(500),
    note             varchar(500),
    created_at       timestamptz  not null,
    updated_at       timestamptz  not null,
    version          bigint       not null default 0,
    constraint ck_task_category check (category in ('DOCUMENT', 'ORIENTATION', 'EQUIPMENT', 'ACCESS', 'CLEARANCE', 'OTHER')),
    constraint ck_task_status check (status in ('PENDING', 'COMPLETED', 'WAIVED'))
);

create index ix_checklist_tasks_assignee on checklist_tasks (assignee_user_id, status, due_date);

create table departures (
    id               uuid         primary key,
    employee_id      uuid         not null references employees (id),
    departure_date   date         not null,
    type             varchar(20)  not null,
    reason           varchar(500) not null,
    status           varchar(20)  not null default 'PLANNED',
    clearance_status varchar(20)  not null default 'PENDING',
    cleared_by       uuid         references users (id),
    cleared_at       timestamptz,
    checklist_id     uuid         references checklists (id),
    access_ended_at  timestamptz,
    created_at       timestamptz  not null,
    updated_at       timestamptz  not null,
    version          bigint       not null default 0,
    constraint ck_dep_type check (type in ('RESIGNATION', 'TERMINATION', 'CONTRACT_END')),
    constraint ck_dep_status check (status in ('PLANNED', 'COMPLETED', 'CANCELLED')),
    constraint ck_dep_clearance check (clearance_status in ('PENDING', 'CLEARED'))
);

create unique index uq_departures_planned on departures (employee_id) where status = 'PLANNED';

create table equipment_issues (
    id               uuid         primary key,
    employee_id      uuid         not null references employees (id),
    item_name        varchar(160) not null,
    serial_no        varchar(80),
    issued_on        date         not null,
    returned_on      date,
    return_condition varchar(160),
    note             varchar(500),
    created_at       timestamptz  not null,
    updated_at       timestamptz  not null,
    version          bigint       not null default 0
);

create index ix_equipment_issues_emp on equipment_issues (employee_id, returned_on);

-- Seed default ONBOARDING and OFFBOARDING templates
with onb as (
    insert into checklist_templates (id, name, type, is_default, active, created_at, updated_at, version)
    values (gen_random_uuid(), 'Standard Staff Onboarding', 'ONBOARDING', true, true, now(), now(), 0)
    returning id
)
insert into checklist_template_items (id, template_id, position, title, category, default_assignee, due_offset_days)
select gen_random_uuid(), onb.id, v.pos, v.title, v.cat, v.assignee, v.offset_days
from onb, (values
    (1, 'Provision HRMS & campus account', 'ACCESS', 'SYSTEM_ADMIN', 0),
    (2, 'Collect signed HR documentation', 'DOCUMENT', 'HR', 3),
    (3, 'Campus & department orientation', 'ORIENTATION', 'MANAGER', 5),
    (4, 'Issue work equipment', 'EQUIPMENT', 'HR', 2)
) as v(pos, title, cat, assignee, offset_days);

with off as (
    insert into checklist_templates (id, name, type, is_default, active, created_at, updated_at, version)
    values (gen_random_uuid(), 'Standard Staff Offboarding', 'OFFBOARDING', true, true, now(), now(), 0)
    returning id
)
insert into checklist_template_items (id, template_id, position, title, category, default_assignee, due_offset_days)
select gen_random_uuid(), off.id, v.pos, v.title, v.cat, v.assignee, v.offset_days
from off, (values
    (1, 'Hand over work and files', 'ORIENTATION', 'EMPLOYEE', -3),
    (2, 'Collect issued campus equipment', 'EQUIPMENT', 'HR', 0),
    (3, 'Verify account deactivation & clearance', 'CLEARANCE', 'HR', 0)
) as v(pos, title, cat, assignee, offset_days);
