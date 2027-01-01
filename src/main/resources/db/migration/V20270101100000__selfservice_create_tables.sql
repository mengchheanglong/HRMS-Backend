-- HR service requests (FR-HRMS-14-01 to 14-04).

create table hr_requests (
    id              uuid          primary key,
    external_id     varchar(64)   not null unique,
    request_key     uuid          not null,
    employee_id     uuid          not null references employees (id),
    category        varchar(30)   not null,
    subject         varchar(160)  not null,
    details         varchar(4000) not null,
    state           varchar(20)   not null default 'SUBMITTED',
    assigned_to     uuid          references users (id),
    takeover_reason varchar(500),
    response_text   varchar(4000),
    document_id     uuid          references documents (id),
    decision_reason varchar(500),
    created_at      timestamptz   not null,
    review_started_at timestamptz,
    closed_at       timestamptz,
    updated_at      timestamptz   not null,
    version         bigint        not null default 0,
    constraint ck_hr_requests_category check (category in ('CONFIRMATION_LETTER', 'PROFILE_CORRECTION', 'OTHER_HR')),
    constraint ck_hr_requests_state check (state in ('SUBMITTED', 'IN_REVIEW', 'COMPLETED', 'REJECTED', 'WITHDRAWN')),
    constraint uq_hr_requests_emp_key unique (employee_id, request_key)
);

create index ix_hr_requests_emp on hr_requests (employee_id, created_at desc);
create index ix_hr_requests_state on hr_requests (state, created_at desc);
