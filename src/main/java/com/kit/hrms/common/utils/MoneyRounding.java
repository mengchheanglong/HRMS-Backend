package com.kit.hrms.common.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** The only place that rounds money. */
public final class MoneyRounding {

    private MoneyRounding() {
    }

    public static BigDecimal round(BigDecimal amount, CurrencyCode currency) {
        return amount.setScale(currency.minorUnits(), RoundingMode.HALF_UP);
    }

    /** Computes {@code amount * numerator / denominator} and rounds once, at the end. */
    public static BigDecimal prorate(BigDecimal amount, BigDecimal numerator, BigDecimal denominator,
            CurrencyCode currency) {
        return amount.multiply(numerator).divide(denominator, currency.minorUnits(), RoundingMode.HALF_UP);
    }
}
