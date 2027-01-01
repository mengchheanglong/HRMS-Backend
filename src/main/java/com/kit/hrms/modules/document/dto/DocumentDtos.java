package com.kit.hrms.modules.document.dto;

import com.kit.hrms.common.response.FileInfo;
import com.kit.hrms.modules.document.api.Classification;
import com.kit.hrms.modules.document.api.DocumentCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class DocumentDtos {

    private DocumentDtos() {
    }

    public enum DocumentState {
        AVAILABLE,
        WITHDRAWN
    }

    public record DocumentRequest(
            @NotBlank @Size(max = 160) String title,
            @NotNull DocumentCategory category,
            @NotNull Classification classification,
            boolean employeeVisible) {
    }

    public record UpdateDocumentRequest(
            @NotBlank @Size(max = 160) String title,
            @NotNull DocumentCategory category,
            @NotNull Classification classification,
            boolean employeeVisible,
            @Size(max = 500) String reason,
            @NotNull Long version) {
    }

    public record WithdrawDocumentRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record DocumentVersionResponse(
            int number,
            FileInfo file,
            UUID uploadedBy,
            Instant uploadedAt) {
    }

    public record DocumentResponse(
            UUID id,
            UUID employeeId,
            String title,
            DocumentCategory category,
            Classification classification,
            boolean employeeVisible,
            DocumentState state,
            String withdrawReason,
            FileInfo current,
            List<DocumentVersionResponse> versions,
            long version) {
    }

    public record DocumentListResponse(
            List<DocumentResponse> documents,
            boolean restrictedNotShown) {
    }

    public record MyDocumentResponse(
            UUID id,
            String title,
            DocumentCategory category,
            FileInfo file) {
    }
}
