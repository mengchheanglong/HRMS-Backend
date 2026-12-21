package com.kit.hrms.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Settings that come from the environment. Business settings live in the database. */
@Validated
@ConfigurationProperties("hrms")
public record HrmsProperties(
        @NotBlank String publicOrigin,
        @NotNull @Valid Jwt jwt,
        @NotNull @Valid Session session,
        @NotNull @Valid Storage storage,
        @NotNull BootstrapAdmin bootstrapAdmin,
        String demoPassword) {

    /** @param secret at least 32 random bytes, Base64 encoded */
    public record Jwt(@NotBlank String secret, @NotNull Duration accessTtl) {
    }

    /** @param loginsPerMinute sign-in attempts allowed from one address */
    public record Session(@NotNull Duration refreshTtl, boolean secureCookie, @Positive int loginsPerMinute) {
    }

    public record Storage(@NotBlank String endpoint, @NotBlank String accessKey, @NotBlank String secretKey,
            @NotBlank String bucket) {
    }

    public record BootstrapAdmin(String username, String email, String password) {
    }
}
