package com.kit.hrms.common.workflow;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PendingDecisionRef(DecisionType type, UUID id, UUID employeeId, LocalDate from, LocalDate to,
        Instant submittedAt, RouteTarget routedTo, RouteReason routeReason) {
}
