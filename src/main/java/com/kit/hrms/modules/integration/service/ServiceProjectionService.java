package com.kit.hrms.modules.integration.service;

import com.kit.hrms.modules.employee.api.EmployeeProjectionSource;
import com.kit.hrms.modules.employee.api.PublishedEmployee;
import com.kit.hrms.modules.integration.dto.AvailabilityItem;
import com.kit.hrms.modules.integration.dto.EmployeeDirectoryItem;
import com.kit.hrms.modules.integration.dto.EmployeeStatusItem;
import com.kit.hrms.modules.integration.dto.OrgUnitItem;
import com.kit.hrms.modules.integration.dto.ServicePageResponse;
import com.kit.hrms.modules.integration.entity.ServiceOperation;
import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import com.kit.hrms.modules.leave.api.AvailabilityProjectionSource;
import com.kit.hrms.modules.leave.api.PublishedAvailability;
import com.kit.hrms.modules.organization.api.PublishedUnit;
import com.kit.hrms.modules.organization.api.UnitProjectionSource;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Captures REPEATABLE READ projections from owning module APIs and validates every published item (Rule 1, Rule 8).
 */
@Service
public class ServiceProjectionService {

    private static final Logger log = LoggerFactory.getLogger(ServiceProjectionService.class);

    private final ObjectProvider<UnitProjectionSource> unitProjectionSource;
    private final ObjectProvider<EmployeeProjectionSource> employeeProjectionSource;
    private final ObjectProvider<AvailabilityProjectionSource> availabilityProjectionSource;
    private final SnapshotStore snapshotStore;

