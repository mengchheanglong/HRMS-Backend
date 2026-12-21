package com.kit.hrms.common.exception;

import com.kit.hrms.common.response.ErrorResponse;
import com.kit.hrms.common.response.FieldErrorDetail;
import com.kit.hrms.config.RequestIdFilter;
import java.time.Clock;
import java.util.List;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every exception into the body described in docs/api-conventions.md, section 4. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(AppException.class)
    ResponseEntity<Object> handleApp(AppException ex) {
        HttpHeaders headers = new HttpHeaders();
        if (ex instanceof RateLimitedException limited) {
            headers.set(HttpHeaders.RETRY_AFTER, Long.toString(limited.retryAfterSeconds()));
        }
        return build(ex.code(), ex.getMessage(), ex.fieldErrors(), headers);
    }

    /** Thrown by @PreAuthorize. Missing sign-in is handled earlier, by the filter chain. */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex) {
        return build(CommonErrorCode.ACCESS_DENIED);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<Object> handleStale(OptimisticLockingFailureException ex) {
        return build(CommonErrorCode.STALE_VERSION);
    }

    /** Final guard. Services check first, so this is reached only when two requests race. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> handleIntegrity(DataIntegrityViolationException ex) {
        // The driver's message can contain personal data, so only the type is logged.
        log.warn("Database constraint refused a change: {}", ex.getClass().getSimpleName());
        return build(CommonErrorCode.DUPLICATE, "This change conflicts with existing data.", List.of(),
                new HttpHeaders());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return build(CommonErrorCode.INTERNAL_ERROR);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldErrorDetail> errors = Stream.concat(
                ex.getFieldErrors().stream().map(GlobalExceptionHandler::toDetail),
                ex.getGlobalErrors().stream()
                        .map(error -> new FieldErrorDetail(null, error.getCode(), error.getDefaultMessage())))
                .toList();
        return build(CommonErrorCode.VALIDATION_FAILED, errors);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldErrorDetail> errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> error instanceof FieldError fieldError ? toDetail(fieldError)
                                : new FieldErrorDetail(result.getMethodParameter().getParameterName(), "INVALID",
                                        error.getDefaultMessage())))
                .toList();
        return build(CommonErrorCode.VALIDATION_FAILED, errors);
    }

    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return build(CommonErrorCode.FILE_TOO_LARGE);
    }

    /** Every other framework exception, such as unreadable JSON or an unknown path. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        CommonErrorCode code = switch (status.value()) {
            case 404 -> CommonErrorCode.NOT_FOUND;
            case 405 -> CommonErrorCode.METHOD_NOT_ALLOWED;
            case 415 -> CommonErrorCode.FILE_TYPE_NOT_ALLOWED;
            default -> status.is4xxClientError() ? CommonErrorCode.MALFORMED_REQUEST : CommonErrorCode.INTERNAL_ERROR;
        };
        if (code == CommonErrorCode.INTERNAL_ERROR && !(ex instanceof ErrorResponseException)) {
            log.error("Unexpected framework error", ex);
        }
        return build(code);
    }

    private static FieldErrorDetail toDetail(FieldError error) {
        return new FieldErrorDetail(error.getField(), error.getCode(), error.getDefaultMessage());
    }

    private ResponseEntity<Object> build(ErrorCode code) {
        return build(code, List.of());
    }

    private ResponseEntity<Object> build(ErrorCode code, List<FieldErrorDetail> fieldErrors) {
        return build(code, code.defaultMessage(), fieldErrors, new HttpHeaders());
    }

    private ResponseEntity<Object> build(ErrorCode code, String message, List<FieldErrorDetail> fieldErrors,
            HttpHeaders headers) {
        return new ResponseEntity<>(ErrorResponse.of(code, message, fieldErrors, RequestIdFilter.currentRequestId(),
                clock.instant()), headers, code.status());
    }
}
