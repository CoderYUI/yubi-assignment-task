package com.yubi.bondpricing.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

public record YieldRequest(
        @NotNull @Positive BigDecimal marketPrice,
        LocalDate settlementDate
) {}