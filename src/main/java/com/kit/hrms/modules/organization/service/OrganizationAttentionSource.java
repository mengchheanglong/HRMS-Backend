package com.kit.hrms.modules.organization.service;

import com.kit.hrms.common.workflow.AttentionItemRef;
import com.kit.hrms.common.workflow.AttentionKind;
import com.kit.hrms.common.workflow.AttentionQuery;
import com.kit.hrms.common.workflow.AttentionSource;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.employee.api.EmployeeFilter;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.organization.api.ReportingLines;
import com.kit.hrms.security.Permissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Surfaces NO_SUPERVISOR and SUPERVISOR_NOT_ELIGIBLE for HR attention (FR-HRMS-02-04, FR-HRMS-24-04). */
@Component
class OrganizationAttentionSource implements AttentionSource {

    private final EmployeeLookup employeeLookup;
    private final ReportingLines reportingLines;
    private final UserAccounts userAccounts;

    OrganizationAttentionSource(EmployeeLookup employeeLookup, ReportingLines reportingLines,
            UserAccounts userAccounts) {
        this.employeeLookup = employeeLookup;
        this.reportingLines = reportingLines;
        this.userAccounts = userAccounts;
    }

    @Override
    public List<AttentionItemRef> items(AttentionQuery query) {
        if (!query.permissions().contains(Permissions.REPORT_HR)
                && !query.permissions().contains(Permissions.EMPLOYMENT_WRITE)
                && !query.permissions().contains(Permissions.REMINDER_READ)) {
            return List.of();
        }
        List<EmployeeRef> active = query.employeeId() != null
                ? List.of(employeeLookup.get(query.employeeId()))
                : employeeLookup.findRegistered(new EmployeeFilter(null, EmployeeStatus.ACTIVE));

        List<AttentionItemRef> out = new ArrayList<>();
        for (EmployeeRef emp : active) {
            if (emp.status() != EmployeeStatus.ACTIVE) {
                continue;
            }
            Optional<UUID> supOpt = reportingLines.currentSupervisor(emp.id());
            if (supOpt.isEmpty()) {
                out.add(new AttentionItemRef(AttentionKind.NO_SUPERVISOR, emp.id(), null,
                        "/organization/reporting-lines?employeeId=" + emp.id()));
            } else {
                UUID supId = supOpt.get();
                EmployeeRef sup = employeeLookup.get(supId);
                if (sup.status() != EmployeeStatus.ACTIVE || !userAccounts.hasRole(supId, "SUPERVISOR")) {
                    out.add(new AttentionItemRef(AttentionKind.SUPERVISOR_NOT_ELIGIBLE, emp.id(), null,
                            "/organization/reporting-lines?employeeId=" + emp.id()));
                }
            }
        }
        return out;
    }
}
