package com.yubi.bondpricing.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record ElasticityRequest(
        BigDecimal basePrice,
        @NotNull @Positive BigDecimal orderSize,
        @NotNull @Positive BigDecimal availableLiquidity,
        BigDecimal sensitivityFactor
) {}