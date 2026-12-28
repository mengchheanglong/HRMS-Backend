package com.kit.hrms.modules.integration.security;

import com.kit.hrms.modules.integration.entity.ServiceOperation;
import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import com.kit.hrms.modules.integration.service.IntegrationAccessLogService;
import com.kit.hrms.modules.integration.service.IntegrationAccessLogService.AccessLogRecord;
import com.kit.hrms.modules.integration.service.ServiceApiException;
import com.kit.hrms.modules.integration.service.ServiceCredentialRegistry;
import com.kit.hrms.modules.integration.service.ServiceCredentialRegistry.AuthOutcome;
import com.kit.hrms.modules.integration.service.ServiceCredentialRegistry.AuthResult;
import com.kit.hrms.modules.integration.service.ServicePrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Enforces checks #1 through #5 of docs/features/integration.md in exact order,
 * applies required response headers, and records every request in integration_access_log.
 * Not a @Component bean: registered only inside IntegrationSecurityConfig for /api/v1/hrms/**.
 */
public class ServiceApiFilter extends OncePerRequestFilter {

    public static final String ATTR_PRINCIPAL = "hrms.integration.principal";
    public static final String ATTR_CORRELATION_ID = "hrms.integration.correlationId";
    public static final String ATTR_SNAPSHOT_ID = "hrms.integration.snapshotId";
    public static final String ATTR_RECORD_COUNT = "hrms.integration.recordCount";
    public static final String ATTR_ERROR_CODE = "hrms.integration.errorCode";

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Pattern SAFE_CORRELATION_ID = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");

    private final ServiceCredentialRegistry credentialRegistry;
    private final ServiceProblemWriter problemWriter;
    private final IntegrationAccessLogService accessLog;

    ServiceApiFilter(ServiceCredentialRegistry credentialRegistry, ServiceProblemWriter problemWriter,
            IntegrationAccessLogService accessLog) {
        this.credentialRegistry = credentialRegistry;
        this.problemWriter = problemWriter;
        this.accessLog = accessLog;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long startNanos = System.nanoTime();
        Optional<ServiceOperation> operationOpt = ServiceOperation.fromPath(request.getRequestURI());
        String operationName = operationOpt.map(Enum::name).orElse(request.getRequestURI());

        String rawCorrelationId = request.getHeader(ServiceProblemWriter.CORRELATION_ID_HEADER);
        boolean correlationIdInvalid = rawCorrelationId != null && !SAFE_CORRELATION_ID.matcher(rawCorrelationId).matches();
        String correlationId = (rawCorrelationId == null || correlationIdInvalid)
                ? UUID.randomUUID().toString()
                : rawCorrelationId;
        request.setAttribute(ATTR_CORRELATION_ID, correlationId);

        String caller = null;
        try {
            // Check #1: Credential validity (missing, unknown, expired, revoked, wrong issuer or audience)
            String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
                writeProblem(request, response, ServiceProblemCode.INVALID_CREDENTIAL, null, correlationId, null);
                return;
            }
            String token = authHeader.substring(BEARER_PREFIX.length());
            AuthResult auth;
            try {
                auth = credentialRegistry.authenticate(token);
            } catch (ServiceApiException ex) {
                writeProblem(request, response, ex.code(), ex.getMessage(), correlationId, ex.retryAfterSeconds());
                return;
            }
            if (auth.outcome() == AuthOutcome.INVALID_CREDENTIAL) {
                writeProblem(request, response, ServiceProblemCode.INVALID_CREDENTIAL, null, correlationId, null);
                return;
            }
            // Check #2: Valid token, but a human token
            if (auth.outcome() == AuthOutcome.HUMAN_TOKEN) {
                writeProblem(request, response, ServiceProblemCode.FORBIDDEN,
                        "Human tokens are not accepted on service API endpoints.", correlationId, null);
                return;
            }

            ServicePrincipal principal = auth.principal();
            caller = principal.principalId();
            request.setAttribute(ATTR_PRINCIPAL, principal);

            // Unknown path under /api/v1/hrms/** -> 404 NOT_FOUND
            if (operationOpt.isEmpty()) {
                writeProblem(request, response, ServiceProblemCode.NOT_FOUND, null, correlationId, null);
                return;
            }
            if (!HttpMethod.GET.matches(request.getMethod())) {
                writeProblem(request, response, ServiceProblemCode.METHOD_NOT_ALLOWED, null, correlationId, null);
                return;
            }

            // Check #2 (continued): Wrong consumer (e.g. LMS on non-status endpoints) or missing scope
            ServiceOperation operation = operationOpt.get();
            if (!operation.allowedConsumers().contains(principal.consumer())
                    || !principal.scopes().contains(operation.requiredScope())) {
                writeProblem(request, response, ServiceProblemCode.FORBIDDEN, null, correlationId, null);
                return;
            }

            // Check #3: Invalid correlation ID (answer has a new one and never repeats bad text)
            if (correlationIdInvalid) {
                writeProblem(request, response, ServiceProblemCode.MALFORMED_REQUEST,
                        "The X-Correlation-ID header is invalid.", correlationId, null);
                return;
            }

            // Check #4: Missing X-KIT-Contract-Version
            String contractVersion = request.getHeader(ServiceProblemWriter.CONTRACT_VERSION_HEADER);
            if (contractVersion == null || contractVersion.isBlank()) {
                writeProblem(request, response, ServiceProblemCode.MISSING_CONTRACT_VERSION, null, correlationId, null);
                return;
            }

            // Check #5: Unsupported X-KIT-Contract-Version
            if (!ServiceProblemWriter.CONTRACT_VERSION.equals(contractVersion)) {
                writeProblem(request, response, ServiceProblemCode.CONTRACT_VERSION_UNSUPPORTED, null, correlationId, null);
                return;
            }

            problemWriter.applyStandardHeaders(response, correlationId);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(new PreAuthenticatedAuthenticationToken(
                    principal, null, AuthorityUtils.createAuthorityList("ROLE_SERVICE_CALLER")));
            SecurityContextHolder.setContext(context);

            chain.doFilter(request, response);
        } finally {
            int durationMs = (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - startNanos) / 1_000_000L);
            String snapshotId = (String) request.getAttribute(ATTR_SNAPSHOT_ID);
            Integer recordCount = (Integer) request.getAttribute(ATTR_RECORD_COUNT);
            String errorCode = (String) request.getAttribute(ATTR_ERROR_CODE);
            accessLog.record(new AccessLogRecord(
                    caller,
                    operationName,
                    correlationId,
                    response.getStatus(),
                    errorCode,
                    snapshotId,
                    recordCount != null ? recordCount : 0,
                    durationMs));
            SecurityContextHolder.clearContext();
        }
    }

    private void writeProblem(HttpServletRequest request, HttpServletResponse response, ServiceProblemCode code,
            String detail, String correlationId, Long retryAfterSeconds) throws IOException {
        request.setAttribute(ATTR_ERROR_CODE, code.name());
        problemWriter.write(response, code, detail, correlationId, retryAfterSeconds);
    }
}
