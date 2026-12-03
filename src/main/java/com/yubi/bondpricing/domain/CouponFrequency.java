package com.yubi.bondpricing.domain;

public enum CouponFrequency {
    ANNUAL(1),
    SEMI_ANNUAL(2),
    QUARTERLY(4);

    private final int periodsPerYear;

    CouponFrequency(int periodsPerYear) {
        this.periodsPerYear = periodsPerYear;
    }

    public int getPeriodsPerYear() {
        return periodsPerYear;
    }

    public int getMonthsPerPeriod() {
        return 12 / periodsPerYear;
    }
}