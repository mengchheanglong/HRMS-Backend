package com.kit.hrms.modules.document.api;

import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

public record StoreDocumentCommand(UUID employeeId, String title, DocumentCategory category,
        Classification classification, boolean employeeVisible, MultipartFile file) {
}
