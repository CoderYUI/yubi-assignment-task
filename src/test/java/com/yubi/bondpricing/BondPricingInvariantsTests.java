package com.yubi.bondpricing;

import com.yubi.bondpricing.domain.Bond;
import com.yubi.bondpricing.domain.CouponFrequency;
import com.yubi.bondpricing.domain.DayCountConvention;
import com.yubi.bondpricing.service.CashFlowScheduleGenerator;
import com.yubi.bondpricing.service.DiscountingEngine;
import com.yubi.bondpricing.service.DurationConvexityCalculator;
import com.yubi.bondpricing.service.YieldSolver;
import com.yubi.bondpricing.service.daycount.DayCountFactory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class BondPricingInvariantsTest {

    private final DayCountFactory dayCountFactory = new DayCountFactory();
    private final CashFlowScheduleGenerator scheduleGen = new CashFlowScheduleGenerator(dayCountFactory);
    private final DiscountingEngine discountingEngine = new DiscountingEngine(scheduleGen, dayCountFactory);
    private final YieldSolver yieldSolver = new YieldSolver(scheduleGen, discountingEngine, dayCountFactory);
    private final DurationConvexityCalculator riskCalc = new DurationConvexityCalculator(scheduleGen, dayCountFactory);

    private Bond sampleParBond() {
        return new Bond(
                "BOND-1",
                LocalDate.of(2025, 1, 15),
                LocalDate.of(2030, 1, 15),
                new BigDecimal("1000.00"),
                new BigDecimal("0.06"),
                CouponFrequency.SEMI_ANNUAL,
                DayCountConvention.THIRTY_360
        );
    }

    @Test
    void parBondIdentityHoldsWhenCouponEqualsYield() {
        Bond bond = sampleParBond();
        var result = discountingEngine.price(bond, new BigDecimal("0.06"), bond.issueDate());
        assertEquals(0, new BigDecimal("1000.000000").compareTo(result.cleanPrice()));
        assertEquals(0, BigDecimal.ZERO.compareTo(result.accruedInterest()));
    }

    @Test
    void priceIsStrictlyMonotonicallyDecreasingWithYield() {
        Bond bond = sampleParBond();
        BigDecimal[] yields = {
                new BigDecimal("0.01"),
                new BigDecimal("0.03"),
                new BigDecimal("0.06"),
                new BigDecimal("0.09"),
                new BigDecimal("0.15")
        };

        BigDecimal previousPrice = new BigDecimal("999999");
        for (BigDecimal y : yields) {
            BigDecimal price = discountingEngine.price(bond, y, bond.issueDate()).cleanPrice();
            assertTrue(price.compareTo(previousPrice) < 0,
                    "Expected price at yield " + y + " to be < previous price " + previousPrice);
            previousPrice = price;
        }
    }

    @Test
    void yieldSolverRoundTripMatchesOriginalYield() {
        Bond bond = sampleParBond();
        BigDecimal[] testYields = {
                new BigDecimal("0.025"),
                new BigDecimal("0.060"),
                new BigDecimal("0.115")
        };

        for (BigDecimal expectedYield : testYields) {
            BigDecimal price = discountingEngine.price(bond, expectedYield, bond.issueDate()).cleanPrice();
            YieldSolver.YieldResult solved = yieldSolver.solveYield(bond, price, bond.issueDate());
            assertTrue(solved.converged(), "Solver should converge for yield " + expectedYield);
            BigDecimal error = solved.yield().subtract(expectedYield).abs();
            assertTrue(error.compareTo(new BigDecimal("0.000001")) < 0,
                    "Round-trip yield error too large: " + error);
        }
    }

    @Test
    void durationBoundsHoldForCouponAndZeroCouponBonds() {
        Bond couponBond = sampleParBond();
        var metrics = riskCalc.calculate(couponBond, new BigDecimal("0.06"), couponBond.issueDate());
        assertTrue(metrics.macaulayDuration().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(metrics.macaulayDuration().compareTo(new BigDecimal("5.0")) < 0);
        assertTrue(metrics.modifiedDuration().compareTo(metrics.macaulayDuration()) < 0);
        assertTrue(metrics.convexity().compareTo(BigDecimal.ZERO) > 0);

        // Zero-coupon 5-year bond: Macaulay duration == 5.0 years
        Bond zeroCoupon = new Bond(
                "ZERO-1",
                LocalDate.of(2025, 1, 15),
                LocalDate.of(2030, 1, 15),
                new BigDecimal("1000.00"),
                BigDecimal.ZERO,
                CouponFrequency.ANNUAL,
                DayCountConvention.THIRTY_360
        );
        var zeroMetrics = riskCalc.calculate(zeroCoupon, new BigDecimal("0.05"), zeroCoupon.issueDate());
        assertEquals(0, new BigDecimal("5.000000").compareTo(zeroMetrics.macaulayDuration()));
    }

    @Test
    void concurrentPricingIsDeterministic() {
        Bond bond = sampleParBond();
        BigDecimal expected = discountingEngine.price(bond, new BigDecimal("0.055"), bond.issueDate()).cleanPrice();

        List<BigDecimal> parallelPrices = IntStream.range(0, 1000).parallel()
                .mapToObj(i -> discountingEngine.price(bond, new BigDecimal("0.055"), bond.issueDate()).cleanPrice())
                .toList();

        for (BigDecimal p : parallelPrices) {
            assertEquals(0, expected.compareTo(p));
        }
    }

    @Test
    void midPeriodAccruedInterestAndFractionalDiscountingWork() {
        Bond bond = sampleParBond();
        // Mid-coupon settlement date: 3 months after issueDate (half of a semi-annual period)
        LocalDate midPeriod = LocalDate.of(2025, 4, 15);
        var result = discountingEngine.price(bond, new BigDecimal("0.06"), midPeriod);

        // 30/360: 90 days / 180 days * $30 semi-annual coupon = $15.00 accrued interest
        assertEquals(0, new BigDecimal("15.000000").compareTo(result.accruedInterest()));
        assertEquals(0, result.dirtyPrice().subtract(result.accruedInterest()).compareTo(result.cleanPrice()));
        assertTrue(result.dirtyPrice().compareTo(result.cleanPrice()) > 0);
    }
}