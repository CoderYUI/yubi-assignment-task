package com.yubi.bondpricing.service.daycount;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Implements standard 30/360 (Bond Basis / ISDA) day-count convention.
 */
public class Thirty360Calculator implements DayCountCalculator {

    private static final BigDecimal DAYS_IN_YEAR = BigDecimal.valueOf(360);

    @Override
    public BigDecimal yearFraction(LocalDate startDate, LocalDate endDate) {
        int d1 = startDate.getDayOfMonth();
        int m1 = startDate.getMonthValue();
        int y1 = startDate.getYear();

        int d2 = endDate.getDayOfMonth();
        int m2 = endDate.getMonthValue();
        int y2 = endDate.getYear();

        // Standard 30/360 month-end adjustment rules
        if (d1 == 31) {
            d1 = 30;
        }
        if (d2 == 31 && d1 == 30) {
            d2 = 30;
        }

        long days = 360L * (y2 - y1) + 30L * (m2 - m1) + (d2 - d1);
        return BigDecimal.valueOf(days).divide(DAYS_IN_YEAR, PRECISION);
    }
}