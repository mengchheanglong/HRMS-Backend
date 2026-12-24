-- Policy values and audit fields of docs/features/administration.md. A value that somebody changed stays as it is.

update app_settings set value = '60', updated_at = now() where key = 'contract.reminder-lead-days' and value = '30';
update app_settings set value = '10', updated_at = now() where key = 'attendance.late-grace-minutes' and value = '0';
update app_settings set value = '30', updated_at = now() where key = 'leave.max-backdate-days' and value = '7';
update app_settings set description = 'Used by: contract (POL-HRMS-06)' where key = 'contract.reminder-lead-days';
update app_settings set description = 'Used by: attendance (POL-HRMS-10)' where key = 'attendance.late-grace-minutes';
update app_settings set description = 'Used by: leave (POL-HRMS-17)' where key = 'leave.max-backdate-days';

insert into app_settings (id, key, category, value_type, value, description, created_at, updated_at, version) values
    (gen_random_uuid(), 'employment.reminder-lead-days', 'HR', 'INTEGER', '30', 'Used by: employment (POL-HRMS-27)', now(), now(), 0),
    (gen_random_uuid(), 'attendance.correction-window-days', 'HR', 'INTEGER', '14', 'Used by: attendance (POL-HRMS-11)', now(), now(), 0),
    (gen_random_uuid(), 'report.small-group-minimum', 'HR', 'INTEGER', '3', 'Used by: report (POL-HRMS-21)', now(), now(), 0),
    (gen_random_uuid(), 'report.export-max-rows', 'SYSTEM', 'INTEGER', '5000', 'Used by: report (POL-HRMS-22)', now(), now(), 0),
    (gen_random_uuid(), 'session.inactivity-minutes', 'SYSTEM', 'INTEGER', '30', 'Used by: auth (POL-HRMS-23)', now(), now(), 0),
    (gen_random_uuid(), 'file.max-size-mb', 'SYSTEM', 'INTEGER', '5', 'Used by: document (POL-HRMS-07)', now(), now(), 0);

alter table audit_events rename column request_id to correlation_id;
alter table audit_events
    add column actor_service   varchar(80),
    add column category        varchar(40),
    add column record_revision bigint,
    add column outcome         varchar(40) not null default 'SUCCESS',
    add column changes         jsonb       not null default '[]',
    add column reason_category varchar(80);
update audit_events set
    category = case when action like 'auth.%' then 'TECHNICAL' else 'BUSINESS' end,
    changes = coalesce((
        select jsonb_agg(jsonb_build_object('field', field, 'before', before -> field, 'after', after -> field))
        from (select jsonb_object_keys(before) as field union select jsonb_object_keys(after)) as fields), '[]');
alter table audit_events
    alter column category set not null,
    alter column outcome drop default,
    alter column changes drop default,
    -- Now in changes. Free-text reasons belong to the business record, not to the log.
    drop column before,
    drop column after,
    drop column reason,
    add constraint ck_audit_events_category check (category in ('BUSINESS', 'TECHNICAL')),
    add constraint ck_audit_events_outcome check (outcome in ('SUCCESS', 'DENIED', 'FAILED'));
create index ix_audit_events_correlation_id on audit_events (correlation_id);
