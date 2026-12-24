-- LF-HRMS-03: a second team, and one separated and one inactive employee. Needs LF-HRMS-02. Adds shared records.
insert into employees (id, external_id, staff_no, full_name, record_state, department_id, position_id, position_title,
                       status, status_effective_date, wire_updated_at, created_at, updated_at, version) values
    ('e2000000-0000-4000-8000-000000000602', 'emp_demo0602', 'DEMO-E-0602', 'Demo Staff D', 'REGISTERED',
     'd2000000-0000-4000-8000-000000000601', 'b2000000-0000-4000-8000-000000000002', 'Staff', 'ACTIVE', '2026-12-01', '2026-12-01T01:00:00Z', now(), now(), 0),
    ('e2000000-0000-4000-8000-000000000603', 'emp_demo0603', 'DEMO-E-0603', 'Demo Supervisor E', 'REGISTERED',
     'd2000000-0000-4000-8000-000000000601', 'b2000000-0000-4000-8000-000000000002', 'Staff', 'ACTIVE', '2026-12-01', '2026-12-01T01:00:00Z', now(), now(), 0),
    ('e2000000-0000-4000-8000-000000000604', 'emp_demo0604', 'DEMO-E-0604', 'Demo Staff F', 'REGISTERED',
     'd2000000-0000-4000-8000-000000000002', 'b2000000-0000-4000-8000-000000000002', 'Staff', 'SEPARATED', '2026-12-15', '2026-12-15T01:00:00Z', now(), now(), 0),
    ('e2000000-0000-4000-8000-000000000605', 'emp_demo0605', 'DEMO-E-0605', 'Demo Staff G', 'REGISTERED',
     'd2000000-0000-4000-8000-000000000001', 'b2000000-0000-4000-8000-000000000002', 'Staff', 'INACTIVE', '2026-12-15', '2026-12-15T01:00:00Z', now(), now(), 0);
insert into appointments (id, employee_id, appointment_type, department_id, position_id, start_date, end_date, state,
                          created_at, updated_at, version) values
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000602', 'FULL_TIME', 'd2000000-0000-4000-8000-000000000601', 'b2000000-0000-4000-8000-000000000002',
     '2026-12-01', null, 'CURRENT', now(), now(), 0),
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000603', 'FULL_TIME', 'd2000000-0000-4000-8000-000000000601', 'b2000000-0000-4000-8000-000000000002',
     '2026-12-01', null, 'CURRENT', now(), now(), 0),
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000604', 'FULL_TIME', 'd2000000-0000-4000-8000-000000000002', 'b2000000-0000-4000-8000-000000000002',
     '2026-12-01', '2026-12-15', 'ENDED', now(), now(), 0),
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000605', 'FULL_TIME', 'd2000000-0000-4000-8000-000000000001', 'b2000000-0000-4000-8000-000000000002',
     '2026-12-01', null, 'CURRENT', now(), now(), 0);
insert into employment_status_history (id, employee_id, to_status, effective_date, employee_revision, created_at) values
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000602', 'ACTIVE', '2026-12-01', 1, now()),
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000603', 'ACTIVE', '2026-12-01', 1, now()),
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000604', 'SEPARATED', '2026-12-15', 1, now()),
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000605', 'INACTIVE', '2026-12-15', 1, now());
insert into reporting_lines (id, employee_id, supervisor_employee_id, started_on, created_at, updated_at, version) values
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000602', 'e2000000-0000-4000-8000-000000000603', '2026-12-01', now(), now(), 0);
insert into users (id, external_id, username, email, password_hash, employee_id, status, must_change_password,
                   created_at, updated_at, version) values
    ('c2000000-0000-4000-8000-000000000603', 'usr_demo0603', 'usr0603', 'usr0603@test.example', 'DEMO',
     'e2000000-0000-4000-8000-000000000602', 'ACTIVE', false, now(), now(), 0),
    ('c2000000-0000-4000-8000-000000000604', 'usr_demo0604', 'usr0604', 'usr0604@test.example', 'DEMO',
     'e2000000-0000-4000-8000-000000000603', 'ACTIVE', false, now(), now(), 0),
    ('c2000000-0000-4000-8000-000000000605', 'usr_demo0605', 'usr0605', 'usr0605@test.example', 'DEMO',
     'e2000000-0000-4000-8000-000000000604', 'ACTIVE', false, now(), now(), 0);
insert into user_roles (user_id, role_id)
select u.id, r.id
from (values
    ('usr_demo0603', array['EMPLOYEE']),
    ('usr_demo0604', array['EMPLOYEE', 'SUPERVISOR']),
    ('usr_demo0605', array['EMPLOYEE'])
) as given (external_id, codes)
join users u on u.external_id = given.external_id
join roles r on r.code = any (given.codes);
