-- Fictional people for dev and staging. Runs again whenever this file changes, so every insert must be repeatable.
-- Accounts have no usable password here; AccountInitializer sets DEMO_PASSWORD.
-- Each module adds its own R__demo_<number>_<module>.sql.

insert into departments (id, external_id, code, name, created_at, updated_at, version) values
    ('d0000000-0000-4000-8000-000000000001', 'org_dev0001', 'KIT', 'Kirirom Institute (Demo)', now(), now(), 0),
    ('d0000000-0000-4000-8000-000000000002', 'org_dev0002', 'HR',  'Human Resources', now(), now(), 0),
    ('d0000000-0000-4000-8000-000000000003', 'org_dev0003', 'FIN', 'Finance', now(), now(), 0),
    ('d0000000-0000-4000-8000-000000000004', 'org_dev0004', 'CS',  'Computer Science', now(), now(), 0)
on conflict do nothing;
update departments set parent_id = 'd0000000-0000-4000-8000-000000000001'
where code in ('HR', 'FIN', 'CS') and parent_id is null;

insert into positions (id, code, title, created_at, updated_at, version) values
    ('b0000000-0000-4000-8000-000000000001', 'DEV-1', 'Director', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000002', 'DEV-2', 'IT Administrator', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000003', 'DEV-3', 'HR Manager', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000004', 'DEV-4', 'HR Officer', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000005', 'DEV-5', 'Payroll Officer', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000006', 'DEV-6', 'Accountant', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000007', 'DEV-7', 'Head of Department', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000008', 'DEV-8', 'Lecturer', now(), now(), 0)
on conflict do nothing;

create temporary table demo_people on commit drop as
select * from (values
    (1,  'Demo Admin',       'អ្នកគ្រប់គ្រង សាកល្បង', 'admin',      'FULL_TIME', 'KIT', 2, 'TECH_OPERATOR'),
    (2,  'Demo Hr',          null,                     'hr',         'FULL_TIME', 'HR',  3, 'HR_OFFICER'),
    (3,  'Demo Manager',     null,                     'manager',    'FULL_TIME', 'CS',  7, 'SUPERVISOR'),
    (4,  'Demo Payroll',     null,                     'payroll',    'FULL_TIME', 'FIN', 5, 'PAYROLL_OFFICER'),
    (5,  'Demo Employee',    'បុគ្គលិក សាកល្បង',       'employee',   'FULL_TIME', 'CS',  8, 'EMPLOYEE'),
    (6,  'Demo Director',    null,                     'management', 'FULL_TIME', 'KIT', 1, 'LEADERSHIP_VIEWER'),
    (7,  'Demo Officer',     null,                     'officer',    'FULL_TIME', 'HR',  4, 'HR_OFFICER'),
    (8,  'Demo Accountant',  null,                     'finance',    'FULL_TIME', 'FIN', 6, 'PAYROLL_REPORT_VIEWER'),
    (9,  'Sample Lecturer',  null,                     null,         'PART_TIME', 'CS',  8, null),
    (10, 'Sample Intern',    null,                     null,         'INTERN',    'CS',  8, null)
) as p (n, full_name, khmer_name, username, employment_type, department_code, position_n, role_code);

insert into employees (id, external_id, staff_no, full_name, khmer_name, work_email, hire_date, employment_type,
                       record_state, department_id, position_id, position_title, status, status_effective_date,
                       created_at, updated_at, version)
select ('e0000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, 'emp_dev' || lpad(n::text, 4, '0'),
       'KIT-' || lpad(n::text, 6, '0'), full_name, khmer_name, coalesce(username, 'sample' || n) || '@hrms.example',
       date '2025-01-06', employment_type, 'REGISTERED', d.id, o.id, o.title, 'ACTIVE', date '2025-01-06',
       now(), now(), 0
from demo_people p
join departments d on d.code = p.department_code
join positions o on o.id = ('b0000000-0000-4000-8000-' || lpad(p.position_n::text, 12, '0'))::uuid
on conflict do nothing;
select setval('employee_staff_no_seq', greatest(10, (select last_value from employee_staff_no_seq)));

insert into employee_private_profiles (id, employee_id, private_contact, created_at, updated_at, version)
select gen_random_uuid(), ('e0000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid,
       '0120000' || lpad(n::text, 2, '0'), now(), now(), 0
from demo_people
on conflict do nothing;

insert into appointments (id, employee_id, appointment_type, department_id, position_id, start_date, state, reason,
                          created_at, updated_at, version)
select ('a0000000-0000-4000-8000-' || lpad(p.n::text, 12, '0'))::uuid, e.id,
       case p.employment_type when 'INTERN' then 'TEMPORARY' else p.employment_type end,
       e.department_id, e.position_id, date '2025-01-06', 'CURRENT', 'Demo data', now(), now(), 0
from demo_people p join employees e on e.id = ('e0000000-0000-4000-8000-' || lpad(p.n::text, 12, '0'))::uuid
on conflict do nothing;

insert into employment_status_history (id, employee_id, to_status, effective_date, reason, employee_revision, created_at)
select gen_random_uuid(), ('e0000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, 'ACTIVE', date '2025-01-06',
       'Demo data', 1, now()
from demo_people
on conflict do nothing;

-- The supervisor leads the lecturers; everyone else reports to the director or to the first officer of the unit.
insert into reporting_lines (id, employee_id, supervisor_employee_id, started_on, reason, created_at, updated_at, version)
select gen_random_uuid(), ('e0000000-0000-4000-8000-' || lpad(line.employee_n::text, 12, '0'))::uuid,
       ('e0000000-0000-4000-8000-' || lpad(line.supervisor_n::text, 12, '0'))::uuid,
       date '2025-01-06', 'Demo data', now(), now(), 0
from (values (5, 3), (9, 3), (10, 3), (7, 2), (8, 4), (1, 6), (2, 6), (3, 6), (4, 6)) as line (employee_n, supervisor_n)
on conflict do nothing;

insert into users (id, external_id, username, email, password_hash, employee_id, status, must_change_password,
                   created_at, updated_at, version)
select ('c0000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid,
       'usr_dev' || lpad(n::text, 4, '0'), username, username || '@hrms.example',
       'DEMO', ('e0000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, 'ACTIVE', false, now(), now(), 0
from demo_people where username is not null
on conflict do nothing;

insert into user_roles (user_id, role_id)
select ('c0000000-0000-4000-8000-' || lpad(p.n::text, 12, '0'))::uuid, r.id
from demo_people p join roles r on r.code in (p.role_code, 'EMPLOYEE')
    -- hr may do everything that HR does, officer has no add-on role.
    or (p.username = 'hr' and r.code in ('HR_CONTRACT', 'HR_RESTRICTED', 'HR_SETUP'))
where p.username is not null
on conflict do nothing;
