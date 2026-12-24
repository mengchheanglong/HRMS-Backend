package com.kit.hrms.modules.leave.api;

import java.util.UUID;

/**
 * @param departmentId null for every unit
 * @param confidentialAllowed false combines confidential types into one "Restricted type"
 */
public record LeaveFigureFilter(int year, UUID departmentId, UUID leaveTypeId, boolean confidentialAllowed) {
}
