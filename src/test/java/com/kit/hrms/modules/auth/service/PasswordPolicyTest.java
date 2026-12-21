package com.kit.hrms.modules.auth.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kit.hrms.common.exception.AppException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTest {

    // The last value is 25 Khmer characters: long enough, but 75 bytes.
    @ParameterizedTest
    @ValueSource(strings = {"elevenchars", "Long.User.Name", "long@test.example",
        "កកកកកកកកកកកកកកកកកកកកកកកកក"})
    @DisplayName("AUTH-02 refuses short, oversized and name-based passwords")
    void refuses(String password) {
        assertThatThrownBy(() -> PasswordPolicy.check(password, "long.user.name", "long@test.example"))
                .isInstanceOf(AppException.class);
    }

    @Test
    void accepts() {
        assertThatCode(() -> PasswordPolicy.check("twelve-chars", "someone", "someone@test.example"))
                .doesNotThrowAnyException();
    }
}
