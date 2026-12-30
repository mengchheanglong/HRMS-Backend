package com.kit.hrms.modules.auth.dto;

import java.util.List;

public record RoleResponse(String code, String name, String description, List<String> permissions) {
}
