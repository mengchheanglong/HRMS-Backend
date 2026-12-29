package com.kit.hrms.modules.report.service;

import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.workflow.AttentionItemRef;
import com.kit.hrms.common.workflow.AttentionKind;
import com.kit.hrms.common.workflow.AttentionQuery;
import com.kit.hrms.common.workflow.AttentionSource;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.modules.report.dto.AttentionItemResponse;
import com.kit.hrms.modules.report.dto.DashboardResponse;
import com.kit.hrms.modules.report.dto.DashboardResponse.DashboardCount;
import com.kit.hrms.modules.report.dto.HeadcountReportResponse;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** HR dashboard counts and attention list (FR-HRMS-24-04). */
@Service
@Transactional(readOnly = true)
public class DashboardReportService {

    private final HeadcountReportService headcountService;
    private final List<AttentionSource> attentionSources;
    private final EmployeeLookup employeeLookup;
    private final OrganizationLookup organizationLookup;
    private final CurrentUser currentUser;
    private final Clock clock;

    public DashboardReportService(
            HeadcountReportService headcountService,
            List<AttentionSource> attentionSources,
            EmployeeLookup employeeLookup,
            OrganizationLookup organizationLookup,
            CurrentUser currentUser,
            Clock clock) {
        this.headcountService = headcountService;
        this.attentionSources = attentionSources;
        this.employeeLookup = employeeLookup;
        this.organizationLookup = organizationLookup;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    public DashboardResponse dashboard() {
        boolean hrView = currentUser.has(Permissions.REPORT_HR);
        HeadcountReportResponse headcount = headcountService.headcount(null, null);

        List<DashboardCount> counts = new ArrayList<>();
        if (hrView) {
            long active = headcount.totals().active() != null ? headcount.totals().active() : 0L;
            counts.add(new DashboardCount("ACTIVE_EMPLOYEES", active, "/employees?status=ACTIVE"));

            List<AttentionItemRef> allAttention = collectAttention(null);
            Map<AttentionKind, Long> byKind = new EnumMap<>(AttentionKind.class);
            for (AttentionItemRef item : allAttention) {
                byKind.merge(item.kind(), 1L, Long::sum);
            }
            for (AttentionKind kind : AttentionKind.values()) {
                Long count = byKind.get(kind);
                if (count != null && count > 0) {
                    counts.add(new DashboardCount(kind.name(), count, "/reports?kind=" + kind.name()));
                }
            }
        } else {
            if (!headcount.totals().suppressed() && headcount.totals().active() != null) {
                counts.add(new DashboardCount("ACTIVE_EMPLOYEES", headcount.totals().active(), "/reports/headcount"));
            }
        }
        return new DashboardResponse(List.copyOf(counts));
    }

    public List<AttentionItemResponse> attention(AttentionKind kindFilter) {
        List<AttentionItemRef> items = collectAttention(kindFilter);
        if (items.isEmpty()) {
            return List.of();
        }
        Set<UUID> employeeIds = items.stream()
                .map(AttentionItemRef::employeeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, EmployeeRef> employees = employeeLookup.getAll(employeeIds);
        Map<UUID, String> departmentNames = new HashMap<>();

        LocalDate today = LocalDate.now(clock);
        return items.stream()
                .sorted(Comparator.comparing(AttentionItemRef::date, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(item -> item.kind().name()))
                .map(item -> {
                    EmployeeRef emp = item.employeeId() == null ? null : employees.get(item.employeeId());
                    EmployeeSummary summary = emp == null ? null : toSummary(emp, departmentNames);
                    Long daysLeft = item.date() == null ? null : ChronoUnit.DAYS.between(today, item.date());
                    return new AttentionItemResponse(item.kind(), summary, item.date(), daysLeft, item.linkPath());
                })
                .toList();
    }

    private List<AttentionItemRef> collectAttention(AttentionKind kindFilter) {
        AttentionQuery query = new AttentionQuery(null, currentUser.permissions());
        List<AttentionItemRef> all = new ArrayList<>();
        for (AttentionSource source : attentionSources) {
            for (AttentionItemRef item : source.items(query)) {
                if (kindFilter == null || item.kind() == kindFilter) {
                    all.add(item);
                }
            }
        }
        return all;
    }

    private EmployeeSummary toSummary(EmployeeRef emp, Map<UUID, String> departmentNames) {
        String deptName = null;
        if (emp.departmentId() != null) {
            deptName = departmentNames.computeIfAbsent(emp.departmentId(),
                    id -> organizationLookup.getDepartment(id).name());
        }
        return new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(), deptName, emp.positionTitle());
    }
}
