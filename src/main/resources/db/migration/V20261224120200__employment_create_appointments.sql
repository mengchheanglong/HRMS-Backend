-- Appointments and status history. docs/features/employment.md

create table appointments (
    id                   uuid primary key,
    employee_id          uuid        not null,
    appointment_type     varchar(40) not null,
    department_id        uuid,
    position_id          uuid        not null,
    start_date           date        not null,
    end_date             date,
    probation_end_date   date,
    state                varchar(40) not null,
    reason               varchar(500),
    promotion_request_id uuid, -- Extra: the promotion module adds the foreign key with its table.
    created_at           timestamptz not null,
    created_by           uuid,
    updated_at           timestamptz not null,
    updated_by           uuid,
    version              bigint      not null,
    constraint uq_appointments_promotion_request_id unique (promotion_request_id),
    constraint fk_appointments_employee foreign key (employee_id) references employees (id),
    constraint fk_appointments_department foreign key (department_id) references departments (id),
    constraint fk_appointments_position foreign key (position_id) references positions (id),
    constraint ck_appointments_type check (appointment_type in ('FULL_TIME', 'PART_TIME', 'TEMPORARY')),
    constraint ck_appointments_state check (state in ('PLANNED', 'CURRENT', 'ENDED', 'CANCELLED')),
    constraint ck_appointments_end check (end_date >= start_date),
    constraint ck_appointments_probation check (probation_end_date >= start_date)
);
create unique index uq_appointments_current on appointments (employee_id) where state = 'CURRENT';
create index ix_appointments_employee_id on appointments (employee_id);
create index ix_appointments_department_id on appointments (department_id);
create index ix_appointments_position_id on appointments (position_id);

insert into appointments (id, employee_id, appointment_type, department_id, position_id, start_date, end_date, state,
    reason, promotion_request_id, created_at, created_by, updated_at, updated_by, version)
select a.id, a.employee_id, case e.employment_type when 'INTERN' then 'TEMPORARY' else e.employment_type end,
    a.department_id, a.position_id, a.effective_from,
    coalesce(a.effective_to, case when e.departure_date >= a.effective_from then e.departure_date end),
    case when a.effective_from > current_date then 'PLANNED'
         when a.effective_to < current_date or e.status not in ('ACTIVE', 'SUSPENDED', 'INACTIVE') then 'ENDED'
         else 'CURRENT' end,
    a.reason, a.promotion_request_id, a.created_at, a.created_by, a.updated_at, a.updated_by, a.version
from employee_assignments a join employees e on e.id = a.employee_id;

create table employment_status_history (
    id                uuid primary key,
    employee_id       uuid        not null,
    from_status       varchar(40),
    to_status         varchar(40) not null,
    effective_date    date        not null,
    reason            varchar(500),
    employee_revision bigint      not null,
    created_at        timestamptz not null,
    created_by        uuid,
    constraint uq_employment_status_history_employee_id_revision unique (employee_id, employee_revision),
    constraint fk_employment_status_history_employee foreign key (employee_id) references employees (id),
    constraint ck_employment_status_history_to_status check (to_status in ('ACTIVE', 'INACTIVE', 'SEPARATED'))
);
revoke update, delete, truncate on employment_status_history from ${app_user};

-- Three statuses instead of six. The history keeps the earlier word.
insert into employment_status_history (id, employee_id, to_status, effective_date, reason, employee_revision, created_at)
select gen_random_uuid(), id,
    case when status = 'ACTIVE' then 'ACTIVE' when status in ('SUSPENDED', 'INACTIVE') then 'INACTIVE'
         else 'SEPARATED' end,
    status_effective_date, 'Taken over from status ' || status, revision, now()
from employees;
update employees set status = case when status in ('SUSPENDED', 'INACTIVE') then 'INACTIVE' else 'SEPARATED' end
where status <> 'ACTIVE';
