package com.kit.hrms.modules.employee.api;

import java.util.List;

public record UpdateContactCommand(String personalEmail, String phone, String address,
        List<EmergencyContactRef> emergencyContacts, long version) {
}
