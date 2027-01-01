package com.kit.hrms.modules.auth.dto;

public record CreateUserResponse(UserResponse user, String temporaryPassword) {
}
