package com.kit.hrms.modules.contract.api;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface ContractLookup {

    Optional<ContractRef> activeContract(UUID employeeId, LocalDate date);

    ContractRef get(UUID contractId);
}
