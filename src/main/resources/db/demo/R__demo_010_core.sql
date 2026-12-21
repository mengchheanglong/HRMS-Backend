-- Fictional people for dev and staging. Runs again whenever this file changes, so every insert must be repeatable.
-- Accounts have no usable password here; DemoPasswordInitializer sets DEMO_PASSWORD.
-- Each module adds its own R__demo_<number>_<module>.sql.

insert into departments (id, code, name, created_at, updated_at, version) values
    ('d0000000-0000-4000-8000-000000000001', 'KIT', 'Kirirom Institute (Demo)', now(), now(), 0),
    ('d0000000-0000-4000-8000-000000000002', 'HR',  'Human Resources', now(), now(), 0),
    ('d0000000-0000-4000-8000-000000000003', 'FIN', 'Finance', now(), now(), 0),
    ('d0000000-0000-4000-8000-000000000004', 'CS',  'Computer Science', now(), now(), 0)
on conflict do nothing;
update departments set parent_id = 'd0000000-0000-4000-8000-000000000001'
where code in ('HR', 'FIN', 'CS') and parent_id is null;

insert into positions (id, department_id, title, created_at, updated_at, version) values
    ('b0000000-0000-4000-8000-000000000001', 'd0000000-0000-4000-8000-000000000001', 'Director', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000002', 'd0000000-0000-4000-8000-000000000001', 'IT Administrator', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000003', 'd0000000-0000-4000-8000-000000000002', 'HR Manager', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000004', 'd0000000-0000-4000-8000-000000000002', 'HR Officer', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000005', 'd0000000-0000-4000-8000-000000000003', 'Payroll Officer', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000006', 'd0000000-0000-4000-8000-000000000003', 'Accountant', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000007', 'd0000000-0000-4000-8000-000000000004', 'Head of Department', now(), now(), 0),
    ('b0000000-0000-4000-8000-000000000008', 'd0000000-0000-4000-8000-000000000004', 'Lecturer', now(), now(), 0)
on conflict do nothing;

create temporary table demo_people on commit drop as
select * from (values
    (1,  'Demo Admin',       'អ្នកគ្រប់គ្រង សាកល្បង', 'admin',      'FULL_TIME', 'KIT', 2, 'SYSTEM_ADMIN'),
    (2,  'Demo Hr',          null,                     'hr',         'FULL_TIME', 'HR',  3, 'HR_ADMIN'),
    (3,  'Demo Manager',     null,                     'manager',    'FULL_TIME', 'CS',  7, 'DEPARTMENT_MANAGER'),
    (4,  'Demo Payroll',     null,                     'payroll',    'FULL_TIME', 'FIN', 5, 'PAYROLL_OFFICER'),
    (5,  'Demo Employee',    'បុគ្គលិក សាកល្បង',       'employee',   'FULL_TIME', 'CS',  8, 'EMPLOYEE'),
    (6,  'Demo Director',    null,                     'management', 'FULL_TIME', 'KIT', 1, 'MANAGEMENT'),
    (7,  'Sample Officer',   null,                     null,         'FULL_TIME', 'HR',  4, null),
    (8,  'Demo Accountant',  null,                     'finance',    'FULL_TIME', 'FIN', 6, 'PAYROLL_REPORT_VIEWER'),
    (9,  'Sample Lecturer',  null,                     null,         'PART_TIME', 'CS',  8, null),
    (10, 'Sample Intern',    null,                     null,         'INTERN',    'CS',  8, null)
) as p (n, full_name, khmer_name, username, employment_type, department_code, position_n, role_code);

insert into employees (id, staff_no, full_name, khmer_name, work_email, phone, hire_date, employment_type, status,
                       created_at, updated_at, version)
select ('e0000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, 'KIT-' || lpad(n::text, 6, '0'), full_name,
       khmer_name, coalesce(username, 'sample' || n) || '@hrms.example', '0120000' || lpad(n::text, 2, '0'),
       date '2025-01-06', employment_type, 'ACTIVE', now(), now(), 0
from demo_people
on conflict do nothing;
select setval('employee_staff_no_seq', greatest(10, (select last_value from employee_staff_no_seq)));

insert into employee_assignments (id, employee_id, department_id, position_id, effective_from, reason,
                                  created_at, updated_at, version)
select ('a0000000-0000-4000-8000-' || lpad(p.n::text, 12, '0'))::uuid,
       ('e0000000-0000-4000-8000-' || lpad(p.n::text, 12, '0'))::uuid, d.id,
       ('b0000000-0000-4000-8000-' || lpad(p.position_n::text, 12, '0'))::uuid,
       date '2025-01-06', 'Demo data', now(), now(), 0
from demo_people p join departments d on d.code = p.department_code
on conflict do nothing;

update departments set manager_employee_id = case code
        when 'KIT' then 'e0000000-0000-4000-8000-000000000006'::uuid
        when 'HR'  then 'e0000000-0000-4000-8000-000000000002'::uuid
        when 'FIN' then 'e0000000-0000-4000-8000-000000000004'::uuid
        when 'CS'  then 'e0000000-0000-4000-8000-000000000003'::uuid
    end
where code in ('KIT', 'HR', 'FIN', 'CS') and manager_employee_id is null;

insert into users (id, username, email, password_hash, employee_id, status, must_change_password,
                   created_at, updated_at, version)
select ('c0000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, username, username || '@hrms.example',
       'DEMO', ('e0000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, 'ACTIVE', false, now(), now(), 0
from demo_people where username is not null
on conflict do nothing;

insert into user_roles (user_id, role_id)
select ('c0000000-0000-4000-8000-' || lpad(p.n::text, 12, '0'))::uuid, r.id
from demo_people p join roles r on r.code in (p.role_code, 'EMPLOYEE')
where p.username is not null
on conflict do nothing;
