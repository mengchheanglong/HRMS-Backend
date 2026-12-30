package com.kit.hrms.modules.auth.dto;

public record CreateUserResponse(UserResponse user, String temporaryPassword) {

    @Override
    public String toString() {
        return "CreateUserResponse[temporaryPassword=<redacted>]";
    }
}
