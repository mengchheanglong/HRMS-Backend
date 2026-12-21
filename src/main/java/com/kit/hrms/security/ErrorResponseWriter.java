package com.kit.hrms.security;

import com.kit.hrms.common.exception.ErrorCode;
import com.kit.hrms.common.response.ErrorResponse;
import com.kit.hrms.config.RequestIdFilter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Writes the standard error body from the filter chain, where the exception handler does not apply. */
@Component
class ErrorResponseWriter {

    private final JsonMapper json;
    private final Clock clock;

    ErrorResponseWriter(JsonMapper json, Clock clock) {
        this.json = json;
        this.clock = clock;
    }

    void write(HttpServletResponse response, ErrorCode code) throws IOException {
        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8);
        response.getOutputStream().write(json.writeValueAsBytes(ErrorResponse.of(code, code.defaultMessage(),
                List.of(), RequestIdFilter.currentRequestId(), clock.instant())));
    }
}
