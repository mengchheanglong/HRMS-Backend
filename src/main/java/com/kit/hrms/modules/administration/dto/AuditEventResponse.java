package com.kit.hrms.modules.administration.dto;

import com.kit.hrms.common.audit.AuditCategory;
import com.kit.hrms.common.audit.AuditOutcome;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.response.Ref;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AuditEventResponse(
        UUID id,
        Instant occurredAt,
        Ref actor,
        String service,
        AuditCategory category,
        String action,
        String recordType,
        UUID recordId,
        Long recordRevision,
        Ref subjectEmployee,
        AuditOutcome outcome,
        String reasonCategory,
        String correlationId,
        List<FieldChange> changes) {
}
