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
public class DiscountingEngine {

    private final CashFlowScheduleGenerator scheduleGenerator;
    private final DayCountFactory dayCountFactory;

    public DiscountingEngine(CashFlowScheduleGenerator scheduleGenerator, DayCountFactory dayCountFactory) {
        this.scheduleGenerator = scheduleGenerator;
        this.dayCountFactory = dayCountFactory;
    }

    public record PricingResult(
            BigDecimal price,
            BigDecimal accruedInterest,
            BigDecimal cleanPrice,
            BigDecimal dirtyPrice
    ) {}

    public PricingResult price(Bond bond, BigDecimal annualYield, LocalDate settlementDate) {
        BigDecimal dirty = dirtyPrice(bond, annualYield, settlementDate);
        BigDecimal accrued = scheduleGenerator.accruedInterest(bond, settlementDate);
        BigDecimal clean = dirty.subtract(accrued).setScale(6, RoundingMode.HALF_UP);
        return new PricingResult(clean, accrued, clean, dirty);
    }

    public BigDecimal dirtyPrice(Bond bond, BigDecimal annualYield, LocalDate settlementDate) {
        List<CashFlow> cashFlows = scheduleGenerator.generate(bond);
        DayCountCalculator calc = dayCountFactory.getCalculator(bond.dayCount());
        BigDecimal freq = BigDecimal.valueOf(bond.frequency().getPeriodsPerYear());

        // Discount base = 1 + y / freq
        BigDecimal base = BigDecimal.ONE.add(annualYield.divide(freq, BigDecimalMath.MC), BigDecimalMath.MC);
        if (base.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Yield results in non-positive discount base: " + annualYield);
        }

        BigDecimal pvSum = BigDecimal.ZERO;
        for (CashFlow cf : cashFlows) {
            if (cf.date().isAfter(settlementDate)) {
                BigDecimal t = calc.yearFraction(settlementDate, cf.date());
                BigDecimal exponent = freq.multiply(t, BigDecimalMath.MC);
                BigDecimal discountFactor = BigDecimalMath.pow(base, exponent);
                BigDecimal pv = cf.amount().divide(discountFactor, BigDecimalMath.MC);
                pvSum = pvSum.add(pv, BigDecimalMath.MC);
            }
        }
        return pvSum.setScale(6, RoundingMode.HALF_UP);
    }
}