package com.kit.hrms.modules.integration.service;

import com.kit.hrms.config.HrmsProperties;
import com.kit.hrms.modules.integration.config.IntegrationProperties;
import com.kit.hrms.modules.integration.config.IntegrationProperties.CredentialConfig;
import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

/**
 * Verifies opaque service credentials by SHA-256 hash and distinguishes valid human JWTs
 * (which must receive 403 FORBIDDEN rather than 401 INVALID_CREDENTIAL per IR-HRMS-02).
 */
@Service
public class ServiceCredentialRegistry {

    private static final String HUMAN_JWT_ISSUER = "kit-hrms";

    private final IntegrationProperties properties;
    private final Clock clock;
    private final NimbusJwtDecoder humanJwtDecoder;
    private final boolean testOrConformance;

    // Test/conformance-only dynamic overlay (Rule 10: off outside test/conformance profiles).
    private final CopyOnWriteArrayList<CredentialConfig> testCredentials = new CopyOnWriteArrayList<>();
    private volatile boolean simulatedUnavailable;

    public ServiceCredentialRegistry(IntegrationProperties properties, HrmsProperties hrmsProperties,
            Clock clock, Environment environment) {
        this.properties = properties;
        this.clock = clock;
        this.testOrConformance = environment.acceptsProfiles(Profiles.of("test | conformance"));

        byte[] secret = Base64.getDecoder().decode(hrmsProperties.jwt().secret());
        SecretKey key = new SecretKeySpec(secret, "HmacSHA256");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamps, new JwtIssuerValidator(HUMAN_JWT_ISSUER)));
        this.humanJwtDecoder = decoder;
    }

    public AuthResult authenticate(String bearerToken) {
        if (testOrConformance && simulatedUnavailable) {
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Service credential registry is unavailable.");
        }
        if (bearerToken == null || bearerToken.isBlank()) {
            return AuthResult.invalid();
        }
        byte[] presentedHash = sha256Bytes(bearerToken);
        List<CredentialConfig> configured = activeCredentials();
        for (CredentialConfig cred : configured) {
            if (cred.tokenSha256() == null || cred.tokenSha256().isBlank()) {
                continue;
            }
            byte[] expectedHash = decodeHex(cred.tokenSha256());
            if (expectedHash != null && MessageDigest.isEqual(presentedHash, expectedHash)) {
                return validateCredential(cred);
            }
        }
        if (isValidHumanJwt(bearerToken)) {
            return AuthResult.humanToken();
        }
        return AuthResult.invalid();
    }

    private AuthResult validateCredential(CredentialConfig cred) {
        if (cred.revoked()) {
            return AuthResult.invalid();
        }
        Instant now = clock.instant();
        if (cred.validFrom() != null && now.isBefore(cred.validFrom())) {
            return AuthResult.invalid();
        }
        if (cred.expiresAt() != null && !now.isBefore(cred.expiresAt())) {
            return AuthResult.invalid();
        }
        if (!properties.expectedAudience().equals(cred.audience())) {
            return AuthResult.invalid();
        }
        if (properties.expectedIssuer() != null && !properties.expectedIssuer().isBlank()
                && !properties.expectedIssuer().equals(cred.issuer())) {
            return AuthResult.invalid();
        }
        if (cred.principalId() == null || cred.principalId().isBlank() || cred.consumer() == null) {
            return AuthResult.invalid();
        }
        return AuthResult.valid(new ServicePrincipal(cred.principalId(), cred.consumer(), cred.scopes()));
    }

    private boolean isValidHumanJwt(String token) {
        try {
            humanJwtDecoder.decode(token);
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public Optional<com.kit.hrms.modules.integration.entity.ServiceConsumer> consumerForPrincipal(String principalId) {
        if (principalId == null || principalId.isBlank()) {
            return Optional.empty();
        }
        return activeCredentials().stream()
                .filter(cred -> principalId.equals(cred.principalId()))
                .map(CredentialConfig::consumer)
                .filter(c -> c != null)
                .findFirst();
    }

    private List<CredentialConfig> activeCredentials() {
        if (testOrConformance && !testCredentials.isEmpty()) {
            return testCredentials;
        }
        return properties.credentials();
    }

    /** Test/conformance only: replaces credentials for the active test. */
    public void registerForTest(CredentialConfig credential) {
        requireTestOrConformance();
        testCredentials.removeIf(existing -> existing.principalId().equals(credential.principalId()));
        testCredentials.add(credential);
    }

    /** Test/conformance only: marks a principal revoked to test mid-pagination revocation (Rule 4). */
    public void revokeForTest(String principalId) {
        requireTestOrConformance();
        testCredentials.replaceAll(cred -> cred.principalId().equals(principalId)
                ? new CredentialConfig(cred.principalId(), cred.consumer(), cred.audience(), cred.issuer(),
                        cred.scopes(), cred.tokenSha256(), cred.validFrom(), cred.expiresAt(), true)
                : cred);
    }

    /** Test/conformance only: simulates credential registry outage (Check #10). */
    public void setUnavailableForTest(boolean unavailable) {
        requireTestOrConformance();
        this.simulatedUnavailable = unavailable;
    }

    /** Test/conformance only: clears dynamic test overrides. */
    public void resetTestOverrides() {
        requireTestOrConformance();
        testCredentials.clear();
        simulatedUnavailable = false;
    }

    private void requireTestOrConformance() {
        if (!testOrConformance) {
            throw new IllegalStateException("Test controls are only available in test or conformance profiles.");
        }
    }

    public static String sha256Hex(String rawToken) {
        return HexFormat.of().formatHex(sha256Bytes(rawToken));
    }

    private static byte[] sha256Bytes(String raw) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static byte[] decodeHex(String hex) {
        try {
            return HexFormat.of().parseHex(hex.trim().toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public enum AuthOutcome {
        VALID,
        INVALID_CREDENTIAL,
        HUMAN_TOKEN
    }

    public record AuthResult(AuthOutcome outcome, ServicePrincipal principal) {
        public static AuthResult valid(ServicePrincipal principal) {
            return new AuthResult(AuthOutcome.VALID, principal);
        }

        public static AuthResult invalid() {
            return new AuthResult(AuthOutcome.INVALID_CREDENTIAL, null);
        }

        public static AuthResult humanToken() {
            return new AuthResult(AuthOutcome.HUMAN_TOKEN, null);
        }
    }
}
