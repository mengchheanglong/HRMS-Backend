package com.kit.hrms.modules.employee.dto;

import com.kit.hrms.common.response.Ref;
import java.time.Instant;
import java.time.LocalDate;

public record HistoryEntry(
        LocalDate date,
        String kind,
        String field,
        String before,
        String after,
        Ref actor,
        String reason,
        Instant recordedAt) {
}
