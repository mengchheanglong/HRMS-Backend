package com.kit.hrms.modules.auth.entity;

import com.kit.hrms.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One signed-in browser. Only hashes of refresh tokens are stored. */
@Entity
@Table(name = "auth_sessions")
public class AuthSession extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false)
    private String refreshTokenHash;

    private String previousTokenHash;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant revokedAt;

    private String revokedReason;

    private String userAgent;

    /** Also the time of the last rotation. */
    @Column(nullable = false)
    private Instant lastUsedAt;

    protected AuthSession() {
    }

    public AuthSession(UUID userId, String refreshTokenHash, Instant now, Instant expiresAt, String userAgent) {
        this.userId = userId;
        this.refreshTokenHash = refreshTokenHash;
        this.lastUsedAt = now;
        this.expiresAt = expiresAt;
        this.userAgent = userAgent;
    }

    public boolean isActive(Instant now) {
        return revokedAt == null && now.isBefore(expiresAt);
    }

    public boolean isCurrentToken(String hash) {
        return refreshTokenHash.equals(hash);
    }

    public void rotate(String newHash, Instant now, Instant newExpiry) {
        previousTokenHash = refreshTokenHash;
        refreshTokenHash = newHash;
        lastUsedAt = now;
        expiresAt = newExpiry;
    }

    public void revoke(Instant now, String reason) {
        if (revokedAt == null) {
            revokedAt = now;
            revokedReason = reason;
        }
    }

    public UUID getUserId() {
        return userId;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }
}
