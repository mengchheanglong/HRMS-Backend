package com.kit.hrms.modules.integration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.kit.hrms.modules.employee.api.EmployeeProjectionSource;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.PublishedEmployee;
import com.kit.hrms.modules.integration.dto.EmployeeStatusItem;
import com.kit.hrms.modules.integration.dto.ServicePageResponse;
import com.kit.hrms.modules.integration.entity.ServiceConsumer;
import com.kit.hrms.modules.integration.entity.ServiceOperation;
import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

class ServiceProjectionServiceTest {

    private static final ServicePrincipal CALLER = new ServicePrincipal(
            "svc-ams", ServiceConsumer.AMS, Set.of("hrms.employee_statuses.read"));
    private static final Instant UPDATED = Instant.parse("2026-12-01T01:00:00Z");

    private ObjectProvider<EmployeeProjectionSource> sourceProvider;
    private EmployeeProjectionSource source;
    private SnapshotStore snapshotStore;
    private ServiceProjectionService service;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        sourceProvider = mock(ObjectProvider.class);
        source = mock(EmployeeProjectionSource.class);
        snapshotStore = mock(SnapshotStore.class);
        when(sourceProvider.getIfAvailable()).thenReturn(source);
        service = new ServiceProjectionService(sourceProvider, snapshotStore);
    }

    @Test
    @DisplayName("IR-HRMS-06 maps status items and sorts in ascending ASCII order of employeeId")
    void mapsAndSortsAscendingAscii() {
        PublishedEmployee second = new PublishedEmployee("emp_b", "Name B", "b@test.example", "org_1",
                "Staff", EmployeeStatus.SEPARATED, LocalDate.of(2026, 12, 15), 2, UPDATED);
        PublishedEmployee first = new PublishedEmployee("emp_a", "Name A", null, "org_1",
                "Lecturer", EmployeeStatus.ACTIVE, LocalDate.of(2026, 12, 1), 1, UPDATED);
        when(source.capture()).thenReturn(List.of(second, first));
        ServicePageResponse<EmployeeStatusItem> expected = new ServicePageResponse<>("snap_1", UPDATED, List.of(), null);
        when(snapshotStore.<EmployeeStatusItem>createSnapshot(eq(CALLER), eq(ServiceOperation.LIST_EMPLOYEE_STATUSES),
                eq(50), any())).thenReturn(expected);

        service.listEmployeeStatuses(CALLER, null, null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EmployeeStatusItem>> captor = ArgumentCaptor.forClass(List.class);
        verify(snapshotStore).createSnapshot(eq(CALLER), eq(ServiceOperation.LIST_EMPLOYEE_STATUSES), eq(50),
                captor.capture());
        assertThat(captor.getValue()).containsExactly(
                new EmployeeStatusItem("emp_a", EmployeeStatus.ACTIVE, LocalDate.of(2026, 12, 1), 1, UPDATED),
                new EmployeeStatusItem("emp_b", EmployeeStatus.SEPARATED, LocalDate.of(2026, 12, 15), 2, UPDATED));
    }

    @Test
    @DisplayName("IR-HRMS-10 fails with 503 DEPENDENCY_UNAVAILABLE when a published employee record is inconsistent")
    void inconsistentRecordFailsWith503() {
        PublishedEmployee broken = new PublishedEmployee("emp_bad", "Broken", null, null,
                "Staff", null, LocalDate.of(2026, 12, 1), 1, UPDATED);
        when(source.capture()).thenReturn(List.of(broken));

        assertThatThrownBy(() -> service.listEmployeeStatuses(CALLER, 10, null))
                .isInstanceOf(ServiceApiException.class)
                .extracting(ex -> ((ServiceApiException) ex).code())
                .isEqualTo(ServiceProblemCode.DEPENDENCY_UNAVAILABLE);
        verifyNoInteractions(snapshotStore);
    }

    @Test
    @DisplayName("IR-HRMS-10 fails with 503 DEPENDENCY_UNAVAILABLE when EmployeeProjectionSource is missing")
    void missingSourceFailsWith503() {
        when(sourceProvider.getIfAvailable()).thenReturn(null);

        assertThatThrownBy(() -> service.listEmployeeStatuses(CALLER, 10, null))
                .isInstanceOf(ServiceApiException.class)
                .extracting(ex -> ((ServiceApiException) ex).code())
                .isEqualTo(ServiceProblemCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    @DisplayName("IR-HRMS-03 cursor read uses SnapshotStore without re-capturing live data")
    void cursorDelegatesToSnapshotStore() {
        ServicePageResponse<EmployeeStatusItem> page = new ServicePageResponse<>("snap_1", UPDATED, List.of(), null);
        when(snapshotStore.readPage(CALLER, ServiceOperation.LIST_EMPLOYEE_STATUSES, "cur_1", 10,
                EmployeeStatusItem.class)).thenReturn(page);

        ServicePageResponse<EmployeeStatusItem> result = service.listEmployeeStatuses(CALLER, 10, "cur_1");

        assertThat(result).isSameAs(page);
        verifyNoInteractions(source);
    }
}
