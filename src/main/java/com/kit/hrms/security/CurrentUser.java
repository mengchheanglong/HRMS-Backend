package com.kit.hrms.security;

import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Who is calling. Identity always comes from here, never from request data. */
@Component
public class CurrentUser {

    public AuthenticatedUser get() {
        return find().orElseThrow(() -> new AppException(CommonErrorCode.UNAUTHENTICATED));
    }

    public UUID userId() {
        return get().userId();
    }

    public Optional<UUID> findUserId() {
        return find().map(AuthenticatedUser::userId);
    }

    /** The caller's employee, required by every {@code /me} endpoint about employee data. */
    public UUID employeeId() {
        UUID employeeId = get().employeeId();
        if (employeeId == null) {
            throw new AppException(CommonErrorCode.NO_EMPLOYEE_PROFILE);
        }
        return employeeId;
    }

    public Set<String> permissions() {
        return get().permissions();
    }

    public boolean has(String permission) {
        return get().permissions().contains(permission);
    }

    public boolean isSelf(UUID employeeId) {
        return employeeId != null && employeeId.equals(get().employeeId());
    }

    private Optional<AuthenticatedUser> find() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user
                ? Optional.of(user) : Optional.empty();
    }
}
