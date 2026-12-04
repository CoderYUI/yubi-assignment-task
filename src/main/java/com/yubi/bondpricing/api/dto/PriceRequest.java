package com.yubi.bondpricing.api.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PriceRequest(
        @NotNull BigDecimal yield,
        LocalDate settlementDate
) {}