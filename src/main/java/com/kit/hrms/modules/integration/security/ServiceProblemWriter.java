package com.kit.hrms.modules.integration.security;

import com.kit.hrms.modules.integration.dto.ServiceProblemDetail;
import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Writes RFC 9457 application/problem+json responses with the required service API headers. */
@Component
public class ServiceProblemWriter {

    public static final String CONTRACT_VERSION_HEADER = "X-KIT-Contract-Version";
    public static final String CORRELATION_ID_HEADER = "X-Correlation-ID";
    public static final String CONTRACT_VERSION = "1.0.0";
    public static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

    private final JsonMapper json;

    public ServiceProblemWriter(JsonMapper json) {
        this.json = json;
    }

    public void applyStandardHeaders(HttpServletResponse response, String correlationId) {
        response.setHeader(CONTRACT_VERSION_HEADER, CONTRACT_VERSION);
        response.setHeader(CORRELATION_ID_HEADER, correlationId);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    }

    public void write(HttpServletResponse response, ServiceProblemCode code, String detail,
            String correlationId, Long retryAfterSeconds) throws IOException {
        applyStandardHeaders(response, correlationId);
        if (code == ServiceProblemCode.INVALID_CREDENTIAL) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        if (code == ServiceProblemCode.RATE_LIMITED && retryAfterSeconds != null) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1L, retryAfterSeconds)));
        }
        response.setStatus(code.status().value());
        response.setContentType(PROBLEM_JSON);
        response.setCharacterEncoding(StandardCharsets.UTF_8);
        byte[] body = json.writeValueAsBytes(ServiceProblemDetail.of(code, detail, correlationId));
        response.getOutputStream().write(body);
    }
}
