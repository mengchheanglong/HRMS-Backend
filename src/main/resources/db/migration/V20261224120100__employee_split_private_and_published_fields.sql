-- The published work fields stay in employees, private contact data moves to its own table. docs/features/employee.md

create table employee_private_profiles (
    id              uuid primary key,
    employee_id     uuid        not null,
    private_contact varchar(500),
    internal_note   varchar(500),
    created_at      timestamptz not null,
    created_by      uuid,
    updated_at      timestamptz not null,
    updated_by      uuid,
    version         bigint      not null,
    constraint uq_employee_private_profiles_employee_id unique (employee_id),
    constraint fk_employee_private_profiles_employee foreign key (employee_id) references employees (id)
);

insert into employee_private_profiles (id, employee_id, private_contact, created_at, updated_at, version)
select gen_random_uuid(), id, concat_ws(', ', phone, personal_email), now(), now(), 0 from employees;

alter table employees
    drop column phone,
    drop column personal_email,
    alter column staff_no type varchar(40),
    alter column work_email type varchar(254),
    -- A draft has neither yet; employment sets the status with the first appointment.
    alter column hire_date drop not null,
    alter column status drop not null,
    alter column employment_type drop not null,
    add column external_id           varchar(64),
    add column record_state          varchar(40) not null default 'REGISTERED',
    add column academic_scheduling   boolean     not null default false,
    add column department_id         uuid,
    add column position_id           uuid,
    add column position_title        varchar(160),
    add column status_effective_date date,
    add column revision              bigint      not null default 1,
    add column wire_updated_at       timestamptz not null default now();
alter table employees alter column record_state set default 'DRAFT';

update employees e set
    external_id = 'emp_' || replace(gen_random_uuid()::text, '-', ''),
    status_effective_date = coalesce(e.departure_date, e.hire_date);

-- The current assignment, or the last one of somebody who left.
update employees e set department_id = a.department_id, position_id = a.position_id, position_title = p.title
from (select distinct on (employee_id) employee_id, department_id, position_id from employee_assignments
      where effective_from <= current_date order by employee_id, effective_from desc) a
join positions p on p.id = a.position_id
where a.employee_id = e.id;

alter table employees drop constraint ck_employees_status;
alter table employees drop constraint uq_employees_staff_no;
create unique index uq_employees_staff_no on employees (lower(staff_no));

comment on column employees.gender is 'Not used and not to be used: docs/database.md, section 5';
comment on column employees.date_of_birth is 'Not used and not to be used: docs/database.md, section 5';
comment on column employees.address is 'Not used and not to be used: docs/database.md, section 5';
