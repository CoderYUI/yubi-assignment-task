package com.yubi.bondpricing.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

public record Bond(
        String id,
        LocalDate issueDate,
        LocalDate maturityDate,
        BigDecimal faceValue,
        BigDecimal couponRate,
        CouponFrequency frequency,
        DayCountConvention dayCount
) {}