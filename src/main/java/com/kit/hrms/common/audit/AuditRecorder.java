package com.kit.hrms.common.audit;

/** Writes an audit event in the caller's transaction. Implemented by the administration module. */
public interface AuditRecorder {

    void record(AuditEntry entry);
}
