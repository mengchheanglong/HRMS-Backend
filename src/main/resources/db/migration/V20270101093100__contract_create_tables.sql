-- Contract metadata with non-overlapping CURRENT contracts per employee (FR-HRMS-04-01 to 04-04).

create extension if not exists btree_gist;

create table contracts (
    id                   uuid        primary key,
    employee_id          uuid        not null references employees (id),
    appointment_id       uuid        not null references appointments (id),
    contract_type        varchar(40) not null,
    start_date           date        not null,
    end_date             date,
    state                varchar(20) not null default 'DRAFT',
    renewal_status       varchar(20) not null default 'NOT_STARTED',
    previous_contract_id uuid        unique references contracts (id),
    document_id          uuid        references documents (id),
    end_reason           varchar(500),
    created_at           timestamptz not null,
    updated_at           timestamptz not null,
    version              bigint      not null default 0,
    constraint ck_contracts_state check (state in ('DRAFT', 'CURRENT', 'SUPERSEDED', 'ENDED', 'DISCARDED')),
    constraint ck_contracts_renewal check (renewal_status in ('NOT_STARTED', 'IN_REVIEW', 'RENEWED', 'NOT_RENEWED')),
    constraint ck_contracts_dates check (end_date is null or start_date <= end_date),
    constraint ex_contracts_current_overlap exclude using gist (
        employee_id with =,
        daterange(start_date, coalesce(end_date, 'infinity'::date), '[]') with &&
    ) where (state = 'CURRENT')
);

create index ix_contracts_employee on contracts (employee_id, state);
create index ix_contracts_expiring on contracts (end_date) where state = 'CURRENT' and end_date is not null;
