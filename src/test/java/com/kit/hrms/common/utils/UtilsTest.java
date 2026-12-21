package com.kit.hrms.common.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kit.hrms.common.exception.AppException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

class UtilsTest {

    private static final LocalDate JAN_1 = LocalDate.of(2027, 1, 1);
    private static final LocalDate JAN_31 = LocalDate.of(2027, 1, 31);
    private static final LocalDate FEB_1 = LocalDate.of(2027, 2, 1);

    @Test
    @DisplayName("NFR-05 USD rounds to cents and KHR to whole riel, half up")
    void rounding() {
        assertThat(MoneyRounding.round(new BigDecimal("10.005"), CurrencyCode.USD)).isEqualTo("10.01");
        assertThat(MoneyRounding.round(new BigDecimal("4000.5"), CurrencyCode.KHR)).isEqualTo("4001");
    }

    @Test
    @DisplayName("PAY-05 base 660 over 22 days with 1.5 unpaid days deducts 45.00")
    void proration() {
        assertThat(MoneyRounding.prorate(new BigDecimal("660"), new BigDecimal("1.5"), new BigDecimal("22"),
                CurrencyCode.USD)).isEqualTo("45.00");
    }

    @Test
    @DisplayName("Date ranges include both ends, and no end means open")
    void ranges() {
        assertThat(DateRanges.overlap(JAN_1, JAN_31, FEB_1, null)).isFalse();
        assertThat(DateRanges.overlap(JAN_1, null, FEB_1, null)).isTrue();
        assertThat(DateRanges.overlap(JAN_1, JAN_31, JAN_31, JAN_31)).isTrue();
        assertThat(DateRanges.contains(JAN_1, JAN_31, JAN_31)).isTrue();
        assertThat(DateRanges.contains(JAN_1, JAN_31, FEB_1)).isFalse();
    }

    @Test
    @DisplayName("REP-04 exported text cannot become a formula, and negative numbers stay numbers")
    void csv() {
        String csv = new String(new CsvWriter().row("=1+1", "a,\"b\"", new BigDecimal("-5.10"), null, "សុខា")
                .toBytes(), StandardCharsets.UTF_8);
        assertThat(csv).isEqualTo("\uFEFF'=1+1,\"a,\"\"b\"\"\",-5.10,,សុខា\r\n");
    }

    @Test
    @DisplayName("Lists sort only by allowed fields and always end with the ID")
    void paging() {
        Map<String, String> allowed = Map.of("fullName", "fullName");
        assertThat(PageQuery.of(null, null, new String[] {"fullName,desc"}, allowed, Sort.unsorted()).getSort())
                .isEqualTo(Sort.by(Sort.Order.desc("fullName"), Sort.Order.asc("id")));
        assertThatThrownBy(() -> PageQuery.of(0, 101, null, allowed, Sort.unsorted())).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> PageQuery.of(0, 20, new String[] {"passwordHash"}, allowed, Sort.unsorted()))
                .isInstanceOf(AppException.class);
        assertThatThrownBy(() -> PageQuery.of(0, 20, new String[] {"fullName,up"}, allowed, Sort.unsorted()))
                .isInstanceOf(AppException.class);
    }
}
