package com.yubi.bondpricing.api.dto;

import com.yubi.bondpricing.domain.CouponFrequency;
import com.yubi.bondpricing.domain.DayCountConvention;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateBondRequest(
        @NotNull LocalDate issueDate,
        @NotNull LocalDate maturityDate,
        @NotNull @Positive BigDecimal faceValue,
        @NotNull @DecimalMin("0.0") BigDecimal couponRate,
        @NotNull CouponFrequency frequency,
        @NotNull DayCountConvention dayCount
) {}