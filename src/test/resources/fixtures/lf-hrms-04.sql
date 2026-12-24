-- LF-HRMS-04: schedules, leave types and balances. Needs BASE.
-- attendance adds the pattern DEMO-DAY; leave adds the types, the opening balances and lve_demo0001.
update employees set academic_scheduling = true where external_id = 'emp_demo0001';
