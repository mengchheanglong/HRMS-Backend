-- Fictional records in the tables as they were before the foundation update.
insert into departments (id, code, name, created_at, updated_at, version)
values ('d1000000-0000-4000-8000-000000000001', 'CS', 'Computer Science', now(), now(), 0);
insert into positions (id, department_id, title, created_at, updated_at, version) values
    ('b1000000-0000-4000-8000-000000000001', 'd1000000-0000-4000-8000-000000000001', 'Head', now(), now(), 0),
    ('b1000000-0000-4000-8000-000000000002', 'd1000000-0000-4000-8000-000000000001', 'Lecturer', now(), now(), 0);
insert into employees (id, staff_no, full_name, personal_email, phone, hire_date, departure_date, employment_type,
                       status, created_at, updated_at, version) values
    ('e1000000-0000-4000-8000-000000000001', 'OLD-1', 'Old One', null, '012000001', '2025-01-06', null, 'FULL_TIME', 'ACTIVE', now(), now(), 0),
    ('e1000000-0000-4000-8000-000000000002', 'OLD-2', 'Old Two', 'two@test.example', '012000002', '2025-01-06', null, 'INTERN', 'SUSPENDED', now(), now(), 0),
    ('e1000000-0000-4000-8000-000000000003', 'OLD-3', 'Old Three', null, '012000003', '2025-01-06', '2026-06-30', 'PART_TIME', 'RESIGNED', now(), now(), 0);
update departments set manager_employee_id = 'e1000000-0000-4000-8000-000000000001';
insert into employee_assignments (id, employee_id, department_id, position_id, effective_from, effective_to,
                                  created_at, updated_at, version) values
    (gen_random_uuid(), 'e1000000-0000-4000-8000-000000000001', 'd1000000-0000-4000-8000-000000000001', 'b1000000-0000-4000-8000-000000000001', '2025-01-06', null, now(), now(), 0),
    (gen_random_uuid(), 'e1000000-0000-4000-8000-000000000002', 'd1000000-0000-4000-8000-000000000001', 'b1000000-0000-4000-8000-000000000002', '2025-01-06', null, now(), now(), 0),
    (gen_random_uuid(), 'e1000000-0000-4000-8000-000000000003', 'd1000000-0000-4000-8000-000000000001', 'b1000000-0000-4000-8000-000000000002', '2025-01-06', '2026-06-30', now(), now(), 0);
insert into users (id, username, email, password_hash, employee_id, status, must_change_password, created_at, updated_at, version)
values ('c1000000-0000-4000-8000-000000000001', 'old.hr', 'old.hr@test.example', 'none', 'e1000000-0000-4000-8000-000000000001', 'ACTIVE', false, now(), now(), 0);
insert into user_roles (user_id, role_id) select 'c1000000-0000-4000-8000-000000000001', id from roles where code = 'HR_ADMIN';
insert into audit_events (id, occurred_at, action, record_type, record_id, before, after, reason)
values (gen_random_uuid(), now(), 'organization.department-updated', 'department', 'd1000000-0000-4000-8000-000000000001',
        '{"name": "A"}', '{"name": "B"}', 'Test');
update app_settings set value = '5' where key = 'leave.max-backdate-days';
