package com.yubi.bondpricing.service.daycount;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;

public interface DayCountCalculator {
    MathContext PRECISION = new MathContext(16, RoundingMode.HALF_UP);

    /**
     * Computes the year fraction between startDate (inclusive) and endDate (exclusive).
     */
    BigDecimal yearFraction(LocalDate startDate, LocalDate endDate);
}