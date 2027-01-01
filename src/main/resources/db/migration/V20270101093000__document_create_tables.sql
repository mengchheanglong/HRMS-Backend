-- Employee documents and versioned file metadata (FR-HRMS-05-01 to 05-04).

create table documents (
    id               uuid         primary key,
    employee_id      uuid         not null references employees (id),
    title            varchar(160) not null,
    category         varchar(30)  not null,
    classification   varchar(20)  not null,
    employee_visible boolean      not null default false,
    state            varchar(20)  not null default 'AVAILABLE',
    withdraw_reason  varchar(500),
    created_at       timestamptz  not null,
    updated_at       timestamptz  not null,
    version          bigint       not null default 0,
    constraint ck_documents_category check (category in ('QUALIFICATION', 'CERTIFICATE', 'EMPLOYMENT', 'CONTRACT', 'HR_RESPONSE')),
    constraint ck_documents_classification check (classification in ('STANDARD', 'RESTRICTED')),
    constraint ck_documents_state check (state in ('AVAILABLE', 'WITHDRAWN')),
    constraint ck_documents_contract_class check (
        category <> 'CONTRACT' or (classification = 'RESTRICTED' and employee_visible = false)
    )
);

create index ix_documents_employee on documents (employee_id, state);

create table document_versions (
    id             uuid         primary key,
    document_id    uuid         not null references documents (id),
    version_number integer      not null check (version_number >= 1),
    storage_key    varchar(255) not null unique,
    file_name      varchar(160) not null,
    content_type   varchar(100) not null,
    size_bytes     bigint       not null check (size_bytes > 0),
    sha256         varchar(64)  not null,
    uploaded_by    uuid         references users (id),
    uploaded_at    timestamptz  not null,
    constraint uq_document_versions_num unique (document_id, version_number)
);

create index ix_document_versions_doc on document_versions (document_id, version_number desc);
