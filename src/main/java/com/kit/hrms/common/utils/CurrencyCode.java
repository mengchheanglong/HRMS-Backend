package com.kit.hrms.common.utils;

public enum CurrencyCode {
    USD(2),
    KHR(0);

    private final int minorUnits;

    CurrencyCode(int minorUnits) {
        this.minorUnits = minorUnits;
    }

    public int minorUnits() {
        return minorUnits;
    }
}
