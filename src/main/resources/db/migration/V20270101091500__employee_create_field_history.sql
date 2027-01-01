-- Append-only field history for employee work and restricted fields. docs/features/employee.md

create table employee_field_history (
    id             uuid        primary key,
    employee_id    uuid        not null,
    field          varchar(80) not null,
    old_value      text,
    new_value      text,
    effective_date date        not null,
    reason         varchar(500),
    revision       bigint      not null,
    created_at     timestamptz not null,
    created_by     uuid,
    constraint fk_employee_field_history_employee foreign key (employee_id) references employees (id)
);

create index ix_employee_field_history_employee_id on employee_field_history (employee_id, created_at desc);

revoke update, delete, truncate on employee_field_history from ${app_user};
