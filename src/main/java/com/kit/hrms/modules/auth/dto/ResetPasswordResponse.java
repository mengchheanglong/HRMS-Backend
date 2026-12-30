package com.kit.hrms.modules.auth.dto;

public record ResetPasswordResponse(UserResponse user, String temporaryPassword) {

    @Override
    public String toString() {
        return "ResetPasswordResponse[temporaryPassword=<redacted>]";
    }
}
