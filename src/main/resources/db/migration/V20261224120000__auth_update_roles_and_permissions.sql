-- Roles and the permission matrix of docs/security.md, sections 3 and 4. Accounts keep the renamed role they had.

update roles set code = 'TECH_OPERATOR', name = 'Technical operator',
    description = 'Accounts, technical settings and logs. No HR records.' where code = 'SYSTEM_ADMIN';
update roles set code = 'HR_OFFICER', name = 'HR officer',
    description = 'HR work for every employee except themselves.' where code = 'HR_ADMIN';
update roles set code = 'SUPERVISOR', name = 'Supervisor',
    description = 'Work data and decisions of current direct reports.' where code = 'DEPARTMENT_MANAGER';
update roles set code = 'LEADERSHIP_VIEWER', name = 'Leadership viewer',
    description = 'Combined figures only, without names.' where code = 'MANAGEMENT';

insert into roles (id, code, name, description) values
    (gen_random_uuid(), 'HR_CONTRACT', 'HR: contracts', 'Contract metadata. Only together with HR officer.'),
    (gen_random_uuid(), 'HR_RESTRICTED', 'HR: restricted data',
     'Private contact, restricted documents and confidential leave. Only together with HR officer.'),
    (gen_random_uuid(), 'HR_SETUP', 'HR: setup',
     'Leave types, balances, work calendar and HR policy values. Only together with HR officer.');

-- An HR administrator could do all of this before.
insert into user_roles (user_id, role_id)
select ur.user_id, addon.id
from user_roles ur
join roles r on r.id = ur.role_id and r.code = 'HR_OFFICER'
cross join roles addon
where addon.code in ('HR_CONTRACT', 'HR_RESTRICTED', 'HR_SETUP');

delete from role_permissions;
delete from permissions where code in ('employee:read:department', 'employee-document:manage', 'contract:read:all',
    'contract:write', 'attendance:read:department', 'leave:read:department', 'leave:decide:department',
    'document-request:manage', 'report:workforce', 'report:operations:all', 'report:operations:department',
    'report:operations:aggregate', 'audit:read');

insert into permissions (id, code)
select gen_random_uuid(), code
from unnest(array['employee:restricted', 'employment:write', 'contract:manage', 'document:manage',
    'document:restricted', 'attendance:read:team', 'attendance:decide:team', 'leave:read:team', 'leave:decide:team',
    'leave:confidential', 'team:read', 'hr-request:manage', 'reminder:read', 'report:hr', 'report:aggregate',
    'integration:read', 'integration:read:log', 'audit:read:business', 'audit:read:technical']) as code;

insert into role_permissions (role_id, permission_id)
select r.id, p.id
from (values
    ('TECH_OPERATOR', array['user:manage', 'role:assign', 'employee:lookup', 'integration:read',
        'integration:read:log', 'setting:system', 'audit:read:technical']),
    ('HR_OFFICER', array['employee:lookup', 'employee:read:all', 'employee:write', 'organization:write',
        'employment:write', 'document:manage', 'schedule:manage', 'attendance:read:all', 'attendance:correct',
        'leave:read:all', 'leave:decide:all', 'leave:cancel-approved', 'hr-request:manage', 'reminder:read',
        'report:hr', 'integration:read', 'audit:read:business']),
    ('HR_CONTRACT', array['contract:manage']),
    ('HR_RESTRICTED', array['employee:restricted', 'document:restricted', 'leave:confidential']),
    ('HR_SETUP', array['calendar:manage', 'leave-type:manage', 'leave-balance:adjust', 'setting:hr']),
    ('SUPERVISOR', array['attendance:read:team', 'attendance:decide:team', 'leave:read:team', 'leave:decide:team',
        'team:read']),
    ('LEADERSHIP_VIEWER', array['report:aggregate']),
    -- Extras
    ('HR_OFFICER', array['announcement:manage', 'recruitment:manage', 'lifecycle:manage', 'performance:manage',
        'training:manage', 'benefit:manage', 'benefit:read', 'overtime:decide:all', 'promotion:request:all',
        'promotion:decide']),
    ('SUPERVISOR', array['overtime:decide:department', 'promotion:request:department',
        'performance:review:department']),
    ('PAYROLL_OFFICER', array['employee:lookup', 'benefit:read', 'compensation:manage', 'payroll:manage',
        'promotion:salary-review', 'setting:payroll', 'report:payroll']),
    ('PAYROLL_REPORT_VIEWER', array['report:payroll'])
) as matrix (role_code, codes)
cross join unnest(matrix.codes) as permission_code
join roles r on r.code = matrix.role_code
join permissions p on p.code = permission_code;

alter table users add column external_id varchar(64);
update users set external_id = 'usr_' || replace(gen_random_uuid()::text, '-', '');
alter table users alter column external_id set not null;
alter table users add constraint uq_users_external_id unique (external_id);
