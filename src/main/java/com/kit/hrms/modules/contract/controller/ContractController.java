package com.kit.hrms.modules.contract.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.modules.contract.dto.ContractDtos.ContractRequest;
import com.kit.hrms.modules.contract.dto.ContractDtos.ContractResponse;
import com.kit.hrms.modules.contract.dto.ContractDtos.ContractState;
import com.kit.hrms.modules.contract.dto.ContractDtos.EndContractRequest;
import com.kit.hrms.modules.contract.dto.ContractDtos.RenewalStatus;
import com.kit.hrms.modules.contract.dto.ContractDtos.RenewalStatusRequest;
import com.kit.hrms.modules.contract.service.ContractService;
import com.kit.hrms.modules.document.controller.DocumentController;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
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
@RequestMapping("/api/v1/contracts")
@PreAuthorize("hasAuthority('contract:manage')")
public class ContractController {

    private final ContractService service;

    public ContractController(ContractService service) {
        this.service = service;
    }

    @GetMapping
    public PagedResponse<ContractResponse> list(
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) ContractState state,
            @RequestParam(required = false) RenewalStatus renewalStatus,
            @RequestParam(required = false) LocalDate endsBefore,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return service.list(employeeId, state, renewalStatus, endsBefore, page, size, sort);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ContractResponse> create(@RequestBody @Valid ContractRequest request) {
        return ApiResponse.of(service.create(request));
    }

    @GetMapping("/expiring")
    public ApiResponse<List<ContractResponse>> expiring() {
        return ApiResponse.of(service.expiring());
    }

    @GetMapping("/{id}")
    public ApiResponse<ContractResponse> get(@PathVariable UUID id) {
        return ApiResponse.of(service.get(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<ContractResponse> update(
            @PathVariable UUID id,
            @RequestBody @Valid ContractRequest request) {
        return ApiResponse.of(service.update(id, request));
    }

    @PostMapping("/{id}/confirm")
    public ApiResponse<ContractResponse> confirm(@PathVariable UUID id) {
        return ApiResponse.of(service.confirm(id));
    }

    @PostMapping("/{id}/discard")
    public ApiResponse<ContractResponse> discard(@PathVariable UUID id) {
        return ApiResponse.of(service.discard(id));
    }

    @PutMapping("/{id}/renewal-status")
    public ApiResponse<ContractResponse> updateRenewalStatus(
            @PathVariable UUID id,
            @RequestBody @Valid RenewalStatusRequest request) {
        return ApiResponse.of(service.updateRenewalStatus(id, request));
    }

    @PostMapping("/{id}/end")
    public ApiResponse<ContractResponse> end(
            @PathVariable UUID id,
            @RequestBody @Valid EndContractRequest request) {
        return ApiResponse.of(service.end(id, request));
    }

    @PostMapping(value = "/{id}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ContractResponse> attachFile(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file) {
        return ApiResponse.of(service.attachFile(id, file));
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<InputStreamResource> downloadFile(@PathVariable UUID id) {
        return DocumentController.toAttachmentResponse(service.downloadFile(id));
    }
}
