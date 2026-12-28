package com.kit.hrms.modules.integration.entity;

import org.springframework.http.HttpStatus;

/** Fixed error codes of the service API (application/problem+json). */
public enum ServiceProblemCode {
    INVALID_CREDENTIAL(HttpStatus.UNAUTHORIZED, "urn:kit:hrms:problem:invalid-credential",
            "Invalid Credential", "A valid service credential is required."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "urn:kit:hrms:problem:forbidden",
            "Forbidden", "The caller is not authorized for this operation."),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "urn:kit:hrms:problem:malformed-request",
            "Malformed Request", "The request headers are malformed."),
    MISSING_CONTRACT_VERSION(HttpStatus.BAD_REQUEST, "urn:kit:hrms:problem:missing-contract-version",
            "Missing Contract Version", "The X-KIT-Contract-Version header is required."),
    CONTRACT_VERSION_UNSUPPORTED(HttpStatus.CONFLICT, "urn:kit:hrms:problem:contract-version-unsupported",
            "Contract Version Unsupported", "Only contract version 1.0.0 is supported."),
    INVALID_QUERY(HttpStatus.BAD_REQUEST, "urn:kit:hrms:problem:invalid-query",
            "Invalid Query", "One or more query parameters are invalid."),
    INVALID_CURSOR(HttpStatus.BAD_REQUEST, "urn:kit:hrms:problem:invalid-cursor",
            "Invalid Cursor", "The cursor is unknown or does not belong to this caller and operation."),
    SNAPSHOT_EXPIRED(HttpStatus.CONFLICT, "urn:kit:hrms:problem:snapshot-expired",
            "Snapshot Expired", "The snapshot for this cursor has expired. Start a new read without a cursor."),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "urn:kit:hrms:problem:rate-limited",
            "Rate Limited", "Too many live snapshots for this caller."),
    DEPENDENCY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "urn:kit:hrms:problem:dependency-unavailable",
            "Dependency Unavailable", "A required service dependency is unavailable or inconsistent."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "urn:kit:hrms:problem:not-found",
            "Not Found", "The requested service operation does not exist."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "urn:kit:hrms:problem:method-not-allowed",
            "Method Not Allowed", "Only GET is allowed on service API endpoints."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "urn:kit:hrms:problem:internal-error",
            "Internal Error", "An unexpected error occurred.");

    private final HttpStatus status;
    private final String type;
    private final String title;
    private final String defaultDetail;

    ServiceProblemCode(HttpStatus status, String type, String title, String defaultDetail) {
        this.status = status;
        this.type = type;
        this.title = title;
        this.defaultDetail = defaultDetail;
    }

    public HttpStatus status() {
        return status;
    }

    public String type() {
        return type;
    }

    public String title() {
        return title;
    }

    public String defaultDetail() {
        return defaultDetail;
    }
}