    public ServiceProjectionService(
            ObjectProvider<UnitProjectionSource> unitProjectionSource,
            ObjectProvider<EmployeeProjectionSource> employeeProjectionSource,
            ObjectProvider<AvailabilityProjectionSource> availabilityProjectionSource,
            SnapshotStore snapshotStore) {
        this.unitProjectionSource = unitProjectionSource;
        this.employeeProjectionSource = employeeProjectionSource;
        this.availabilityProjectionSource = availabilityProjectionSource;
        this.snapshotStore = snapshotStore;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ServicePageResponse<OrgUnitItem> listOrgUnits(ServicePrincipal caller,
            Integer requestedPageSize, String cursor) {
        if (cursor != null) {
            return snapshotStore.readPage(caller, ServiceOperation.LIST_ORG_UNITS,
                    cursor, requestedPageSize, OrgUnitItem.class);
        }
        int pageSize = requestedPageSize != null ? requestedPageSize : SnapshotStore.DEFAULT_PAGE_SIZE;
        UnitProjectionSource source = unitProjectionSource.getIfAvailable();
        if (source == null) {
            log.error("ALERT: UnitProjectionSource bean is not available for LIST_ORG_UNITS");
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Organization unit projection source is unavailable.");
        }
        List<PublishedUnit> raw;
        try {
            raw = source.capture();
        } catch (DataAccessException | IllegalStateException ex) {
            log.error("ALERT: Failed to read UnitProjectionSource: {}", ex.getClass().getSimpleName());
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Organization unit data store is unavailable or inconsistent.");
        }
        List<OrgUnitItem> items = raw.stream()
                .map(this::toValidUnitItem)
                .sorted(Comparator.comparing(OrgUnitItem::unitId))
                .toList();
        validateUnitHierarchy(items);
        return snapshotStore.createSnapshot(caller, ServiceOperation.LIST_ORG_UNITS, pageSize, items);
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ServicePageResponse<EmployeeDirectoryItem> listEmployeeDirectory(ServicePrincipal caller,
            Integer requestedPageSize, String cursor) {
        if (cursor != null) {
            return snapshotStore.readPage(caller, ServiceOperation.LIST_EMPLOYEE_DIRECTORY,
                    cursor, requestedPageSize, EmployeeDirectoryItem.class);
        }
        int pageSize = requestedPageSize != null ? requestedPageSize : SnapshotStore.DEFAULT_PAGE_SIZE;
        List<PublishedEmployee> raw = captureEmployees(ServiceOperation.LIST_EMPLOYEE_DIRECTORY);
        List<EmployeeDirectoryItem> items = raw.stream()
                .map(this::toValidDirectoryItem)
                .sorted(Comparator.comparing(EmployeeDirectoryItem::employeeId))
                .toList();
        return snapshotStore.createSnapshot(caller, ServiceOperation.LIST_EMPLOYEE_DIRECTORY, pageSize, items);
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ServicePageResponse<EmployeeStatusItem> listEmployeeStatuses(ServicePrincipal caller,
            Integer requestedPageSize, String cursor) {
        if (cursor != null) {
            return snapshotStore.readPage(caller, ServiceOperation.LIST_EMPLOYEE_STATUSES,
                    cursor, requestedPageSize, EmployeeStatusItem.class);
        }
        int pageSize = requestedPageSize != null ? requestedPageSize : SnapshotStore.DEFAULT_PAGE_SIZE;
        List<PublishedEmployee> raw = captureEmployees(ServiceOperation.LIST_EMPLOYEE_STATUSES);
        List<EmployeeStatusItem> items = raw.stream()
                .map(this::toValidStatusItem)
                .sorted(Comparator.comparing(EmployeeStatusItem::employeeId))
                .toList();
        return snapshotStore.createSnapshot(caller, ServiceOperation.LIST_EMPLOYEE_STATUSES, pageSize, items);
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ServicePageResponse<AvailabilityItem> listAvailability(ServicePrincipal caller,
            Integer requestedPageSize, String cursor) {
        if (cursor != null) {
            return snapshotStore.readPage(caller, ServiceOperation.LIST_AVAILABILITY,
                    cursor, requestedPageSize, AvailabilityItem.class);
        }
        int pageSize = requestedPageSize != null ? requestedPageSize : SnapshotStore.DEFAULT_PAGE_SIZE;
        AvailabilityProjectionSource source = availabilityProjectionSource.getIfAvailable();
        if (source == null) {
            log.error("ALERT: AvailabilityProjectionSource bean is not available for LIST_AVAILABILITY");
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Availability projection source is unavailable.");
        }
        List<PublishedAvailability> raw;
        try {
            raw = source.capture();
        } catch (DataAccessException ex) {
            log.error("ALERT: Failed to read AvailabilityProjectionSource: {}", ex.getClass().getSimpleName());
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Availability data store is unavailable.");
        }
        List<AvailabilityItem> items = raw.stream()
                .map(this::toValidAvailabilityItem)
                .sorted(Comparator.comparing(AvailabilityItem::availabilityId))
                .toList();
        return snapshotStore.createSnapshot(caller, ServiceOperation.LIST_AVAILABILITY, pageSize, items);
    }

    private List<PublishedEmployee> captureEmployees(ServiceOperation operation) {
        EmployeeProjectionSource source = employeeProjectionSource.getIfAvailable();
        if (source == null) {
            log.error("ALERT: EmployeeProjectionSource bean is not available for {}", operation);
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Employee projection source is unavailable.");
        }
        try {
            return source.capture();
        } catch (DataAccessException ex) {
            log.error("ALERT: Failed to read EmployeeProjectionSource for {}: {}",
                    operation, ex.getClass().getSimpleName());
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Employee data store is unavailable.");
        }
    }

    private OrgUnitItem toValidUnitItem(PublishedUnit unit) {
        if (unit == null
                || isBlank(unit.unitId())
                || isBlank(unit.unitCode())
                || isBlank(unit.unitName())
                || isBlank(unit.unitStatus())
                || unit.revision() < 1
                || unit.updatedAt() == null) {
            log.error("ALERT: Inconsistent published unit record detected (id={})",
                    unit == null ? "null" : unit.unitId());
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Published organization unit data is inconsistent.");
        }
        return new OrgUnitItem(
                unit.unitId(),
                unit.parentUnitId(),
                unit.unitCode(),
                unit.unitName(),
                unit.unitStatus(),
                unit.revision(),
                unit.updatedAt());
    }

    /** Rejects missing parents and cycles in the published unit hierarchy (Rule 7, Rule 8). */
    private void validateUnitHierarchy(List<OrgUnitItem> items) {
        Map<String, String> parentByUnit = new HashMap<>(items.size());
        for (OrgUnitItem item : items) {
            if (parentByUnit.put(item.unitId(), item.parentUnitId()) != null) {
                log.error("ALERT: Duplicate unitId in published units (id={})", item.unitId());
                throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                        "Published organization unit data is inconsistent.");
            }
        }
        for (OrgUnitItem item : items) {
            Set<String> visited = new HashSet<>();
            String current = item.unitId();
            while (current != null) {
                if (!visited.add(current)) {
                    log.error("ALERT: Cycle detected in published organization hierarchy (id={})", current);
                    throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                            "Published organization unit hierarchy contains a cycle.");
                }
                String parent = parentByUnit.get(current);
                if (parent != null && !parentByUnit.containsKey(parent)) {
                    log.error("ALERT: Missing parent unit in published hierarchy (unit={}, parent={})",
                            current, parent);
                    throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                            "Published organization unit hierarchy references a missing parent.");
                }
                current = parent;
            }
        }
    }

    private EmployeeDirectoryItem toValidDirectoryItem(PublishedEmployee emp) {
        if (emp == null
                || isBlank(emp.employeeId())
                || isBlank(emp.displayName())
                || isBlank(emp.positionTitle())
                || emp.employmentStatus() == null
                || emp.statusEffectiveDate() == null
                || emp.revision() < 1
                || emp.updatedAt() == null) {
            log.error("ALERT: Inconsistent published employee directory record detected (id={})",
                    emp == null ? "null" : emp.employeeId());
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Published employee directory data is inconsistent.");
        }
        return new EmployeeDirectoryItem(
                emp.employeeId(),
                emp.displayName(),
                emp.workEmail(),
                emp.unitId(),
                emp.positionTitle(),
                emp.employmentStatus(),
                emp.statusEffectiveDate(),
                emp.revision(),
                emp.updatedAt());
    }

    private EmployeeStatusItem toValidStatusItem(PublishedEmployee emp) {
        if (emp == null
                || isBlank(emp.employeeId())
                || emp.employmentStatus() == null
                || emp.statusEffectiveDate() == null
                || emp.revision() < 1
                || emp.updatedAt() == null) {
            log.error("ALERT: Inconsistent published employee status record detected (id={})",
                    emp == null ? "null" : emp.employeeId());
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Published employee status data is inconsistent.");
        }
        return new EmployeeStatusItem(
                emp.employeeId(),
                emp.employmentStatus(),
                emp.statusEffectiveDate(),
                emp.revision(),
                emp.updatedAt());
    }

    private AvailabilityItem toValidAvailabilityItem(PublishedAvailability avail) {
        if (avail == null
                || isBlank(avail.availabilityId())
                || isBlank(avail.employeeId())
                || avail.startAt() == null
                || avail.endAt() == null
                || !avail.endAt().isAfter(avail.startAt())
                || isBlank(avail.availabilityStatus())
                || avail.revision() < 1
                || avail.updatedAt() == null) {
            log.error("ALERT: Inconsistent published availability record detected (id={})",
                    avail == null ? "null" : avail.availabilityId());
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Published availability data is inconsistent.");
        }
        return new AvailabilityItem(
                avail.availabilityId(),
                avail.employeeId(),
                avail.startAt(),
                avail.endAt(),
                avail.availabilityStatus(),
                avail.revision(),
                avail.updatedAt());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
