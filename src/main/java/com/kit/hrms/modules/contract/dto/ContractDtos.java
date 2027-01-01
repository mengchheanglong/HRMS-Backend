package com.kit.hrms.modules.contract.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FileInfo;
import com.kit.hrms.common.response.Ref;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public final class ContractDtos {

    private ContractDtos() {
    }

    public enum ContractState {
        DRAFT,
        CURRENT,
        SUPERSEDED,
        ENDED,
        DISCARDED
    }

    public enum RenewalStatus {
        NOT_STARTED,
        IN_REVIEW,
        RENEWED,
        NOT_RENEWED
    }

    public record ContractRequest(
            @NotNull UUID employeeId,
            @NotNull UUID appointmentId,
            @NotBlank @Size(max = 40) String contractType,
            @NotNull LocalDate startDate,
            LocalDate endDate,
            UUID previousContractId,
            @Size(max = 500) String correctionReason,
            Long version) {
    }

    public record RenewalStatusRequest(
            @NotNull RenewalStatus renewalStatus,
            @NotNull Long version) {
    }

    public record EndContractRequest(
            @NotNull LocalDate endedOn,
            @NotBlank @Size(max = 500) String reason) {
    }

    public record ContractResponse(
            UUID id,
            EmployeeSummary employee,
            Ref appointment,
            String contractType,
            LocalDate startDate,
            LocalDate endDate,
            ContractState state,
            RenewalStatus renewalStatus,
            boolean expired,
            Integer daysLeft,
            UUID previousContractId,
            UUID nextContractId,
            boolean filePresent,
            FileInfo file,
            long version) {
    }
}
