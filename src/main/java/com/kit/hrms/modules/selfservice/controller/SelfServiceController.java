package com.kit.hrms.modules.selfservice.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.workflow.DecisionType;
import com.kit.hrms.modules.document.controller.DocumentController;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.CompleteHrRequest;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.CreateHrRequest;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.HrRequestCategory;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.HrRequestResponse;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.HrRequestState;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.MyProfileResponse;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.PendingDecisionResponse;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.RejectHrRequest;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.TakeHrRequest;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.TeamMemberResponse;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.TeamSummaryResponse;
import com.kit.hrms.modules.selfservice.service.SelfServiceService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class SelfServiceController {

    private final SelfServiceService service;

    public SelfServiceController(SelfServiceService service) {
        this.service = service;
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<MyProfileResponse> myProfile() {
        return ApiResponse.of(service.myProfile());
    }

    @GetMapping("/me/hr-requests")
    @PreAuthorize("isAuthenticated()")
    public PagedResponse<HrRequestResponse> myHrRequests(
            @RequestParam(required = false) List<HrRequestState> state,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.myHrRequests(state, page, size);
    }

    @PostMapping("/me/hr-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<HrRequestResponse> submitHrRequest(@RequestBody @Valid CreateHrRequest request) {
        return ApiResponse.of(service.submitHrRequest(request));
    }

    @PostMapping("/me/hr-requests/{id}/withdraw")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<HrRequestResponse> withdrawHrRequest(@PathVariable UUID id) {
        return ApiResponse.of(service.withdrawHrRequest(id));
    }

    @GetMapping("/me/hr-requests/{id}/file")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<InputStreamResource> downloadResponseFile(@PathVariable UUID id) {
        return DocumentController.toAttachmentResponse(service.downloadResponseFile(id));
    }

    @GetMapping("/hr-requests")
    @PreAuthorize("hasAuthority('hr-request:manage')")
    public PagedResponse<HrRequestResponse> listHrRequests(
            @RequestParam(required = false) List<HrRequestState> state,
            @RequestParam(required = false) HrRequestCategory category,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return service.listHrRequests(state, category, departmentId, employeeId, page, size, sort);
    }

    @GetMapping("/hr-requests/{id}")
    @PreAuthorize("hasAuthority('hr-request:manage')")
    public ApiResponse<HrRequestResponse> getHrRequest(@PathVariable UUID id) {
        return ApiResponse.of(service.getHrRequest(id));
    }

    @PostMapping("/hr-requests/{id}/take")
    @PreAuthorize("hasAuthority('hr-request:manage')")
    public ApiResponse<HrRequestResponse> take(@PathVariable UUID id,
            @RequestBody(required = false) TakeHrRequest request) {
        return ApiResponse.of(service.take(id, request));
    }

    @PostMapping(value = "/hr-requests/{id}/complete", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('hr-request:manage')")
    public ApiResponse<HrRequestResponse> complete(
            @PathVariable UUID id,
            @RequestPart(value = "data", required = false) @Valid CompleteHrRequest data,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return ApiResponse.of(service.complete(id, data, file));
    }

    @PostMapping("/hr-requests/{id}/reject")
    @PreAuthorize("hasAuthority('hr-request:manage')")
    public ApiResponse<HrRequestResponse> reject(@PathVariable UUID id, @RequestBody @Valid RejectHrRequest request) {
        return ApiResponse.of(service.reject(id, request));
    }

    @GetMapping("/team")
    @PreAuthorize("hasAuthority('team:read')")
    public ApiResponse<List<TeamMemberResponse>> team() {
        return ApiResponse.of(service.team());
    }

    @GetMapping("/team/summary")
    @PreAuthorize("hasAuthority('team:read')")
    public ApiResponse<List<TeamSummaryResponse>> teamSummary(@RequestParam LocalDate from,
            @RequestParam LocalDate to) {
        return ApiResponse.of(service.teamSummary(from, to));
    }

    @GetMapping("/decisions")
    @PreAuthorize("hasAnyAuthority('team:read', 'leave:decide:all', 'attendance:correct')")
    public ApiResponse<List<PendingDecisionResponse>> decisions(@RequestParam(required = false) DecisionType type) {
        return ApiResponse.of(service.decisions(type));
    }
}
