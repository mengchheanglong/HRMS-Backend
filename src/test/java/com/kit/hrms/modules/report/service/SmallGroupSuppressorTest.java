package com.kit.hrms.modules.report.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.kit.hrms.common.response.Ref;
import com.kit.hrms.modules.report.service.SmallGroupSuppressor.SuppressedHeadcount;
import com.kit.hrms.modules.report.service.SmallGroupSuppressor.UnitCount;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SmallGroupSuppressorTest {

    @Test
    @DisplayName("FR-HRMS-24-01 when all units are under 3 and combine into one row, leadership sees only the total")
    void allSmallUnitsCollapseToTotalOnly() {
        List<UnitCount> units = List.of(
                new UnitCount(new Ref(UUID.randomUUID(), "Unit A"), "Unit A", 2),
                new UnitCount(new Ref(UUID.randomUUID(), "Unit B"), "Unit B", 2),
                new UnitCount(new Ref(UUID.randomUUID(), "Unit C"), "Unit C", 1));

        SuppressedHeadcount result = SmallGroupSuppressor.suppressHeadcount(units, 5, 1, 1, 7, 3);

        assertThat(result.rows()).isEmpty();
        assertThat(result.totals().active()).isEqualTo(5L);
        assertThat(result.totals().activeLabel()).isEqualTo("5");
        assertThat(result.totals().suppressed()).isFalse();
    }

    @Test
    @DisplayName("FR-HRMS-24-01 when Other units is still under 3, the next smallest unit joins it")
    void nextSmallestUnitJoinsOtherUnits() {
        List<UnitCount> units = List.of(
                new UnitCount(new Ref(UUID.randomUUID(), "Big"), "Big", 5),
                new UnitCount(new Ref(UUID.randomUUID(), "Medium"), "Medium", 4),
                new UnitCount(new Ref(UUID.randomUUID(), "Tiny A"), "Tiny A", 1),
                new UnitCount(new Ref(UUID.randomUUID(), "Tiny B"), "Tiny B", 1));

        SuppressedHeadcount result = SmallGroupSuppressor.suppressHeadcount(units, 11, 0, 0, 11, 3);

        assertThat(result.rows()).hasSize(2);
        assertThat(result.rows().get(0).groupLabel()).isEqualTo("Big");
        assertThat(result.rows().get(0).active()).isEqualTo(5L);
        assertThat(result.rows().get(1).groupLabel()).isEqualTo(SmallGroupSuppressor.OTHER_UNITS_LABEL);
        assertThat(result.rows().get(1).active()).isEqualTo(6L);
        assertThat(result.rows().get(1).department()).isNull();
    }

    @Test
    @DisplayName("FR-HRMS-24-01 a total under 3 is suppressed as 'fewer than 3'")
    void totalUnderMinimumIsSuppressed() {
        List<UnitCount> units = List.of(
                new UnitCount(new Ref(UUID.randomUUID(), "Small"), "Small", 2));

        SuppressedHeadcount result = SmallGroupSuppressor.suppressHeadcount(units, 2, 0, 0, 2, 3);

        assertThat(result.rows()).isEmpty();
        assertThat(result.totals().suppressed()).isTrue();
        assertThat(result.totals().active()).isNull();
        assertThat(result.totals().activeLabel()).isEqualTo("fewer than 3");
    }

    @Test
    @DisplayName("FR-HRMS-24-01 units of 3 or more are shown individually without Other units")
    void largeUnitsShownDirectly() {
        List<UnitCount> units = List.of(
                new UnitCount(new Ref(UUID.randomUUID(), "Engineering"), "Engineering", 4),
                new UnitCount(new Ref(UUID.randomUUID(), "Design"), "Design", 3));

        SuppressedHeadcount result = SmallGroupSuppressor.suppressHeadcount(units, 7, 0, 0, 7, 3);

        assertThat(result.rows()).hasSize(2);
        assertThat(result.rows().get(0).groupLabel()).isEqualTo("Design");
        assertThat(result.rows().get(1).groupLabel()).isEqualTo("Engineering");
        assertThat(result.totals().active()).isEqualTo(7L);
    }
}
