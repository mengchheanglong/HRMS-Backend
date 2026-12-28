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
import com.kit.hrms.modules.integration.dto.AvailabilityItem;
import com.kit.hrms.modules.integration.dto.EmployeeDirectoryItem;
import com.kit.hrms.modules.integration.dto.EmployeeStatusItem;
import com.kit.hrms.modules.integration.dto.OrgUnitItem;
import com.kit.hrms.modules.integration.dto.ServicePageResponse;
import com.kit.hrms.modules.integration.entity.ServiceConsumer;
import com.kit.hrms.modules.integration.entity.ServiceOperation;
import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import com.kit.hrms.modules.leave.api.AvailabilityProjectionSource;
import com.kit.hrms.modules.leave.api.PublishedAvailability;
import com.kit.hrms.modules.organization.api.PublishedUnit;
import com.kit.hrms.modules.organization.api.UnitProjectionSource;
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
            "svc-ams", ServiceConsumer.AMS, Set.of(
                    "hrms.units.read", "hrms.employees.read", "hrms.employee_statuses.read", "hrms.availability.read"));
    private static final Instant UPDATED = Instant.parse("2026-12-01T01:00:00Z");

    private ObjectProvider<UnitProjectionSource> unitSourceProvider;
    private UnitProjectionSource unitSource;
    private ObjectProvider<EmployeeProjectionSource> employeeSourceProvider;
    private EmployeeProjectionSource employeeSource;
    private ObjectProvider<AvailabilityProjectionSource> availabilitySourceProvider;
    private AvailabilityProjectionSource availabilitySource;
    private SnapshotStore snapshotStore;
    private ServiceProjectionService service;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        unitSourceProvider = mock(ObjectProvider.class);
        unitSource = mock(UnitProjectionSource.class);
        when(unitSourceProvider.getIfAvailable()).thenReturn(unitSource);

        employeeSourceProvider = mock(ObjectProvider.class);
        employeeSource = mock(EmployeeProjectionSource.class);
        when(employeeSourceProvider.getIfAvailable()).thenReturn(employeeSource);

        availabilitySourceProvider = mock(ObjectProvider.class);
        availabilitySource = mock(AvailabilityProjectionSource.class);
        when(availabilitySourceProvider.getIfAvailable()).thenReturn(availabilitySource);

        snapshotStore = mock(SnapshotStore.class);
        service = new ServiceProjectionService(unitSourceProvider, employeeSourceProvider,
                availabilitySourceProvider, snapshotStore);
    }

    @Test
    @DisplayName("IR-HRMS-04 maps org units in ascending ASCII order and rejects cycles or missing parents with 503")
    void orgUnitsSortAndHierarchyValidation() {
        PublishedUnit child = new PublishedUnit("org_b", "org_a", "SUP", "Support", "INACTIVE", 2, UPDATED);
        PublishedUnit parent = new PublishedUnit("org_a", null, "ICT", "Tech", "ACTIVE", 1, UPDATED);
        when(unitSource.capture()).thenReturn(List.of(child, parent));
        ServicePageResponse<OrgUnitItem> expected = new ServicePageResponse<>("snap_u", UPDATED, List.of(), null);
        when(snapshotStore.<OrgUnitItem>createSnapshot(eq(CALLER), eq(ServiceOperation.LIST_ORG_UNITS), eq(50), any()))
                .thenReturn(expected);

        service.listOrgUnits(CALLER, null, null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<OrgUnitItem>> captor = ArgumentCaptor.forClass(List.class);
        verify(snapshotStore).createSnapshot(eq(CALLER), eq(ServiceOperation.LIST_ORG_UNITS), eq(50), captor.capture());
        assertThat(captor.getValue()).extracting(OrgUnitItem::unitId).containsExactly("org_a", "org_b");

        // Missing parent -> 503 DEPENDENCY_UNAVAILABLE
        when(unitSource.capture()).thenReturn(List.of(
                new PublishedUnit("org_orphan", "org_missing", "ORP", "Orphan", "ACTIVE", 1, UPDATED)));
        assertThatThrownBy(() -> service.listOrgUnits(CALLER, 10, null))
                .isInstanceOf(ServiceApiException.class)
                .extracting(ex -> ((ServiceApiException) ex).code())
                .isEqualTo(ServiceProblemCode.DEPENDENCY_UNAVAILABLE);

        // Cycle -> 503 DEPENDENCY_UNAVAILABLE
        when(unitSource.capture()).thenReturn(List.of(
                new PublishedUnit("org_1", "org_2", "U1", "Unit 1", "ACTIVE", 1, UPDATED),
                new PublishedUnit("org_2", "org_1", "U2", "Unit 2", "ACTIVE", 1, UPDATED)));
        assertThatThrownBy(() -> service.listOrgUnits(CALLER, 10, null))
                .isInstanceOf(ServiceApiException.class)
                .extracting(ex -> ((ServiceApiException) ex).code())
                .isEqualTo(ServiceProblemCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    @DisplayName("IR-HRMS-05 maps employee directory items in ascending ASCII order and rejects missing positionTitle")
    void employeeDirectorySortAndValidation() {
        PublishedEmployee second = new PublishedEmployee("emp_b", "Name B", "b@test.example", "org_1",
                "Staff", EmployeeStatus.SEPARATED, LocalDate.of(2026, 12, 15), 2, UPDATED);
        PublishedEmployee first = new PublishedEmployee("emp_a", "Name A", null, null,
                "Lecturer", EmployeeStatus.ACTIVE, LocalDate.of(2026, 12, 1), 1, UPDATED);
        when(employeeSource.capture()).thenReturn(List.of(second, first));
        ServicePageResponse<EmployeeDirectoryItem> expected = new ServicePageResponse<>("snap_e", UPDATED, List.of(), null);
        when(snapshotStore.<EmployeeDirectoryItem>createSnapshot(eq(CALLER), eq(ServiceOperation.LIST_EMPLOYEE_DIRECTORY),
                eq(50), any())).thenReturn(expected);

        service.listEmployeeDirectory(CALLER, null, null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EmployeeDirectoryItem>> captor = ArgumentCaptor.forClass(List.class);
        verify(snapshotStore).createSnapshot(eq(CALLER), eq(ServiceOperation.LIST_EMPLOYEE_DIRECTORY), eq(50),
                captor.capture());
        assertThat(captor.getValue()).extracting(EmployeeDirectoryItem::employeeId).containsExactly("emp_a", "emp_b");

        // Missing positionTitle -> 503 DEPENDENCY_UNAVAILABLE
        when(employeeSource.capture()).thenReturn(List.of(
                new PublishedEmployee("emp_bad", "Name", null, null, "", EmployeeStatus.ACTIVE,
                        LocalDate.of(2026, 12, 1), 1, UPDATED)));
        assertThatThrownBy(() -> service.listEmployeeDirectory(CALLER, 10, null))
                .isInstanceOf(ServiceApiException.class)
                .extracting(ex -> ((ServiceApiException) ex).code())
                .isEqualTo(ServiceProblemCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    @DisplayName("IR-HRMS-06 maps status items and sorts in ascending ASCII order of employeeId")
    void mapsAndSortsAscendingAscii() {
        PublishedEmployee second = new PublishedEmployee("emp_b", "Name B", "b@test.example", "org_1",
                "Staff", EmployeeStatus.SEPARATED, LocalDate.of(2026, 12, 15), 2, UPDATED);
        PublishedEmployee first = new PublishedEmployee("emp_a", "Name A", null, "org_1",
                "Lecturer", EmployeeStatus.ACTIVE, LocalDate.of(2026, 12, 1), 1, UPDATED);
        when(employeeSource.capture()).thenReturn(List.of(second, first));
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
    @DisplayName("IR-HRMS-08 maps availability windows in ascending ASCII order and rejects endAt <= startAt")
    void availabilitySortAndValidation() {
        Instant start = Instant.parse("2026-12-24T01:00:00Z");
        Instant end = Instant.parse("2026-12-24T10:00:00Z");
        PublishedAvailability second = new PublishedAvailability("avl_2", "emp_1", start, end, "CANCELLED", 2, UPDATED);
        PublishedAvailability first = new PublishedAvailability("avl_1", "emp_1", start, end, "APPROVED", 1, UPDATED);
        when(availabilitySource.capture()).thenReturn(List.of(second, first));
        ServicePageResponse<AvailabilityItem> expected = new ServicePageResponse<>("snap_a", UPDATED, List.of(), null);
        when(snapshotStore.<AvailabilityItem>createSnapshot(eq(CALLER), eq(ServiceOperation.LIST_AVAILABILITY),
                eq(50), any())).thenReturn(expected);

        service.listAvailability(CALLER, null, null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<AvailabilityItem>> captor = ArgumentCaptor.forClass(List.class);
        verify(snapshotStore).createSnapshot(eq(CALLER), eq(ServiceOperation.LIST_AVAILABILITY), eq(50),
                captor.capture());
        assertThat(captor.getValue()).extracting(AvailabilityItem::availabilityId).containsExactly("avl_1", "avl_2");

        // Invalid range endAt <= startAt -> 503 DEPENDENCY_UNAVAILABLE
        when(availabilitySource.capture()).thenReturn(List.of(
                new PublishedAvailability("avl_bad", "emp_1", end, start, "APPROVED", 1, UPDATED)));
        assertThatThrownBy(() -> service.listAvailability(CALLER, 10, null))
                .isInstanceOf(ServiceApiException.class)
                .extracting(ex -> ((ServiceApiException) ex).code())
                .isEqualTo(ServiceProblemCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    @DisplayName("IR-HRMS-10 fails with 503 DEPENDENCY_UNAVAILABLE when a published employee record is inconsistent")
    void inconsistentRecordFailsWith503() {
        PublishedEmployee broken = new PublishedEmployee("emp_bad", "Broken", null, null,
                "Staff", null, LocalDate.of(2026, 12, 1), 1, UPDATED);
        when(employeeSource.capture()).thenReturn(List.of(broken));

        assertThatThrownBy(() -> service.listEmployeeStatuses(CALLER, 10, null))
                .isInstanceOf(ServiceApiException.class)
                .extracting(ex -> ((ServiceApiException) ex).code())
                .isEqualTo(ServiceProblemCode.DEPENDENCY_UNAVAILABLE);
        verifyNoInteractions(snapshotStore);
    }

    @Test
    @DisplayName("IR-HRMS-10 fails with 503 DEPENDENCY_UNAVAILABLE when EmployeeProjectionSource is missing")
    void missingSourceFailsWith503() {
        when(employeeSourceProvider.getIfAvailable()).thenReturn(null);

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
        verifyNoInteractions(employeeSource);
    }
}
