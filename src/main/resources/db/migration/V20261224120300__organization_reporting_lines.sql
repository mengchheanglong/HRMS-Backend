-- Reporting lines replace assignments, and positions stand on their own. docs/features/organization.md

create table reporting_lines (
    id                     uuid primary key,
    employee_id            uuid        not null,
    supervisor_employee_id uuid        not null,
    started_on             date        not null,
    ended_on               date,
    reason                 varchar(500),
    created_at             timestamptz not null,
    created_by             uuid,
    updated_at             timestamptz not null,
    updated_by             uuid,
    version                bigint      not null,
    constraint fk_reporting_lines_employee foreign key (employee_id) references employees (id),
    constraint fk_reporting_lines_supervisor foreign key (supervisor_employee_id) references employees (id),
    constraint ck_reporting_lines_not_self check (supervisor_employee_id <> employee_id),
    constraint ck_reporting_lines_dates check (ended_on >= started_on)
);
create unique index uq_reporting_lines_open on reporting_lines (employee_id) where ended_on is null;
create index ix_reporting_lines_employee_id on reporting_lines (employee_id);
create index ix_reporting_lines_supervisor_employee_id on reporting_lines (supervisor_employee_id);

-- The approver decided until now, or else the manager of the unit.
insert into reporting_lines (id, employee_id, supervisor_employee_id, started_on, reason, created_at, updated_at, version)
select gen_random_uuid(), a.employee_id, coalesce(a.approver_employee_id, d.manager_employee_id), a.effective_from,
    'Taken over from the assignment', now(), now(), 0
from employee_assignments a join departments d on d.id = a.department_id
where a.effective_from <= current_date and (a.effective_to is null or a.effective_to >= current_date)
  and coalesce(a.approver_employee_id, d.manager_employee_id) <> a.employee_id;

-- Copied to appointments and reporting_lines above.
drop table employee_assignments;

alter table departments
    alter column code type varchar(40),
    add column external_id     varchar(64),
    add column status          varchar(40) not null default 'ACTIVE',
    add column revision        bigint      not null default 1,
    add column wire_updated_at timestamptz not null default now();
update departments set
    external_id = 'org_' || replace(gen_random_uuid()::text, '-', ''),
    status = case when archived_at is null then 'ACTIVE' else 'INACTIVE' end;
alter table departments
    alter column external_id set not null,
    drop column archived_at,
    drop constraint uq_departments_code,
    add constraint uq_departments_external_id unique (external_id),
    add constraint ck_departments_status check (status in ('ACTIVE', 'INACTIVE'));
create unique index uq_departments_code on departments (lower(code));
comment on column departments.manager_employee_id is 'Not used: reporting_lines decides who supervises whom';

alter table positions
    add column code   varchar(40),
    add column status varchar(40) not null default 'ACTIVE';
update positions p set
    code = 'POS-' || lpad(numbered.n::text, 4, '0'),
    status = case when p.archived_at is null then 'ACTIVE' else 'INACTIVE' end
from (select id, row_number() over (order by created_at, id) as n from positions) numbered
where numbered.id = p.id;
alter table positions
    alter column code set not null,
    drop constraint uq_positions_department_id_title,
    drop constraint uq_positions_id_department_id,
    drop column department_id,
    drop column archived_at,
    add constraint ck_positions_status check (status in ('ACTIVE', 'INACTIVE'));
create unique index uq_positions_code on positions (lower(code));
