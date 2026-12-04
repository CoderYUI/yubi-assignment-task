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
public class YieldSolver {

    private static final BigDecimal TOLERANCE = new BigDecimal("1e-8");
    private static final int MAX_ITERATIONS = 100;

    private final CashFlowScheduleGenerator scheduleGenerator;
    private final DiscountingEngine discountingEngine;
    private final DayCountFactory dayCountFactory;

    public YieldSolver(
            CashFlowScheduleGenerator scheduleGenerator,
            DiscountingEngine discountingEngine,
            DayCountFactory dayCountFactory
    ) {
        this.scheduleGenerator = scheduleGenerator;
        this.discountingEngine = discountingEngine;
        this.dayCountFactory = dayCountFactory;
    }

    public record YieldResult(
            BigDecimal yield,
            int iterations,
            boolean converged
    ) {}

    public YieldResult solveYield(Bond bond, BigDecimal targetCleanPrice, LocalDate settlementDate) {
        BigDecimal accrued = scheduleGenerator.accruedInterest(bond, settlementDate);
        BigDecimal targetDirtyPrice = targetCleanPrice.add(accrued, BigDecimalMath.MC);

        List<CashFlow> cashFlows = scheduleGenerator.generate(bond);
        DayCountCalculator calc = dayCountFactory.getCalculator(bond.dayCount());
        BigDecimal freq = BigDecimal.valueOf(bond.frequency().getPeriodsPerYear());

        // Initial guess: coupon rate (or 5% if zero-coupon)
        BigDecimal y = bond.couponRate().compareTo(BigDecimal.ZERO) > 0
                ? bond.couponRate()
                : new BigDecimal("0.05");

        for (int i = 1; i <= MAX_ITERATIONS; i++) {
            BigDecimal pv = discountingEngine.dirtyPrice(bond, y, settlementDate);
            BigDecimal diff = pv.subtract(targetDirtyPrice, BigDecimalMath.MC);

            if (diff.abs().compareTo(TOLERANCE) <= 0) {
                return new YieldResult(y.setScale(8, RoundingMode.HALF_UP), i, true);
            }

            BigDecimal derivative = priceDerivative(cashFlows, calc, freq, y, settlementDate);
            if (derivative.abs().compareTo(new BigDecimal("1e-14")) < 0) {
                break; // Flat derivative -> fall back to bisection
            }

            BigDecimal nextY = y.subtract(diff.divide(derivative, BigDecimalMath.MC), BigDecimalMath.MC);
            if (nextY.compareTo(freq.negate()) <= 0 || nextY.compareTo(new BigDecimal("5.0")) > 0) {
                break; // Diverged out of sane bounds -> fall back to bisection
            }
            y = nextY;
        }

        return bisectionFallback(bond, targetDirtyPrice, settlementDate, freq);
    }

    private BigDecimal priceDerivative(
            List<CashFlow> cashFlows,
            DayCountCalculator calc,
            BigDecimal freq,
            BigDecimal y,
            LocalDate settlementDate
    ) {
        BigDecimal base = BigDecimal.ONE.add(y.divide(freq, BigDecimalMath.MC), BigDecimalMath.MC);
        BigDecimal dPdy = BigDecimal.ZERO;

        for (CashFlow cf : cashFlows) {
            if (cf.date().isAfter(settlementDate)) {
                BigDecimal t = calc.yearFraction(settlementDate, cf.date());
                BigDecimal exponent = freq.multiply(t, BigDecimalMath.MC).add(BigDecimal.ONE, BigDecimalMath.MC);
                BigDecimal denom = BigDecimalMath.pow(base, exponent);
                BigDecimal term = t.multiply(cf.amount(), BigDecimalMath.MC).divide(denom, BigDecimalMath.MC);
                dPdy = dPdy.subtract(term, BigDecimalMath.MC);
            }
        }
        return dPdy;
    }

    private YieldResult bisectionFallback(
            Bond bond,
            BigDecimal targetDirtyPrice,
            LocalDate settlementDate,
            BigDecimal freq
    ) {
        BigDecimal low = freq.negate().add(new BigDecimal("0.01"));
        BigDecimal high = new BigDecimal("2.0");

        BigDecimal fLow = discountingEngine.dirtyPrice(bond, low, settlementDate).subtract(targetDirtyPrice);
        BigDecimal fHigh = discountingEngine.dirtyPrice(bond, high, settlementDate).subtract(targetDirtyPrice);

        if (fLow.signum() * fHigh.signum() > 0) {
            return new YieldResult(BigDecimal.ZERO, MAX_ITERATIONS, false);
        }

        BigDecimal two = BigDecimal.valueOf(2);
        for (int i = 1; i <= MAX_ITERATIONS; i++) {
            BigDecimal mid = low.add(high, BigDecimalMath.MC).divide(two, BigDecimalMath.MC);
            BigDecimal fMid = discountingEngine.dirtyPrice(bond, mid, settlementDate).subtract(targetDirtyPrice);

            if (fMid.abs().compareTo(TOLERANCE) <= 0 || high.subtract(low).abs().compareTo(TOLERANCE) <= 0) {
                return new YieldResult(mid.setScale(8, RoundingMode.HALF_UP), i, true);
            }

            if (fLow.signum() * fMid.signum() <= 0) {
                high = mid;
            } else {
                low = mid;
                fLow = fMid;
            }
        }
        return new YieldResult(low.add(high).divide(two, 8, RoundingMode.HALF_UP), MAX_ITERATIONS, false);
    }
}