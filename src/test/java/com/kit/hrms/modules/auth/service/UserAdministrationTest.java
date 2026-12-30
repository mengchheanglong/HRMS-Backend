package com.kit.hrms.modules.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.utils.ExternalIds;
import com.kit.hrms.modules.auth.entity.UserAccount;
import com.kit.hrms.modules.auth.entity.UserStatus;
import com.kit.hrms.modules.auth.repository.AuthSessionRepository;
import com.kit.hrms.modules.auth.repository.UserAccountRepository;
import com.kit.hrms.modules.auth.repository.UserAdminQueries;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.security.CurrentUser;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class UserAdministrationTest {

    @Test
    @DisplayName("AUTH-03 and AUTH-05 the last active technical operator retains the role and access")
    void preserveLastOperator() {
        UUID target = UUID.randomUUID();
        UserAccountRepository users = mock(UserAccountRepository.class);
        UserAccount account = mock(UserAccount.class);
        AuthSessionRepository sessions = mock(AuthSessionRepository.class);
        UserAdminQueries admin = mock(UserAdminQueries.class);
        UserQueries queries = mock(UserQueries.class);
        CurrentUser currentUser = mock(CurrentUser.class);
        AuditRecorder audit = mock(AuditRecorder.class);

        when(currentUser.userId()).thenReturn(UUID.randomUUID());
        when(users.findForUpdate(target)).thenReturn(Optional.of(account));
        when(account.getId()).thenReturn(target);
        when(account.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(queries.roles(target)).thenReturn(List.of("TECH_OPERATOR"));
        when(admin.existingRoles(Set.of("EMPLOYEE"))).thenReturn(Set.of("EMPLOYEE"));

        var service = new UserAdministration(users, sessions, admin, currentUser, queries, mock(EmployeeLookup.class),
                mock(CurrentUserService.class), audit, mock(PasswordEncoder.class), Clock.systemUTC(), new ExternalIds());
        assertThatThrownBy(() -> service.deactivate(target)).isInstanceOfSatisfying(AppException.class,
                error -> assertThat(error.code()).isEqualTo(AuthErrorCode.LAST_OPERATOR));
        assertThatThrownBy(() -> service.replaceRoles(target, Set.of("EMPLOYEE")))
                .isInstanceOfSatisfying(AppException.class,
                        error -> assertThat(error.code()).isEqualTo(AuthErrorCode.LAST_OPERATOR));
        verifyNoInteractions(sessions, audit);
    }
}
