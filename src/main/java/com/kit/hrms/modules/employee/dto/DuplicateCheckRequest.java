package com.kit.hrms.modules.employee.dto;

import com.kit.hrms.modules.employee.api.EmployeeStatus;
import java.util.List;

public record DuplicateCheckRequest(String staffNo, String fullName, String workEmail) {
    public record Match(String staffNo, String fullName, EmployeeStatus status) {
    }
    public record DuplicateCheckResponse(boolean numberTaken, List<Match> matches) {
    }
}
