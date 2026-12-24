-- LF-HRMS-02: an HR officer who is also an employee, for the own-record rule. Needs BASE. Adds shared records.
insert into departments (id, external_id, code, name, wire_updated_at, created_at, updated_at, version) values
    ('d2000000-0000-4000-8000-000000000601', 'org_demo0601', 'DEMO-ADM', 'Demo Administration Unit', '2026-12-01T01:00:00Z', now(), now(), 0);
insert into employees (id, external_id, staff_no, full_name, record_state, department_id, position_id, position_title,
                       status, status_effective_date, wire_updated_at, created_at, updated_at, version) values
    ('e2000000-0000-4000-8000-000000000601', 'emp_demo0601', 'DEMO-E-0601', 'Demo HR Officer C', 'REGISTERED',
     'd2000000-0000-4000-8000-000000000601', 'b2000000-0000-4000-8000-000000000002', 'Staff', 'ACTIVE', '2026-12-01', '2026-12-01T01:00:00Z', now(), now(), 0);
insert into appointments (id, employee_id, appointment_type, department_id, position_id, start_date, end_date, state,
                          created_at, updated_at, version) values
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000601', 'FULL_TIME', 'd2000000-0000-4000-8000-000000000601', 'b2000000-0000-4000-8000-000000000002',
     '2026-12-01', null, 'CURRENT', now(), now(), 0);
insert into employment_status_history (id, employee_id, to_status, effective_date, employee_revision, created_at) values
    (gen_random_uuid(), 'e2000000-0000-4000-8000-000000000601', 'ACTIVE', '2026-12-01', 1, now());
insert into users (id, external_id, username, email, password_hash, employee_id, status, must_change_password,
                   created_at, updated_at, version) values
    ('c2000000-0000-4000-8000-000000000602', 'usr_demo0602', 'usr0602', 'usr0602@test.example', 'DEMO',
     'e2000000-0000-4000-8000-000000000601', 'ACTIVE', false, now(), now(), 0);
insert into user_roles (user_id, role_id)
select u.id, r.id
from (values
    ('usr_demo0602', array['EMPLOYEE', 'HR_OFFICER', 'HR_CONTRACT', 'HR_RESTRICTED', 'HR_SETUP'])
) as given (external_id, codes)
join users u on u.external_id = given.external_id
join roles r on r.code = any (given.codes);
