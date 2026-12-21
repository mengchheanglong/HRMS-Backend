package com.kit.hrms.modules.auth.service;

import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.response.FieldErrorDetail;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** See docs/security.md, section 1. bcrypt ignores everything after 72 bytes, so longer input is refused. */
final class PasswordPolicy {

    private PasswordPolicy() {
    }

    static void check(String password, String username, String email) {
        int length = password.codePointCount(0, password.length());
        if (length < 12 || length > 64 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw violation("Use 12 to 64 characters.");
        }
        if (password.equalsIgnoreCase(username) || password.equalsIgnoreCase(email)) {
            throw violation("The password cannot be your username or email.");
        }
    }

    static AppException violation(String message) {
        return new AppException(AuthErrorCode.PASSWORD_POLICY, message,
                List.of(new FieldErrorDetail("newPassword", AuthErrorCode.PASSWORD_POLICY.name(), message)));
    }
}
