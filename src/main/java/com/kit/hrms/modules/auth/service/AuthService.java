package com.kit.hrms.modules.auth.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.config.HrmsProperties;
import com.kit.hrms.modules.auth.entity.AuthSession;
import com.kit.hrms.modules.auth.entity.UserAccount;
import com.kit.hrms.modules.auth.entity.UserStatus;
import com.kit.hrms.modules.auth.repository.AuthSessionRepository;
import com.kit.hrms.modules.auth.repository.UserAccountRepository;
import com.kit.hrms.security.AuthenticatedUser;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.JwtService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sign-in, refresh and sign-out. Rules: docs/features/auth.md. */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    /** Two browser tabs may refresh at once; the slower one still holds the previous token. */
    private static final Duration ROTATION_GRACE = Duration.ofSeconds(10);
    private static final Duration KEEP_EXPIRED = Duration.ofDays(30);

    private final UserAccountRepository users;
    private final AuthSessionRepository sessions;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final Clock clock;
    private final Duration refreshTtl;
    private final String unknownUserHash;

    public AuthService(UserAccountRepository users, AuthSessionRepository sessions, PasswordEncoder passwordEncoder,
            JwtService jwtService, CurrentUser currentUser, AuditRecorder audit, Clock clock,
            HrmsProperties properties) {
        this.users = users;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
        this.refreshTtl = properties.session().refreshTtl();
        this.unknownUserHash = passwordEncoder.encode(RefreshTokens.create());
    }

    /** The failure count must be saved, so the exception does not roll back. */
    @Transactional(noRollbackFor = AppException.class)
    public SignedIn login(String login, String password, String userAgent) {
        Instant now = clock.instant();
        Optional<UserAccount> found = users.findForLogin(login.strip());
        // Always compare a hash, so that an unknown user takes as long as a wrong password.
        boolean matches = passwordEncoder.matches(password,
                found.map(UserAccount::getPasswordHash).orElse(unknownUserHash));
        if (found.isEmpty() || !found.get().canSignIn(now)) {
            throw new AppException(AuthErrorCode.INVALID_CREDENTIALS);
        }
        UserAccount user = found.get();
        if (!matches) {
            user.recordFailedLogin(now);
            throw new AppException(AuthErrorCode.INVALID_CREDENTIALS);
        }
        user.recordLogin(now);
        String refreshToken = RefreshTokens.create();
        AuthSession session = sessions.save(new AuthSession(user.getId(), RefreshTokens.hash(refreshToken), now,
                now.plus(refreshTtl), shorten(userAgent)));
        return signedIn(user, session, refreshToken);
    }

    /** A session that is revoked here must stay revoked, so the exception does not roll back. */
    @Transactional(noRollbackFor = AppException.class)
    public SignedIn refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }
        Instant now = clock.instant();
        String hash = RefreshTokens.hash(refreshToken);
        AuthSession session = sessions.findByTokenHash(hash)
                .orElseThrow(() -> new AppException(CommonErrorCode.UNAUTHENTICATED));
        UserAccount user = users.findById(session.getUserId()).orElseThrow();
        if (!session.isActive(now) || user.getStatus() != UserStatus.ACTIVE) {
            throw new AppException(CommonErrorCode.SESSION_REVOKED);
        }
        if (session.isCurrentToken(hash)) {
            String next = RefreshTokens.create();
            session.rotate(RefreshTokens.hash(next), now, now.plus(refreshTtl));
            return signedIn(user, session, next);
        }
        if (now.isAfter(session.getLastUsedAt().plus(ROTATION_GRACE))) {
            log.warn("A used refresh token was presented again; session {} is revoked", session.getId());
            session.revoke(now, "TOKEN_REUSE");
            throw new AppException(CommonErrorCode.SESSION_REVOKED);
        }
        return signedIn(user, session, null);
    }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            sessions.findByTokenHash(RefreshTokens.hash(refreshToken))
                    .ifPresent(session -> session.revoke(clock.instant(), "LOGOUT"));
        }
    }

    @Transactional
    public void changePassword(String currentPassword, String newPassword) {
        AuthenticatedUser caller = currentUser.get();
        UserAccount user = users.findById(caller.userId()).orElseThrow();
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new AppException(AuthErrorCode.INVALID_CREDENTIALS, "The current password is incorrect.");
        }
        PasswordPolicy.check(newPassword, user.getUsername(), user.getEmail());
        if (newPassword.equals(currentPassword)) {
            throw PasswordPolicy.violation("Choose a password that you are not using now.");
        }
        user.changePassword(passwordEncoder.encode(newPassword));
        audit.record(AuditEntry.of("auth.password-changed", "user", user.getId(), user.getEmployeeId()));
        sessions.revokeAll(user.getId(), caller.sessionId(), "PASSWORD_CHANGED", clock.instant());
    }

    @Transactional
    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Phnom_Penh")
    public void removeExpiredSessions() {
        sessions.deleteExpiredBefore(clock.instant().minus(KEEP_EXPIRED));
    }

    private SignedIn signedIn(UserAccount user, AuthSession session, String refreshToken) {
        return new SignedIn(jwtService.issue(user.getId(), session.getId()), jwtService.expiresInSeconds(),
                user.isMustChangePassword(), refreshToken);
    }

    private static String shorten(String userAgent) {
        return userAgent == null || userAgent.length() <= 255 ? userAgent : userAgent.substring(0, 255);
    }

    /** @param refreshToken null when the current cookie must be kept */
    public record SignedIn(String accessToken, long expiresIn, boolean mustChangePassword, String refreshToken) {
    }
}
