-- After employment has converted the statuses.

alter table employees
    alter column external_id set not null,
    add constraint uq_employees_external_id unique (external_id),
    add constraint fk_employees_department foreign key (department_id) references departments (id),
    add constraint fk_employees_position foreign key (position_id) references positions (id),
    add constraint ck_employees_record_state check (record_state in ('DRAFT', 'REGISTERED', 'DISCARDED')),
    add constraint ck_employees_status check (status in ('ACTIVE', 'INACTIVE', 'SEPARATED')),
    add constraint ck_employees_registered_status check
        ((record_state = 'REGISTERED') = (status is not null) and (status is null) = (status_effective_date is null));
create index ix_employees_department_id on employees (department_id);
create index ix_employees_position_id on employees (position_id);
