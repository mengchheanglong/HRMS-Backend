package com.kit.hrms.modules.auth.entity;

import com.kit.hrms.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class UserAccount extends BaseEntity {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(15);

    @Column(nullable = false, updatable = false)
    private String externalId;

    @Column(nullable = false)
    private String username;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    private UUID employeeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status;

    @Column(nullable = false)
    private boolean mustChangePassword;

    @Column(nullable = false)
    private int failedAttempts;

    private Instant lockedUntil;

    private Instant lastLoginAt;

    protected UserAccount() {
    }

    public UserAccount(String externalId, String username, String email, String passwordHash, UUID employeeId) {
        this.externalId = externalId;
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.employeeId = employeeId;
        this.status = UserStatus.ACTIVE;
        this.mustChangePassword = true;
    }

    public boolean canSignIn(Instant now) {
        return status == UserStatus.ACTIVE && (lockedUntil == null || !now.isBefore(lockedUntil));
    }

    public void recordFailedLogin(Instant now) {
        failedAttempts++;
        if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
            lockedUntil = now.plus(LOCK_TIME);
            failedAttempts = 0;
        }
    }

    public void recordLogin(Instant now) {
        failedAttempts = 0;
        lockedUntil = null;
        lastLoginAt = now;
    }

    public void changePassword(String newHash) {
        passwordHash = newHash;
        mustChangePassword = false;
    }

    public void deactivate() {
        status = UserStatus.DEACTIVATED;
    }

    public void activate() {
        status = UserStatus.ACTIVE;
        failedAttempts = 0;
        lockedUntil = null;
    }

    public void updateDetails(String username, String email, UUID employeeId) {
        this.username = username;
        this.email = email;
        this.employeeId = employeeId;
    }

    public void resetPassword(String newHash) {
        this.passwordHash = newHash;
        this.mustChangePassword = true;
        this.failedAttempts = 0;
        this.lockedUntil = null;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UUID getEmployeeId() {
        return employeeId;
    }

    public UserStatus getStatus() {
        return status;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }
}
