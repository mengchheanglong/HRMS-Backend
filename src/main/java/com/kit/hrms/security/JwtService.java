package com.kit.hrms.security;

import com.kit.hrms.config.HrmsProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

/** Issues and reads access tokens. A valid token still needs an active session. See {@link SessionVerifier}. */
@Component
public class JwtService {

    private static final String ISSUER = "kit-hrms";
    private static final String SESSION_CLAIM = "sid";
    /** Every known development or test secret starts with this text, so production can refuse them. */
    private static final String DEVELOPMENT_SECRET_PREFIX = "development-only";

    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    private final Duration ttl;
    private final Clock clock;

    public JwtService(HrmsProperties properties, Clock clock, Environment environment) {
        byte[] secret = Base64.getDecoder().decode(properties.jwt().secret());
        if (secret.length < 32) {
            throw new IllegalStateException("JWT_SECRET must hold at least 32 bytes");
        }
        boolean local = environment.acceptsProfiles(Profiles.of("dev | test"));
        if (!local && new String(secret, java.nio.charset.StandardCharsets.UTF_8).startsWith(DEVELOPMENT_SECRET_PREFIX)) {
            throw new IllegalStateException("JWT_SECRET is a development value. Set a random secret");
        }
        SecretKey key = new SecretKeySpec(secret, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        this.decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamps, new JwtIssuerValidator(ISSUER)));
        this.ttl = properties.jwt().accessTtl();
        this.clock = clock;
    }

    public String issue(UUID userId, UUID sessionId) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(ISSUER).subject(userId.toString())
                .claim(SESSION_CLAIM, sessionId.toString()).issuedAt(now).expiresAt(now.plus(ttl)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    public long expiresInSeconds() {
        return ttl.toSeconds();
    }

    /** Empty when the token is malformed, forged or expired. */
    Optional<TokenSubject> read(String token) {
        try {
            Jwt jwt = decoder.decode(token);
            return Optional.of(new TokenSubject(UUID.fromString(jwt.getSubject()),
                    UUID.fromString(jwt.getClaimAsString(SESSION_CLAIM))));
        } catch (JwtException | IllegalArgumentException | NullPointerException ex) {
            return Optional.empty();
        }
    }

    record TokenSubject(UUID userId, UUID sessionId) {
    }
}
