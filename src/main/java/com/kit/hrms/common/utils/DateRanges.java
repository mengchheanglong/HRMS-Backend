package com.kit.hrms.common.utils;

import java.time.LocalDate;

/** Inclusive date ranges in which a null end means open. */
public final class DateRanges {

    private DateRanges() {
    }

    public static boolean contains(LocalDate from, LocalDate to, LocalDate date) {
        return !date.isBefore(from) && (to == null || !date.isAfter(to));
    }

    public static boolean overlap(LocalDate fromA, LocalDate toA, LocalDate fromB, LocalDate toB) {
        return (toB == null || !fromA.isAfter(toB)) && (toA == null || !fromB.isAfter(toA));
    }
}
