package com.kit.hrms.modules.document.api;

import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/** Used by contract and selfservice. The caller checks access first, because only it knows the rule of its record. */
public interface DocumentStore {

    DocumentRef store(StoreDocumentCommand command);

    DocumentRef addVersion(UUID documentId, MultipartFile file);

    DocumentRef get(UUID documentId);

    /** The newest version. Opening a restricted file writes the audit event. */
    DocumentContent open(UUID documentId);
}
