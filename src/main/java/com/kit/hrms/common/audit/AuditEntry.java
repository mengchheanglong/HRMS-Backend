package com.kit.hrms.common.audit;

import java.util.List;
import java.util.UUID;

/**
 * @param action {@code <module>.<verb>}, for example {@code leave.approved}
 * @param recordRevision published revision after the change, or null
 * @param reasonCategory a safe code, never the free text that somebody typed
 */
public record AuditEntry(AuditCategory category, String action, String recordType, UUID recordId,
        Long recordRevision, UUID subjectEmployeeId, AuditOutcome outcome, List<FieldChange> changes,
        String reasonCategory) {

    public AuditEntry {
        changes = List.copyOf(changes);
    }

    public static AuditEntry business(String action, String recordType, UUID recordId, UUID subjectEmployeeId,
            FieldChange... changes) {
        return new AuditEntry(AuditCategory.BUSINESS, action, recordType, recordId, null, subjectEmployeeId,
                AuditOutcome.SUCCESS, List.of(changes), null);
    }

    public static AuditEntry technical(String action, String recordType, UUID recordId, UUID subjectEmployeeId,
            FieldChange... changes) {
        return new AuditEntry(AuditCategory.TECHNICAL, action, recordType, recordId, null, subjectEmployeeId,
                AuditOutcome.SUCCESS, List.of(changes), null);
    }
}
