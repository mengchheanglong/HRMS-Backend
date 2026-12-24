-- LF-HRMS-01: an HR officer with every add-on role, and one with none. Needs BASE.
-- usr_demo0007 is the leadership viewer that the acceptance criteria name.
insert into user_roles (user_id, role_id)
select u.id, r.id from users u join roles r on r.code in ('HR_CONTRACT', 'HR_RESTRICTED', 'HR_SETUP')
where u.external_id = 'usr_demo0006';
insert into users (id, external_id, username, email, password_hash, employee_id, status, must_change_password,
                   created_at, updated_at, version) values
    ('c2000000-0000-4000-8000-000000000601', 'usr_demo0601', 'usr0601', 'usr0601@test.example', 'DEMO',
     null, 'ACTIVE', false, now(), now(), 0),
    ('c2000000-0000-4000-8000-000000000007', 'usr_demo0007', 'usr0007', 'usr0007@test.example', 'DEMO',
     null, 'ACTIVE', false, now(), now(), 0);
insert into user_roles (user_id, role_id)
select u.id, r.id
from (values
    ('usr_demo0601', array['HR_OFFICER']),
    ('usr_demo0007', array['LEADERSHIP_VIEWER'])
) as given (external_id, codes)
join users u on u.external_id = given.external_id
join roles r on r.code = any (given.codes);
