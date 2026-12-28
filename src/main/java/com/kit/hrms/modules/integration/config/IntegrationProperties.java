package com.kit.hrms.modules.integration.config;

import com.kit.hrms.modules.integration.entity.ServiceConsumer;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Protected service credential registry configuration.
 * HRMS screens keep working when no credentials are configured (Rule 9).
 */
@ConfigurationProperties("hrms.integration")
public record IntegrationProperties(
        String expectedAudience,
        String expectedIssuer,
        List<CredentialConfig> credentials) {

    public static final String DEFAULT_AUDIENCE = "kit-capstone-hrms-api";

    public IntegrationProperties {
        expectedAudience = (expectedAudience == null || expectedAudience.isBlank())
                ? DEFAULT_AUDIENCE : expectedAudience;
        credentials = credentials == null ? List.of() : List.copyOf(credentials);
    }

    public record CredentialConfig(
            String principalId,
            ServiceConsumer consumer,
            String audience,
            String issuer,
            Set<String> scopes,
            String tokenSha256,
            Instant validFrom,
            Instant expiresAt,
            boolean revoked) {

        public CredentialConfig {
            scopes = scopes == null ? Set.of() : Set.copyOf(scopes);
        }
    }
}
