package com.kit.hrms.modules.auth.controller;

import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.config.HrmsProperties;
import com.kit.hrms.modules.auth.dto.ChangePasswordRequest;
import com.kit.hrms.modules.auth.dto.CurrentUserResponse;
import com.kit.hrms.modules.auth.dto.LoginRequest;
import com.kit.hrms.modules.auth.dto.TokenResponse;
import com.kit.hrms.modules.auth.service.AuthService;
import com.kit.hrms.modules.auth.service.CurrentUserService;
import com.kit.hrms.security.RateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "auth")
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    private static final String COOKIE = "hrms_refresh";
    /** Only cleans up the browser. The server ends the session long before, after its inactivity time. */
    private static final Duration COOKIE_MAX_AGE = Duration.ofDays(1);

    private final AuthService authService;
    private final CurrentUserService currentUserService;
    private final RateLimiter rateLimiter;
    private final HrmsProperties properties;

    AuthController(AuthService authService, CurrentUserService currentUserService, RateLimiter rateLimiter,
            HrmsProperties properties) {
        this.authService = authService;
        this.currentUserService = currentUserService;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    @Operation(summary = "AUTH-01 Sign in")
    @PostMapping("/login")
    ResponseEntity<ApiResponse<TokenResponse>> login(@Valid @RequestBody LoginRequest body,
            HttpServletRequest request) {
        rateLimiter.check("login:" + request.getRemoteAddr(), properties.session().loginsPerMinute(),
                Duration.ofMinutes(1));
        return tokens(authService.login(body.username(), body.password(),
                request.getHeader(HttpHeaders.USER_AGENT)));
    }

    @Operation(summary = "AUTH-01 Get a new access token")
    @PostMapping("/refresh")
    ResponseEntity<ApiResponse<TokenResponse>> refresh(
            @CookieValue(name = COOKIE, required = false) String refreshToken,
            @RequestHeader(name = HttpHeaders.ORIGIN, required = false) String origin) {
        requireOwnOrigin(origin);
        return tokens(authService.refresh(refreshToken));
    }

    @Operation(summary = "AUTH-01 Sign out")
    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = COOKIE, required = false) String refreshToken,
            @RequestHeader(name = HttpHeaders.ORIGIN, required = false) String origin) {
        requireOwnOrigin(origin);
        authService.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString()).build();
    }

    @Operation(summary = "AUTH-04 Get the signed-in user")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/me")
    ApiResponse<CurrentUserResponse> me() {
        return ApiResponse.of(currentUserService.get());
    }

    @Operation(summary = "AUTH-02 Change own password")
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/change-password")
    ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest body) {
        authService.changePassword(body.currentPassword(), body.newPassword());
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<ApiResponse<TokenResponse>> tokens(AuthService.SignedIn result) {
        ResponseEntity.BodyBuilder response = ResponseEntity.ok();
        if (result.refreshToken() != null) {
            response.header(HttpHeaders.SET_COOKIE,
                    cookie(result.refreshToken(), COOKIE_MAX_AGE).toString());
        }
        return response.body(ApiResponse.of(new TokenResponse(result.accessToken(), "Bearer", result.expiresIn(),
                result.mustChangePassword())));
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(properties.session().secureCookie())
                .sameSite("Strict").path("/api/v1/auth").maxAge(maxAge).build();
    }

    /** CSRF guard for the two endpoints that rely on the cookie. */
    private void requireOwnOrigin(String origin) {
        if (!properties.publicOrigin().equals(origin)) {
            throw new AppException(CommonErrorCode.ACCESS_DENIED);
        }
    }
}
