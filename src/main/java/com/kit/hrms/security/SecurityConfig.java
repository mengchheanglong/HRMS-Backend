package com.kit.hrms.security;

import com.kit.hrms.common.exception.CommonErrorCode;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration
@EnableMethodSecurity
class SecurityConfig {

    /** Everything else needs a token. Keep in step with docs/security.md, section 2. */
    private static final RequestMatcher PUBLIC = new OrRequestMatcher(
            path(HttpMethod.POST, "/api/v1/auth/login"),
            path(HttpMethod.POST, "/api/v1/auth/refresh"),
            path(HttpMethod.POST, "/api/v1/auth/logout"),
            path(HttpMethod.GET, "/api/v1/public/**"),
            path(HttpMethod.POST, "/api/v1/public/jobs/*/applications"),
            path(HttpMethod.GET, "/actuator/health"),
            // Springdoc is disabled in prod, so these paths return 404 there.
            path(HttpMethod.GET, "/v3/api-docs/**"),
            path(HttpMethod.GET, "/swagger-ui/**"),
            path(HttpMethod.GET, "/swagger-ui.html"));

    private static RequestMatcher path(HttpMethod method, String pattern) {
        return PathPatternRequestMatcher.withDefaults().matcher(method, pattern);
    }

    static boolean isPublic(HttpServletRequest request) {
        return PUBLIC.matches(request);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService, SessionVerifier sessions,
            ErrorResponseWriter errors) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable) // Header tokens; cookie endpoints check Origin instead.
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.SAME_ORIGIN)))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(PUBLIC).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, ex) ->
                                errors.write(response, CommonErrorCode.UNAUTHENTICATED))
                        .accessDeniedHandler((request, response, ex) ->
                                errors.write(response, CommonErrorCode.ACCESS_DENIED)))
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, sessions, errors),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(12)));
    }
}
