package com.kit.hrms.modules.integration.controller;

import com.kit.hrms.modules.integration.dto.ServiceProblemDetail;
import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import com.kit.hrms.modules.integration.security.ServiceApiFilter;
import com.kit.hrms.modules.integration.security.ServiceProblemWriter;
import com.kit.hrms.modules.integration.service.ServiceApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps service API controller exceptions to RFC 9457 application/problem+json. */
@RestControllerAdvice(assignableTypes = ServiceApiController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class ServiceApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ServiceApiExceptionHandler.class);

    @ExceptionHandler(ServiceApiException.class)
    ResponseEntity<ServiceProblemDetail> handleServiceApi(ServiceApiException ex, HttpServletRequest request) {
        return build(ex.code(), ex.getMessage(), ex.retryAfterSeconds(), request);
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ServiceProblemDetail> handleDataAccess(DataAccessException ex, HttpServletRequest request) {
        log.error("Service API data store error: {}", ex.getClass().getSimpleName());
        return build(ServiceProblemCode.DEPENDENCY_UNAVAILABLE, null, null, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ServiceProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unexpected service API error", ex);
        return build(ServiceProblemCode.INTERNAL_ERROR, null, null, request);
    }

    private ResponseEntity<ServiceProblemDetail> build(ServiceProblemCode code, String detail,
            Long retryAfterSeconds, HttpServletRequest request) {
        String correlationId = correlationId(request);
        request.setAttribute(ServiceApiFilter.ATTR_ERROR_CODE, code.name());

        HttpHeaders headers = new HttpHeaders();
        headers.set(ServiceProblemWriter.CONTRACT_VERSION_HEADER, ServiceProblemWriter.CONTRACT_VERSION);
        headers.set(ServiceProblemWriter.CORRELATION_ID_HEADER, correlationId);
        headers.set(HttpHeaders.CACHE_CONTROL, "no-store");
        if (code == ServiceProblemCode.RATE_LIMITED && retryAfterSeconds != null) {
            headers.set(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1L, retryAfterSeconds)));
        }

        return ResponseEntity.status(code.status())
                .headers(headers)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ServiceProblemDetail.of(code, detail, correlationId));
    }

    private static String correlationId(HttpServletRequest request) {
        Object attr = request.getAttribute(ServiceApiFilter.ATTR_CORRELATION_ID);
        return attr instanceof String s && !s.isBlank() ? s : UUID.randomUUID().toString();
    }
}
