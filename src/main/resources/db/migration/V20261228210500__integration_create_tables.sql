-- Service API snapshots, cursors and access log for AMS and LMS. docs/features/integration.md

create table integration_snapshots (
    id          uuid        primary key,
    snapshot_id varchar(64) not null,
    operation   varchar(40) not null,
    caller      varchar(80) not null,
    page_size   integer     not null,
    snapshot_at timestamptz not null,
    rows        jsonb       not null,
    constraint uq_integration_snapshots_snapshot_id unique (snapshot_id),
    constraint ck_integration_snapshots_operation check (operation in (
        'LIST_ORG_UNITS',
        'LIST_EMPLOYEE_DIRECTORY',
        'LIST_EMPLOYEE_STATUSES',
        'LIST_AVAILABILITY'
    )),
    constraint ck_integration_snapshots_page_size check (page_size between 1 and 100)
);

create index ix_integration_snapshots_caller_snapshot_at
    on integration_snapshots (caller, snapshot_at desc);
create index ix_integration_snapshots_snapshot_at
    on integration_snapshots (snapshot_at);

create table integration_cursors (
    id          uuid        primary key,
    token_hash  varchar(64) not null,
    snapshot_id varchar(64) not null,
    position    integer     not null,
    created_at  timestamptz not null,
    constraint uq_integration_cursors_token_hash unique (token_hash),
    constraint fk_integration_cursors_snapshot foreign key (snapshot_id)
        references integration_snapshots (snapshot_id) on delete cascade,
    constraint ck_integration_cursors_position check (position >= 0)
);

create index ix_integration_cursors_snapshot_id on integration_cursors (snapshot_id);

create table integration_access_log (
    id             uuid        primary key,
    occurred_at    timestamptz not null,
    caller         varchar(80),
    operation      varchar(80) not null,
    correlation_id varchar(64) not null,
    http_status    integer     not null,
    code           varchar(64),
    snapshot_id    varchar(64),
    record_count   integer     not null default 0,
    duration_ms    integer     not null
);

create index ix_integration_access_log_occurred_at on integration_access_log (occurred_at desc);
create index ix_integration_access_log_correlation_id on integration_access_log (correlation_id);
create index ix_integration_access_log_caller on integration_access_log (caller);
