-- BASE: the shared records of the service contract (specification, sections 8.3 and 9.1).
-- Passwords are the text DEMO, which matches nothing. The shared window avl_demo0001 comes with the leave tables.
insert into departments (id, external_id, code, name, parent_id, wire_updated_at, created_at, updated_at, version) values
    ('d2000000-0000-4000-8000-000000000001', 'org_demo0001', 'DEMO-ICT', 'Demo Technology Unit', null, '2026-12-01T01:00:00Z', now(), now(), 0),
    ('d2000000-0000-4000-8000-000000000002', 'org_demo0002', 'DEMO-SUP', 'Demo Support Subunit', 'd2000000-0000-4000-8000-000000000001', '2026-12-01T01:00:00Z', now(), now(), 0);
insert into positions (id, code, title, created_at, updated_at, version) values
    ('b2000000-0000-4000-8000-000000000001', 'DEMO-LEC', 'Lecturer', now(), now(), 0),
    ('b2000000-0000-4000-8000-000000000002', 'DEMO-STA', 'Staff', now(), now(), 0);
insert into employees (id, external_id, staff_no, full_name, record_state, department_id, position_id, position_title,
                       status, status_effective_date, wire_updated_at, created_at, updated_at, version) values
    ('e2000000-0000-4000-8000-000000000001', 'emp_demo0001', 'DEMO-E-0001', 'Demo Lecturer A', 'REGISTERED',
     'd2000000-0000-4000-8000-000000000001', 'b2000000-0000-4000-8000-000000000001', 'Lecturer', 'ACTIVE', '2026-12-01', '2026-12-01T01:00:00Z', now(), now(), 0),
    ('e2000000-0000-4000-8000-000000000002', 'emp_demo0002', 'DEMO-E-0002', 'Demo Staff', 'REGISTERED',
     'd2000000-0000-4000-8000-000000000002', 'b2000000-0000-4000-8000-000000000002', 'Staff', 'ACTIVE', '2026-12-01', '2026-12-01T01:00:00Z', now(), now(), 0);
insert into appointments (id, employee_id, appointment_type, department_id, position_id, start_date, end_date, state,
                          created_at, updated_at, version) values
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000001', 'FULL_TIME', 'd2000000-0000-4000-8000-000000000001', 'b2000000-0000-4000-8000-000000000001',
     '2026-12-01', null, 'CURRENT', now(), now(), 0),
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000002', 'FULL_TIME', 'd2000000-0000-4000-8000-000000000002', 'b2000000-0000-4000-8000-000000000002',
     '2026-12-01', null, 'CURRENT', now(), now(), 0);
insert into employment_status_history (id, employee_id, to_status, effective_date, employee_revision, created_at) values
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000001', 'ACTIVE', '2026-12-01', 1, now()),
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000002', 'ACTIVE', '2026-12-01', 1, now());
update employees set work_email = 'demo.lecturer@test.example' where external_id = 'emp_demo0001';
insert into reporting_lines (id, employee_id, supervisor_employee_id, started_on, created_at, updated_at, version) values
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000001', 'e2000000-0000-4000-8000-000000000002', '2026-12-01', now(), now(), 0);
insert into users (id, external_id, username, email, password_hash, employee_id, status, must_change_password,
                   created_at, updated_at, version) values
    ('c2000000-0000-4000-8000-000000000003', 'usr_demo0003', 'usr0003', 'usr0003@test.example', 'DEMO',
     'e2000000-0000-4000-8000-000000000001', 'ACTIVE', false, now(), now(), 0),
    ('c2000000-0000-4000-8000-000000000004', 'usr_demo0004', 'usr0004', 'usr0004@test.example', 'DEMO',
     'e2000000-0000-4000-8000-000000000002', 'ACTIVE', false, now(), now(), 0),
    ('c2000000-0000-4000-8000-000000000006', 'usr_demo0006', 'usr0006', 'usr0006@test.example', 'DEMO',
     null, 'ACTIVE', false, now(), now(), 0);
insert into user_roles (user_id, role_id)
select u.id, r.id
from (values
    ('usr_demo0003', array['EMPLOYEE']),
    ('usr_demo0004', array['EMPLOYEE', 'SUPERVISOR']),
    ('usr_demo0006', array['HR_OFFICER'])
) as given (external_id, codes)
join users u on u.external_id = given.external_id
join roles r on r.code = any (given.codes);
