package com.kit.hrms.modules.integration.entity;

import java.util.Optional;
import java.util.Set;

/** Fixed service operations of the AMS/LMS contract (docs/features/integration.md). */
public enum ServiceOperation {
    LIST_ORG_UNITS("/api/v1/hrms/directory/units", "hrms.units.read", Set.of(ServiceConsumer.AMS)),
    LIST_EMPLOYEE_DIRECTORY("/api/v1/hrms/directory/employees", "hrms.employees.read", Set.of(ServiceConsumer.AMS)),
    LIST_EMPLOYEE_STATUSES("/api/v1/hrms/employee-statuses", "hrms.employee_statuses.read",
            Set.of(ServiceConsumer.AMS, ServiceConsumer.LMS)),
    LIST_AVAILABILITY("/api/v1/hrms/availability", "hrms.availability.read", Set.of(ServiceConsumer.AMS));

    private final String path;
    private final String requiredScope;
    private final Set<ServiceConsumer> allowedConsumers;

    ServiceOperation(String path, String requiredScope, Set<ServiceConsumer> allowedConsumers) {
        this.path = path;
        this.requiredScope = requiredScope;
        this.allowedConsumers = allowedConsumers;
    }

    public String path() {
        return path;
    }

    public String requiredScope() {
        return requiredScope;
    }

    public Set<ServiceConsumer> allowedConsumers() {
        return allowedConsumers;
    }

    public static Optional<ServiceOperation> fromPath(String requestUri) {
        for (ServiceOperation op : values()) {
            if (op.path.equals(requestUri)) {
                return Optional.of(op);
            }
        }
        return Optional.empty();
    }
}
