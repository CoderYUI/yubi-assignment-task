package com.yubi.bondpricing;

import com.yubi.bondpricing.domain.DayCountConvention;
import com.yubi.bondpricing.service.daycount.DayCountFactory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DayCountCalculatorTest {

    private final DayCountFactory factory = new DayCountFactory();

    @Test
    void act360ComputesExactFraction() {
        var calc = factory.getCalculator(DayCountConvention.ACT_360);
        BigDecimal fraction = calc.yearFraction(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 7, 1));
        // 181 actual days / 360
        assertEquals(0, new BigDecimal("0.5027777777777778").compareTo(fraction));
    }

    @Test
    void act365FixedIgnoresLeapYearDenominator() {
        var calc = factory.getCalculator(DayCountConvention.ACT_365_FIXED);
        BigDecimal fraction = calc.yearFraction(LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 1));
        // 2024 is a leap year (366 days), denominator stays 365
        assertEquals(0, new BigDecimal("1.002739726027397").compareTo(fraction));
    }

    @Test
    void thirty360HandlesMonthEnd31stAdjustments() {
        var calc = factory.getCalculator(DayCountConvention.THIRTY_360);
        // Jan 31 -> Mar 31: d1 becomes 30, d2 becomes 30 => 60/360 = 1/6
        BigDecimal fraction = calc.yearFraction(LocalDate.of(2025, 1, 31), LocalDate.of(2025, 3, 31));
        assertEquals(0, new BigDecimal("0.1666666666666667").compareTo(fraction));
    }

    @Test
    void thirty360ExactHalfYearIsPointFive() {
        var calc = factory.getCalculator(DayCountConvention.THIRTY_360);
        BigDecimal fraction = calc.yearFraction(LocalDate.of(2025, 1, 15), LocalDate.of(2025, 7, 15));
        assertEquals(0, new BigDecimal("0.5").compareTo(fraction));
    }
}