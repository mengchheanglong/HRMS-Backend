package com.kit.hrms.security;

import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.config.RequestIdFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Reads the access token, then checks the session and account in the database. Not a bean: see SecurityConfig. */
class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";
    private static final Set<String> ALLOWED_WITH_TEMPORARY_PASSWORD = Set.of(
            "/api/v1/auth/me", "/api/v1/auth/change-password");
    private static final String OWN_ACCOUNT = "/api/v1/auth/me";
    /** The client asks for it every minute, which must not keep an abandoned session alive (POL-HRMS-23). */
    private static final String UNREAD_COUNT = "/api/v1/me/notifications/unread-count";

    private final JwtService jwtService;
    private final SessionVerifier sessions;
    private final ErrorResponseWriter errors;

    JwtAuthenticationFilter(JwtService jwtService, SessionVerifier sessions, ErrorResponseWriter errors) {
        this.jwtService = jwtService;
        this.sessions = sessions;
        this.errors = errors;
    }

    /** These endpoints use the cookie or no identity, so an expired token must not block them. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return SecurityConfig.isPublic(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(PREFIX)) {
            chain.doFilter(request, response);
            return;
        }
        Optional<JwtService.TokenSubject> subject = jwtService.read(header.substring(PREFIX.length()));
        if (subject.isEmpty()) {
            errors.write(response, CommonErrorCode.UNAUTHENTICATED);
            return;
        }
        Optional<AuthenticatedUser> verified = sessions.verify(subject.get().userId(), subject.get().sessionId(),
                !request.getRequestURI().equals(UNREAD_COUNT));
        if (verified.isEmpty()) {
            errors.write(response, CommonErrorCode.SESSION_REVOKED);
            return;
        }
        AuthenticatedUser user = verified.get();
        request.setAttribute(RequestIdFilter.USER_ID_ATTRIBUTE, user.userId());
        if (!user.employmentActive() && !request.getRequestURI().equals(OWN_ACCOUNT)) {
            errors.write(response, CommonErrorCode.EMPLOYMENT_NOT_ACTIVE);
            return;
        }
        if (user.mustChangePassword() && !ALLOWED_WITH_TEMPORARY_PASSWORD.contains(request.getRequestURI())) {
            errors.write(response, CommonErrorCode.PASSWORD_CHANGE_REQUIRED);
            return;
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null,
                AuthorityUtils.createAuthorityList(user.permissions())));
        SecurityContextHolder.setContext(context);
        chain.doFilter(request, response);
    }
}
