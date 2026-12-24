package com.kit.hrms.common.audit;

/** Decides who may read an event: HR officers read business events, technical operators the others. */
public enum AuditCategory {
    BUSINESS,
    TECHNICAL
}
