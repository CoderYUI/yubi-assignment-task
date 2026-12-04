package com.yubi.bondpricing.service;

import com.yubi.bondpricing.domain.Bond;
import com.yubi.bondpricing.domain.CashFlow;
import com.yubi.bondpricing.service.daycount.DayCountCalculator;
import com.yubi.bondpricing.service.daycount.DayCountFactory;
import com.yubi.bondpricing.service.math.BigDecimalMath;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Service
public class DurationConvexityCalculator {

    private final CashFlowScheduleGenerator scheduleGenerator;
    private final DayCountFactory dayCountFactory;

    public DurationConvexityCalculator(CashFlowScheduleGenerator scheduleGenerator, DayCountFactory dayCountFactory) {
        this.scheduleGenerator = scheduleGenerator;
        this.dayCountFactory = dayCountFactory;
    }

    public record RiskMetrics(
            BigDecimal macaulayDuration,
            BigDecimal modifiedDuration,
            BigDecimal convexity
    ) {}

    public RiskMetrics calculate(Bond bond, BigDecimal annualYield, LocalDate settlementDate) {
        List<CashFlow> cashFlows = scheduleGenerator.generate(bond);
        DayCountCalculator calc = dayCountFactory.getCalculator(bond.dayCount());
        BigDecimal freq = BigDecimal.valueOf(bond.frequency().getPeriodsPerYear());
        BigDecimal base = BigDecimal.ONE.add(annualYield.divide(freq, BigDecimalMath.MC), BigDecimalMath.MC);
        BigDecimal oneOverFreq = BigDecimal.ONE.divide(freq, BigDecimalMath.MC);

        BigDecimal pvTotal = BigDecimal.ZERO;
        BigDecimal weightedTimeSum = BigDecimal.ZERO;
        BigDecimal convexityNumerator = BigDecimal.ZERO;

        for (CashFlow cf : cashFlows) {
            if (cf.date().isAfter(settlementDate)) {
                BigDecimal t = calc.yearFraction(settlementDate, cf.date());
                BigDecimal exponent = freq.multiply(t, BigDecimalMath.MC);
                BigDecimal pv = cf.amount().divide(BigDecimalMath.pow(base, exponent), BigDecimalMath.MC);

                pvTotal = pvTotal.add(pv, BigDecimalMath.MC);
                weightedTimeSum = weightedTimeSum.add(t.multiply(pv, BigDecimalMath.MC), BigDecimalMath.MC);

                BigDecimal tFactor = t.multiply(t.add(oneOverFreq, BigDecimalMath.MC), BigDecimalMath.MC);
                convexityNumerator = convexityNumerator.add(tFactor.multiply(pv, BigDecimalMath.MC), BigDecimalMath.MC);
            }
        }

        if (pvTotal.compareTo(BigDecimal.ZERO) == 0) {
            return new RiskMetrics(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        BigDecimal macaulay = weightedTimeSum.divide(pvTotal, 6, RoundingMode.HALF_UP);
        BigDecimal modified = macaulay.divide(base, 6, RoundingMode.HALF_UP);
        BigDecimal baseSquared = base.multiply(base, BigDecimalMath.MC);
        BigDecimal convexity = convexityNumerator.divide(pvTotal.multiply(baseSquared, BigDecimalMath.MC), 6, RoundingMode.HALF_UP);

        return new RiskMetrics(macaulay, modified, convexity);
    }
}