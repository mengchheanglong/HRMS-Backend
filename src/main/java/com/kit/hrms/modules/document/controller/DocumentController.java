package com.kit.hrms.modules.document.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.modules.document.api.DocumentCategory;
import com.kit.hrms.modules.document.api.DocumentContent;
import com.kit.hrms.modules.document.dto.DocumentDtos.DocumentListResponse;
import com.kit.hrms.modules.document.dto.DocumentDtos.DocumentRequest;
import com.kit.hrms.modules.document.dto.DocumentDtos.DocumentResponse;
import com.kit.hrms.modules.document.dto.DocumentDtos.DocumentState;
import com.kit.hrms.modules.document.dto.DocumentDtos.MyDocumentResponse;
import com.kit.hrms.modules.document.dto.DocumentDtos.UpdateDocumentRequest;
import com.kit.hrms.modules.document.dto.DocumentDtos.WithdrawDocumentRequest;
import com.kit.hrms.modules.document.service.DocumentService;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class DocumentController {

    private final DocumentService service;

    public DocumentController(DocumentService service) {
        this.service = service;
    }

    @GetMapping("/employees/{id}/documents")
    @PreAuthorize("hasAuthority('document:manage')")
    public ApiResponse<DocumentListResponse> listForEmployee(
            @PathVariable UUID id,
            @RequestParam(required = false) DocumentCategory category,
            @RequestParam(required = false) DocumentState state) {
        return ApiResponse.of(service.listForEmployee(id, category, state));
    }

    @PostMapping(value = "/employees/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('document:manage')")
    public ApiResponse<DocumentResponse> upload(
            @PathVariable UUID id,
            @RequestPart("data") @Valid DocumentRequest data,
            @RequestPart("file") MultipartFile file) {
        return ApiResponse.of(service.uploadForEmployee(id, data, file));
    }

    @GetMapping("/documents/{id}")
    @PreAuthorize("hasAuthority('document:manage')")
    public ApiResponse<DocumentResponse> get(@PathVariable UUID id) {
        return ApiResponse.of(service.getForHr(id));
    }

    @PutMapping("/documents/{id}")
    @PreAuthorize("hasAuthority('document:manage')")
    public ApiResponse<DocumentResponse> update(
            @PathVariable UUID id,
            @RequestBody @Valid UpdateDocumentRequest request) {
        return ApiResponse.of(service.update(id, request));
    }

    @PostMapping(value = "/documents/{id}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('document:manage')")
    public ApiResponse<DocumentResponse> addVersion(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file) {
        return ApiResponse.of(service.addVersionForHr(id, file));
    }

    @PostMapping("/documents/{id}/withdraw")
    @PreAuthorize("hasAuthority('document:manage')")
    public ApiResponse<DocumentResponse> withdraw(
            @PathVariable UUID id,
            @RequestBody @Valid WithdrawDocumentRequest request) {
        return ApiResponse.of(service.withdraw(id, request.reason()));
    }

    @GetMapping("/documents/{id}/versions/{number}/file")
    @PreAuthorize("hasAuthority('document:manage')")
    public ResponseEntity<InputStreamResource> downloadVersion(
            @PathVariable UUID id,
            @PathVariable int number) {
        return toAttachmentResponse(service.downloadVersionForHr(id, number));
    }

    @GetMapping("/me/documents")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<MyDocumentResponse>> listMine() {
        return ApiResponse.of(service.listMine());
    }

    @GetMapping("/me/documents/{id}/file")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<InputStreamResource> downloadMine(@PathVariable UUID id) {
        return toAttachmentResponse(service.downloadMine(id));
    }

    public static ResponseEntity<InputStreamResource> toAttachmentResponse(DocumentContent content) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(content.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .contentLength(content.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(new InputStreamResource(content.stream()));
    }
}
