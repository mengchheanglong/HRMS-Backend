-- Academic profiles: lecturer ranks, degrees, subjects, certifications (ACAD-01 to ACAD-04).

create table academic_profiles (
    id              uuid        primary key,
    employee_id     uuid        not null references employees (id),
    lecturer_rank   varchar(40) not null,
    employment_type varchar(40) not null,
    effective_from  date        not null,
    effective_to    date,
    created_at      timestamptz not null,
    updated_at      timestamptz not null,
    version         bigint      not null default 0,
    constraint ck_ap_rank check (lecturer_rank in (
        'ASSISTANT_LECTURER', 'LECTURER', 'SENIOR_LECTURER',
        'ASSISTANT_PROFESSOR', 'ASSOCIATE_PROFESSOR', 'PROFESSOR')),
    constraint ck_ap_dates check (effective_to is null or effective_from <= effective_to)
);

create index ix_academic_profiles_emp on academic_profiles (employee_id, effective_from desc);

create table academic_degrees (
    id              uuid         primary key,
    employee_id     uuid         not null references employees (id),
    level           varchar(30)  not null,
    title           varchar(160) not null,
    field           varchar(160) not null,
    institution     varchar(160) not null,
    graduation_year integer      not null check (graduation_year >= 1950),
    is_highest      boolean      not null default false,
    created_at      timestamptz  not null,
    updated_at      timestamptz  not null,
    version         bigint       not null default 0,
    constraint ck_ad_level check (level in ('ASSOCIATE', 'BACHELOR', 'MASTER', 'DOCTORATE', 'OTHER'))
);

create unique index uq_academic_degrees_highest on academic_degrees (employee_id) where is_highest = true;
create index ix_academic_degrees_emp on academic_degrees (employee_id);

create table subjects (
    id         uuid         primary key,
    code       varchar(40)  not null unique,
    name       varchar(160) not null,
    active     boolean      not null default true,
    created_at timestamptz  not null,
    updated_at timestamptz  not null,
    version    bigint       not null default 0
);

create table employee_subjects (
    employee_id uuid not null references employees (id),
    subject_id  uuid not null references subjects (id),
    primary key (employee_id, subject_id)
);

create table certifications (
    id          uuid         primary key,
    employee_id uuid         not null references employees (id),
    name        varchar(160) not null,
    issuer      varchar(160) not null,
    issued_on   date         not null,
    expires_on  date,
    document_id uuid         references documents (id),
    created_at  timestamptz  not null,
    updated_at  timestamptz  not null,
    version     bigint       not null default 0,
    constraint ck_cert_dates check (expires_on is null or issued_on <= expires_on)
);

create index ix_certifications_emp on certifications (employee_id, expires_on);
