package com.kit.hrms.modules.leave.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.ApproveLeaveRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.BulkOpeningRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.BulkOpeningResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.CancellationRequestBody;
import com.kit.hrms.modules.leave.dto.LeaveDtos.CancellationResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.CancellationState;
import com.kit.hrms.modules.leave.dto.LeaveDtos.CreateLeaveRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.DecideCancellationRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveBalanceResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveCalendarItem;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeavePreviewRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeavePreviewResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveRequestResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveState;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveTypeRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveTypeResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LedgerEntryRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LedgerEntryResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.RejectLeaveRequest;
import com.kit.hrms.modules.leave.service.LeaveService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class LeaveController {

    private final LeaveService service;

    public LeaveController(LeaveService service) {
        this.service = service;
    }

    // ---- Leave types ----

    @GetMapping("/leave-types")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<LeaveTypeResponse>> listTypes() {
        return ApiResponse.of(service.listTypes());
    }

    @PostMapping("/leave-types")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('leave-type:manage')")
    public ApiResponse<LeaveTypeResponse> createType(@RequestBody @Valid LeaveTypeRequest request) {
        return ApiResponse.of(service.createType(request));
    }

    @PutMapping("/leave-types/{id}")
    @PreAuthorize("hasAuthority('leave-type:manage')")
    public ApiResponse<LeaveTypeResponse> updateType(@PathVariable UUID id,
            @RequestBody @Valid LeaveTypeRequest request) {
        return ApiResponse.of(service.updateType(id, request));
    }

    @PostMapping("/leave-types/{id}/deactivate")
    @PreAuthorize("hasAuthority('leave-type:manage')")
    public ApiResponse<LeaveTypeResponse> deactivateType(@PathVariable UUID id) {
        return ApiResponse.of(service.deactivateType(id));
    }

    // ---- Balances & ledger ----

    @GetMapping("/leave-balances")
    @PreAuthorize("hasAuthority('leave:read:all')")
    public PagedResponse<LeaveBalanceResponse> listBalances(
            @RequestParam int year,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID leaveTypeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return service.listBalances(year, employeeId, departmentId, leaveTypeId, page, size, sort);
    }

    @GetMapping("/leave-ledger")
    @PreAuthorize("hasAuthority('leave:read:all')")
    public ApiResponse<List<LedgerEntryResponse>> listLedger(@RequestParam UUID employeeId,
            @RequestParam UUID leaveTypeId, @RequestParam int year) {
        return ApiResponse.of(service.listLedger(employeeId, leaveTypeId, year));
    }

    @PostMapping("/leave-ledger/openings")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('leave-balance:adjust')")
    public ApiResponse<LedgerEntryResponse> recordOpening(@RequestBody @Valid LedgerEntryRequest request) {
        return ApiResponse.of(service.recordOpening(request));
    }

    @PostMapping("/leave-ledger/openings/bulk")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('leave-balance:adjust')")
    public ApiResponse<BulkOpeningResponse> bulkOpenings(@RequestBody @Valid BulkOpeningRequest request) {
        return ApiResponse.of(service.bulkOpenings(request));
    }

    @PostMapping("/leave-ledger/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('leave-balance:adjust')")
    public ApiResponse<LedgerEntryResponse> recordAdjustment(@RequestBody @Valid LedgerEntryRequest request) {
        return ApiResponse.of(service.recordAdjustment(request));
    }

    // ---- Self-service leave ----

    @GetMapping("/me/leave-balances")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<LeaveBalanceResponse>> myBalances(@RequestParam int year) {
        return ApiResponse.of(service.myBalances(year));
    }

    @GetMapping("/me/leave-ledger")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<LedgerEntryResponse>> myLedger(@RequestParam UUID leaveTypeId, @RequestParam int year) {
        return ApiResponse.of(service.myLedger(leaveTypeId, year));
    }

    @PostMapping("/me/leave-requests/preview")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<LeavePreviewResponse> preview(@RequestBody @Valid LeavePreviewRequest request) {
        return ApiResponse.of(service.preview(request));
    }

    @GetMapping("/me/leave-requests")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<LeaveRequestResponse>> myRequests(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) LeaveState state) {
        return ApiResponse.of(service.myRequests(year, state));
    }

    @PostMapping("/me/leave-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<LeaveRequestResponse> submit(@RequestBody @Valid CreateLeaveRequest request) {
        return ApiResponse.of(service.submit(request));
    }

    @GetMapping("/me/leave-requests/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<LeaveRequestResponse> myRequestDetail(@PathVariable UUID id) {
        return ApiResponse.of(service.myRequestDetail(id));
    }

    @PostMapping("/me/leave-requests/{id}/withdraw")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<LeaveRequestResponse> withdraw(@PathVariable UUID id) {
        return ApiResponse.of(service.withdraw(id));
    }

    @PostMapping("/me/leave-requests/{id}/cancellation")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<CancellationResponse> requestCancellation(@PathVariable UUID id,
            @RequestBody @Valid CancellationRequestBody body) {
        return ApiResponse.of(service.requestCancellation(id, body));
    }

    // ---- Team / HR leave requests, cancellations, and calendar ----

    @GetMapping("/leave-requests")
    @PreAuthorize("hasAnyAuthority('leave:read:all', 'leave:read:team')")
    public PagedResponse<LeaveRequestResponse> listRequests(
            @RequestParam(required = false) LeaveState state,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID leaveTypeId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Boolean assignedToMe,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return service.listRequests(state, employeeId, departmentId, leaveTypeId, from, to, assignedToMe,
                page, size, sort);
    }

    @GetMapping("/leave-requests/{id}")
    @PreAuthorize("hasAnyAuthority('leave:read:all', 'leave:read:team')")
    public ApiResponse<LeaveRequestResponse> getRequestDetail(@PathVariable UUID id) {
        return ApiResponse.of(service.getRequestDetail(id));
    }

    @PostMapping("/leave-requests/{id}/approve")
    @PreAuthorize("hasAnyAuthority('leave:decide:all', 'leave:decide:team')")
    public ApiResponse<LeaveRequestResponse> approve(@PathVariable UUID id,
            @RequestBody @Valid ApproveLeaveRequest request) {
        return ApiResponse.of(service.approve(id, request));
    }

    @PostMapping("/leave-requests/{id}/reject")
    @PreAuthorize("hasAnyAuthority('leave:decide:all', 'leave:decide:team')")
    public ApiResponse<LeaveRequestResponse> reject(@PathVariable UUID id,
            @RequestBody @Valid RejectLeaveRequest request) {
        return ApiResponse.of(service.reject(id, request));
    }

    @PostMapping("/leave-requests/{id}/cancel")
    @PreAuthorize("hasAuthority('leave:cancel-approved')")
    public ApiResponse<LeaveRequestResponse> directCancel(@PathVariable UUID id,
            @RequestBody @Valid CancellationRequestBody body) {
        return ApiResponse.of(service.directCancel(id, body));
    }

    @GetMapping("/leave-cancellations")
    @PreAuthorize("hasAnyAuthority('leave:read:all', 'leave:read:team')")
    public ApiResponse<List<CancellationResponse>> listCancellations(
            @RequestParam(required = false) CancellationState state,
            @RequestParam(required = false) Boolean assignedToMe) {
        return ApiResponse.of(service.listCancellations(state, assignedToMe));
    }

    @PostMapping("/leave-cancellations/{id}/accept")
    @PreAuthorize("hasAnyAuthority('leave:decide:all', 'leave:decide:team')")
    public ApiResponse<CancellationResponse> acceptCancellation(@PathVariable UUID id,
            @RequestBody(required = false) DecideCancellationRequest request) {
        return ApiResponse.of(service.acceptCancellation(id, request));
    }

    @PostMapping("/leave-cancellations/{id}/decline")
    @PreAuthorize("hasAnyAuthority('leave:decide:all', 'leave:decide:team')")
    public ApiResponse<CancellationResponse> declineCancellation(@PathVariable UUID id,
            @RequestBody @Valid DecideCancellationRequest request) {
        return ApiResponse.of(service.declineCancellation(id, request));
    }

    @GetMapping("/leave-calendar")
    @PreAuthorize("hasAnyAuthority('leave:read:all', 'leave:read:team')")
    public ApiResponse<List<LeaveCalendarItem>> leaveCalendar(
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(required = false) UUID departmentId) {
        return ApiResponse.of(service.leaveCalendar(from, to, departmentId));
    }
}
