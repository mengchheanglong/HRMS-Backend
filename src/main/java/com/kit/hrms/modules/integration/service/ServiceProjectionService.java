package com.kit.hrms.modules.integration.service;

import com.kit.hrms.modules.employee.api.EmployeeProjectionSource;
import com.kit.hrms.modules.employee.api.PublishedEmployee;
import com.kit.hrms.modules.integration.dto.EmployeeStatusItem;
import com.kit.hrms.modules.integration.dto.ServicePageResponse;
import com.kit.hrms.modules.integration.entity.ServiceOperation;
import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import java.util.Comparator;
import java.util.List;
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

    private final ObjectProvider<EmployeeProjectionSource> employeeProjectionSource;
    private final SnapshotStore snapshotStore;

    public ServiceProjectionService(ObjectProvider<EmployeeProjectionSource> employeeProjectionSource,
            SnapshotStore snapshotStore) {
        this.employeeProjectionSource = employeeProjectionSource;
        this.snapshotStore = snapshotStore;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ServicePageResponse<EmployeeStatusItem> listEmployeeStatuses(ServicePrincipal caller,
            Integer requestedPageSize, String cursor) {
        if (cursor != null) {
            return snapshotStore.readPage(caller, ServiceOperation.LIST_EMPLOYEE_STATUSES,
                    cursor, requestedPageSize, EmployeeStatusItem.class);
        }
        int pageSize = requestedPageSize != null ? requestedPageSize : SnapshotStore.DEFAULT_PAGE_SIZE;
        EmployeeProjectionSource source = employeeProjectionSource.getIfAvailable();
        if (source == null) {
            log.error("ALERT: EmployeeProjectionSource bean is not available for LIST_EMPLOYEE_STATUSES");
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Employee status projection source is unavailable.");
        }
        List<PublishedEmployee> raw;
        try {
            raw = source.capture();
        } catch (DataAccessException ex) {
            log.error("ALERT: Failed to read EmployeeProjectionSource: {}", ex.getClass().getSimpleName());
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Employee status data store is unavailable.");
        }
        List<EmployeeStatusItem> items = raw.stream()
                .map(this::toValidStatusItem)
                .sorted(Comparator.comparing(EmployeeStatusItem::employeeId))
                .toList();
        return snapshotStore.createSnapshot(caller, ServiceOperation.LIST_EMPLOYEE_STATUSES, pageSize, items);
    }

    private EmployeeStatusItem toValidStatusItem(PublishedEmployee emp) {
        if (emp == null
                || emp.employeeId() == null || emp.employeeId().isBlank()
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
}
