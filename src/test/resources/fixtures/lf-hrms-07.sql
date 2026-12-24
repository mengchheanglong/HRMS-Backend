-- LF-HRMS-07: dates for reminders. Needs LF-HRMS-03.
-- contract adds the contract of emp_demo0001 that ends on 2027-02-06.
update appointments set probation_end_date = '2027-01-12'
where state = 'CURRENT' and employee_id = (select id from employees where external_id = 'emp_demo0602');
