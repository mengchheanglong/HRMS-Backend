package com.kit.hrms.modules.integration.controller;

import com.kit.hrms.modules.integration.dto.AvailabilityItem;
import com.kit.hrms.modules.integration.dto.EmployeeDirectoryItem;
import com.kit.hrms.modules.integration.dto.EmployeeStatusItem;
import com.kit.hrms.modules.integration.dto.OrgUnitItem;
import com.kit.hrms.modules.integration.dto.ServicePageResponse;
import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import com.kit.hrms.modules.integration.security.ServiceApiFilter;
import com.kit.hrms.modules.integration.service.ServiceApiException;
import com.kit.hrms.modules.integration.service.ServicePrincipal;
import com.kit.hrms.modules.integration.service.ServiceProjectionService;
import com.kit.hrms.modules.integration.service.SnapshotStore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Fixed read-only service API for AMS and LMS (IR-HRMS-01 to IR-HRMS-10). */
@RestController
@RequestMapping("/api/v1/hrms")
@Tag(name = "integration")
public class ServiceApiController {

    private static final Set<String> ALLOWED_PARAMS = Set.of("pageSize", "cursor");
    private static final int MAX_CURSOR_LENGTH = 512;

    private final ServiceProjectionService projectionService;

    public ServiceApiController(ServiceProjectionService projectionService) {
        this.projectionService = projectionService;
    }

    @GetMapping(value = "/directory/units", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "IR-HRMS-04 List organizational units")
    public ResponseEntity<ServicePageResponse<OrgUnitItem>> listOrgUnits(HttpServletRequest request) {
        return handle(request, (principal, query) ->
                projectionService.listOrgUnits(principal, query.pageSize(), query.cursor()));
    }

    @GetMapping(value = "/directory/employees", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "IR-HRMS-05 List minimal employee directory")
    public ResponseEntity<ServicePageResponse<EmployeeDirectoryItem>> listEmployeeDirectory(HttpServletRequest request) {
        return handle(request, (principal, query) ->
                projectionService.listEmployeeDirectory(principal, query.pageSize(), query.cursor()));
    }

    @GetMapping(value = "/employee-statuses", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "IR-HRMS-06 List employee employment statuses")
    public ResponseEntity<ServicePageResponse<EmployeeStatusItem>> listEmployeeStatuses(HttpServletRequest request) {
        return handle(request, (principal, query) ->
                projectionService.listEmployeeStatuses(principal, query.pageSize(), query.cursor()));
    }

    @GetMapping(value = "/availability", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "IR-HRMS-08 List approved availability windows")
    public ResponseEntity<ServicePageResponse<AvailabilityItem>> listAvailability(HttpServletRequest request) {
        return handle(request, (principal, query) ->
                projectionService.listAvailability(principal, query.pageSize(), query.cursor()));
    }

    private <T> ResponseEntity<ServicePageResponse<T>> handle(
            HttpServletRequest request,
            BiFunction<ServicePrincipal, QueryParams, ServicePageResponse<T>> loader) {
        ServicePrincipal principal = (ServicePrincipal) request.getAttribute(ServiceApiFilter.ATTR_PRINCIPAL);
        QueryParams query = parseQueryParams(request.getParameterMap());

        ServicePageResponse<T> page = loader.apply(principal, query);

        request.setAttribute(ServiceApiFilter.ATTR_SNAPSHOT_ID, page.snapshotId());
        request.setAttribute(ServiceApiFilter.ATTR_RECORD_COUNT, page.items().size());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(page);
    }

    /** Enforces Check #6 (bad pageSize, unknown parameter) and cursor length limits. */
    private static QueryParams parseQueryParams(Map<String, String[]> params) {
        for (Map.Entry<String, String[]> entry : params.entrySet()) {
            if (!ALLOWED_PARAMS.contains(entry.getKey())) {
                throw new ServiceApiException(ServiceProblemCode.INVALID_QUERY,
                        "Unknown query parameter: " + entry.getKey());
            }
            if (entry.getValue() == null || entry.getValue().length != 1) {
                throw new ServiceApiException(ServiceProblemCode.INVALID_QUERY,
                        "Query parameter must be provided once: " + entry.getKey());
            }
        }

        Integer pageSize = null;
        if (params.containsKey("pageSize")) {
            String rawSize = params.get("pageSize")[0];
            try {
                int parsed = Integer.parseInt(rawSize);
                if (parsed < 1 || parsed > SnapshotStore.MAX_PAGE_SIZE) {
                    throw new ServiceApiException(ServiceProblemCode.INVALID_QUERY,
                            "pageSize must be between 1 and " + SnapshotStore.MAX_PAGE_SIZE + ".");
                }
                pageSize = parsed;
            } catch (NumberFormatException ex) {
                throw new ServiceApiException(ServiceProblemCode.INVALID_QUERY,
                        "pageSize must be an integer between 1 and " + SnapshotStore.MAX_PAGE_SIZE + ".");
            }
        }

        String cursor = null;
        if (params.containsKey("cursor")) {
            String rawCursor = params.get("cursor")[0];
            if (rawCursor == null || rawCursor.isBlank() || rawCursor.length() > MAX_CURSOR_LENGTH) {
                throw new ServiceApiException(ServiceProblemCode.INVALID_CURSOR);
            }
            cursor = rawCursor;
        }

        return new QueryParams(pageSize, cursor);
    }

    private record QueryParams(Integer pageSize, String cursor) {
    }
}
