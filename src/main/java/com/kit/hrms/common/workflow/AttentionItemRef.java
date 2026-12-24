package com.kit.hrms.common.workflow;

import java.time.LocalDate;
import java.util.UUID;

public record AttentionItemRef(AttentionKind kind, UUID employeeId, LocalDate date, String linkPath) {
}
