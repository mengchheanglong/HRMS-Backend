package com.kit.hrms.modules.lifecycle.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistStatus;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistTemplateRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistTemplateResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistType;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ClearanceStatus;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.CompleteTaskRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.DepartureRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.DepartureResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.DepartureStatus;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.DepartureType;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.EquipmentRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.EquipmentResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ReasonRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ReturnEquipmentRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.StartChecklistRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.TaskRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.TaskResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.TaskStatus;
import com.kit.hrms.modules.lifecycle.service.LifecycleService;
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
public class LifecycleController {

    private final LifecycleService service;

    public LifecycleController(LifecycleService service) {
        this.service = service;
    }

    // ---- Templates ----

    @GetMapping("/checklist-templates")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<List<ChecklistTemplateResponse>> listTemplates(
            @RequestParam(required = false) ChecklistType type,
            @RequestParam(required = false) Boolean active) {
        return ApiResponse.of(service.listTemplates(type, active));
    }

    @PostMapping("/checklist-templates")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<ChecklistTemplateResponse> createTemplate(@RequestBody @Valid ChecklistTemplateRequest req) {
        return ApiResponse.of(service.createTemplate(req));
    }

    @GetMapping("/checklist-templates/{id}")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<ChecklistTemplateResponse> getTemplate(@PathVariable UUID id) {
        return ApiResponse.of(service.getTemplate(id));
    }

    @PutMapping("/checklist-templates/{id}")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<ChecklistTemplateResponse> updateTemplate(@PathVariable UUID id,
            @RequestBody @Valid ChecklistTemplateRequest req) {
        return ApiResponse.of(service.updateTemplate(id, req));
    }

    // ---- Checklists & tasks ----

    @GetMapping("/checklists")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public PagedResponse<ChecklistResponse> listChecklists(
            @RequestParam(required = false) ChecklistType type,
            @RequestParam(required = false) ChecklistStatus status,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return service.listChecklists(type, status, departmentId, employeeId, overdue, page, size, sort);
    }

    @PostMapping("/checklists")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<ChecklistResponse> startChecklist(@RequestBody @Valid StartChecklistRequest req) {
        return ApiResponse.of(service.startChecklist(req));
    }

    @GetMapping("/checklists/{id}")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<ChecklistResponse> getChecklist(@PathVariable UUID id) {
        return ApiResponse.of(service.getChecklist(id));
    }

    @PostMapping("/checklists/{id}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<TaskResponse> addTask(@PathVariable UUID id, @RequestBody @Valid TaskRequest req) {
        return ApiResponse.of(service.addTask(id, req));
    }

    @PutMapping("/checklist-tasks/{id}")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<TaskResponse> updateTask(@PathVariable UUID id, @RequestBody @Valid TaskRequest req) {
        return ApiResponse.of(service.updateTask(id, req));
    }

    @PostMapping("/checklist-tasks/{id}/complete")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<TaskResponse> completeTask(@PathVariable UUID id,
            @RequestBody(required = false) CompleteTaskRequest req) {
        return ApiResponse.of(service.completeTask(id, req == null ? null : req.note()));
    }

    @PostMapping("/checklist-tasks/{id}/reopen")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<TaskResponse> reopenTask(@PathVariable UUID id, @RequestBody @Valid ReasonRequest req) {
        return ApiResponse.of(service.reopenTask(id, req.reason()));
    }

    @PostMapping("/checklist-tasks/{id}/waive")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<TaskResponse> waiveTask(@PathVariable UUID id, @RequestBody @Valid ReasonRequest req) {
        return ApiResponse.of(service.waiveTask(id, req.reason()));
    }

    @GetMapping("/me/checklists")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ChecklistResponse>> myChecklists() {
        return ApiResponse.of(service.myChecklists());
    }

    @GetMapping("/me/checklist-tasks")
    @PreAuthorize("isAuthenticated()")
    public PagedResponse<TaskResponse> myTasks(
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.myTasks(status, page, size);
    }

    // ---- Departures ----

    @GetMapping("/departures")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public PagedResponse<DepartureResponse> listDepartures(
            @RequestParam(required = false) DepartureStatus status,
            @RequestParam(required = false) ClearanceStatus clearanceStatus,
            @RequestParam(required = false) DepartureType type,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return service.listDepartures(status, clearanceStatus, type, from, to, page, size, sort);
    }

    @PostMapping("/departures")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<DepartureResponse> createDeparture(@RequestBody @Valid DepartureRequest req) {
        return ApiResponse.of(service.createDeparture(req));
    }

    @GetMapping("/departures/{id}")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<DepartureResponse> getDeparture(@PathVariable UUID id) {
        return ApiResponse.of(service.getDeparture(id));
    }

    @PutMapping("/departures/{id}")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<DepartureResponse> updateDeparture(@PathVariable UUID id,
            @RequestBody @Valid DepartureRequest req) {
        return ApiResponse.of(service.updateDeparture(id, req));
    }

    @PostMapping("/departures/{id}/clear")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<DepartureResponse> clearDeparture(@PathVariable UUID id) {
        return ApiResponse.of(service.clearDeparture(id));
    }

    @PostMapping("/departures/{id}/cancel")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<DepartureResponse> cancelDeparture(@PathVariable UUID id, @RequestBody @Valid ReasonRequest req) {
        return ApiResponse.of(service.cancelDeparture(id, req.reason()));
    }

    // ---- Equipment ----

    @GetMapping("/equipment")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<List<EquipmentResponse>> listEquipment(
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) Boolean returned,
            @RequestParam(required = false) String q) {
        return ApiResponse.of(service.listEquipment(employeeId, returned, q));
    }

    @PostMapping("/equipment")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<EquipmentResponse> issueEquipment(@RequestBody @Valid EquipmentRequest req) {
        return ApiResponse.of(service.issueEquipment(req));
    }

    @PostMapping("/equipment/{id}/return")
    @PreAuthorize("hasAuthority('lifecycle:manage')")
    public ApiResponse<EquipmentResponse> returnEquipment(@PathVariable UUID id,
            @RequestBody @Valid ReturnEquipmentRequest req) {
        return ApiResponse.of(service.returnEquipment(id, req));
    }
}
