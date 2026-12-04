package com.yubi.bondpricing.service;

import com.yubi.bondpricing.domain.Bond;
import com.yubi.bondpricing.domain.CashFlow;
import com.yubi.bondpricing.domain.CashFlowType;
import com.yubi.bondpricing.service.daycount.DayCountCalculator;
import com.yubi.bondpricing.service.daycount.DayCountFactory;
import com.yubi.bondpricing.service.math.BigDecimalMath;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class CashFlowScheduleGenerator {

    private final DayCountFactory dayCountFactory;

    public CashFlowScheduleGenerator(DayCountFactory dayCountFactory) {
        this.dayCountFactory = dayCountFactory;
    }

    public List<CashFlow> generate(Bond bond) {
        int monthsPerPeriod = bond.frequency().getMonthsPerPeriod();
        BigDecimal periodsPerYear = BigDecimal.valueOf(bond.frequency().getPeriodsPerYear());
        BigDecimal couponAmount = bond.faceValue()
                .multiply(bond.couponRate(), BigDecimalMath.MC)
                .divide(periodsPerYear, 6, RoundingMode.HALF_UP);

        // Step backward from maturityDate to issueDate (industry standard for bond schedules)
        List<LocalDate> couponDates = new ArrayList<>();
        LocalDate cursor = bond.maturityDate();
        while (cursor.isAfter(bond.issueDate())) {
            couponDates.add(cursor);
            cursor = cursor.minusMonths(monthsPerPeriod);
        }
        Collections.reverse(couponDates);

        List<CashFlow> schedule = new ArrayList<>();
        for (LocalDate date : couponDates) {
            schedule.add(new CashFlow(date, couponAmount, CashFlowType.COUPON));
            if (date.equals(bond.maturityDate())) {
                schedule.add(new CashFlow(date, bond.faceValue().setScale(6, RoundingMode.HALF_UP), CashFlowType.PRINCIPAL));
            }
        }
        return schedule;
    }

    public BigDecimal accruedInterest(Bond bond, LocalDate settlementDate) {
        if (!settlementDate.isAfter(bond.issueDate()) || !settlementDate.isBefore(bond.maturityDate())) {
            return BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        }

        List<CashFlow> coupons = generate(bond).stream()
                .filter(cf -> cf.type() == CashFlowType.COUPON)
                .toList();

        LocalDate prevDate = bond.issueDate();
        LocalDate nextDate = bond.maturityDate();
        BigDecimal periodCoupon = BigDecimal.ZERO;

        for (CashFlow cf : coupons) {
            if (!cf.date().isAfter(settlementDate)) {
                prevDate = cf.date();
            } else {
                nextDate = cf.date();
                periodCoupon = cf.amount();
                break;
            }
        }

        if (settlementDate.equals(prevDate)) {
            return BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        }

        DayCountCalculator calc = dayCountFactory.getCalculator(bond.dayCount());
        BigDecimal accruedFraction = calc.yearFraction(prevDate, settlementDate);
        BigDecimal periodFraction = calc.yearFraction(prevDate, nextDate);

        if (periodFraction.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        }

        return periodCoupon
                .multiply(accruedFraction, BigDecimalMath.MC)
                .divide(periodFraction, 6, RoundingMode.HALF_UP);
    }
}