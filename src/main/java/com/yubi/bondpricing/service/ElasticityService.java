package com.yubi.bondpricing.service;

import com.yubi.bondpricing.service.math.BigDecimalMath;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Models price sensitivity to order size relative to available market liquidity.
 * Scoping decision: linear market-impact model where excess demand shifts quoted price upward.
 */
@Service
public class ElasticityService {

    private static final BigDecimal DEFAULT_SENSITIVITY_FACTOR = new BigDecimal("0.02");

    public record ElasticityResult(
            BigDecimal basePrice,
            BigDecimal adjustedPrice,
            BigDecimal elasticityFactor
    ) {}

    public ElasticityResult adjustForDemand(
            BigDecimal basePrice,
            BigDecimal orderSize,
            BigDecimal availableLiquidity,
            BigDecimal customSensitivity
    ) {
        BigDecimal sensitivity = customSensitivity != null ? customSensitivity : DEFAULT_SENSITIVITY_FACTOR;
        BigDecimal demandRatio = orderSize.divide(availableLiquidity, BigDecimalMath.MC);
        BigDecimal impact = sensitivity.multiply(demandRatio, BigDecimalMath.MC);
        BigDecimal adjusted = basePrice.multiply(BigDecimal.ONE.add(impact, BigDecimalMath.MC), BigDecimalMath.MC)
                .setScale(6, RoundingMode.HALF_UP);

        return new ElasticityResult(
                basePrice.setScale(6, RoundingMode.HALF_UP),
                adjusted,
                impact.setScale(6, RoundingMode.HALF_UP)
        );
    }
}