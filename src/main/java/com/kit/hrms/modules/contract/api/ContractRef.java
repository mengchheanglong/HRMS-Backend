package com.kit.hrms.modules.contract.api;

import java.time.LocalDate;
import java.util.UUID;

public record ContractRef(UUID id, String contractNo, UUID employeeId, ContractType type,
        LocalDate startDate, LocalDate endDate, ContractStatus status) {
}
