package com.kit.hrms.modules.employment.api;

import java.util.Optional;
import java.util.UUID;

public interface EmploymentLookup {

    Optional<AppointmentRef> currentAppointment(UUID employeeId);

    AppointmentRef getAppointment(UUID appointmentId);

    boolean departmentHasCurrentAppointments(UUID departmentId);

    boolean positionHasCurrentAppointments(UUID positionId);
}
