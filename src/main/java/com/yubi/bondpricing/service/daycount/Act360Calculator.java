package com.yubi.bondpricing.service.daycount;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public class Act360Calculator implements DayCountCalculator {

    private static final BigDecimal DAYS_IN_YEAR = BigDecimal.valueOf(360);

    @Override
    public BigDecimal yearFraction(LocalDate startDate, LocalDate endDate) {
        long actualDays = ChronoUnit.DAYS.between(startDate, endDate);
        return BigDecimal.valueOf(actualDays).divide(DAYS_IN_YEAR, PRECISION);
    }
}