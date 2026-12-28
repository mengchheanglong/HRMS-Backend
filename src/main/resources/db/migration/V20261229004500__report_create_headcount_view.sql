-- Headcount view for HRMS24 reports. Drafts are excluded; each registered employee counts once. docs/features/report.md

create view rpt_headcount as
select
    e.department_id,
    d.name as department_name,
    count(*) filter (where e.status = 'ACTIVE')::bigint    as active_count,
    count(*) filter (where e.status = 'INACTIVE')::bigint  as inactive_count,
    count(*) filter (where e.status = 'SEPARATED')::bigint as separated_count,
    count(*)::bigint                                       as total_count
from employees e
left join departments d on d.id = e.department_id
where e.record_state = 'REGISTERED'
group by e.department_id, d.name;
