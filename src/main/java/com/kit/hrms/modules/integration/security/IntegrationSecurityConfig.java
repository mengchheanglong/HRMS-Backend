package com.kit.hrms.modules.integration.security;

import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import com.kit.hrms.modules.integration.service.IntegrationAccessLogService;
import com.kit.hrms.modules.integration.service.ServiceCredentialRegistry;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

/**
 * Separate security filter chain for /api/v1/hrms/** (IR-HRMS-02).
 * Evaluated before the default human-API filter chain.
 */
@Configuration
class IntegrationSecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain hrmsServiceSecurityFilterChain(
            HttpSecurity http,
            ServiceCredentialRegistry credentialRegistry,
            ServiceProblemWriter problemWriter,
            IntegrationAccessLogService accessLog) throws Exception {
        return http
                .securityMatcher("/api/v1/hrms/**")
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.SAME_ORIGIN)))
                .authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, ex) -> {
                            String corrId = correlationId(request);
                            request.setAttribute(ServiceApiFilter.ATTR_ERROR_CODE,
                                    ServiceProblemCode.INVALID_CREDENTIAL.name());
                            problemWriter.write(response, ServiceProblemCode.INVALID_CREDENTIAL, null, corrId, null);
                        })
                        .accessDeniedHandler((request, response, ex) -> {
                            String corrId = correlationId(request);
                            request.setAttribute(ServiceApiFilter.ATTR_ERROR_CODE,
                                    ServiceProblemCode.FORBIDDEN.name());
                            problemWriter.write(response, ServiceProblemCode.FORBIDDEN, null, corrId, null);
                        }))
                .addFilterBefore(new ServiceApiFilter(credentialRegistry, problemWriter, accessLog),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    private static String correlationId(jakarta.servlet.http.HttpServletRequest request) {
        Object attr = request.getAttribute(ServiceApiFilter.ATTR_CORRELATION_ID);
        return attr instanceof String s && !s.isBlank() ? s : UUID.randomUUID().toString();
    }
}
