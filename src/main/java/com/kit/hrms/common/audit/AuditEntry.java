package com.kit.hrms.common.audit;

import java.util.Map;
import java.util.UUID;

/**
 * @param action {@code <module>.<verb>}, for example {@code leave.approved}
 * @param before changed fields with old values; field names only for compensation and payroll
 */
public record AuditEntry(String action, String recordType, UUID recordId, UUID subjectEmployeeId,
        Map<String, Object> before, Map<String, Object> after, String reason) {

    public static AuditEntry of(String action, String recordType, UUID recordId, UUID subjectEmployeeId) {
        return new AuditEntry(action, recordType, recordId, subjectEmployeeId, Map.of(), Map.of(), null);
    }
}
