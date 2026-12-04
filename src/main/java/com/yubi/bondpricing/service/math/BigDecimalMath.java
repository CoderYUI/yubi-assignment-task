package com.yubi.bondpricing.service.math;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Deterministic BigDecimal math helpers for fractional exponentiation.
 * Uses exact BigDecimal.pow(int) when the exponent is an integer,
 * and Taylor-series exp(exponent * ln(base)) for fractional exponents.
 */
public final class BigDecimalMath {

    public static final MathContext MC = new MathContext(20, RoundingMode.HALF_UP);
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private BigDecimalMath() {}

    public static BigDecimal pow(BigDecimal base, BigDecimal exponent) {
        if (exponent.compareTo(BigDecimal.ZERO) == 0) {
            return ONE;
        }
        // Fast, exact path when exponent is an integer (e.g., regular 30/360 periods)
        try {
            int intExp = exponent.intValueExact();
            if (intExp >= 0) {
                return base.pow(intExp, MC);
            }
            return ONE.divide(base.pow(-intExp, MC), MC);
        } catch (ArithmeticException ignored) {
            // Fractional exponent: base^exp = exp(exp * ln(base))
            if (base.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Base must be positive for fractional exponent: " + base);
            }
            return exp(exponent.multiply(ln(base), MC));
        }
    }

    private static BigDecimal ln(BigDecimal x) {
        // Reduce x into [0.5, 2.0] via x = m * 2^k, then use atanh series: ln(m) = 2 * sum((y^(2n+1))/(2n+1)), y=(m-1)/(m+1)
        int k = 0;
        BigDecimal m = x;
        BigDecimal half = new BigDecimal("0.5");
        while (m.compareTo(TWO) > 0) {
            m = m.divide(TWO, MC);
            k++;
        }
        while (m.compareTo(half) < 0) {
            m = m.multiply(TWO, MC);
            k--;
        }

        BigDecimal y = m.subtract(ONE, MC).divide(m.add(ONE, MC), MC);
        BigDecimal y2 = y.multiply(y, MC);
        BigDecimal term = y;
        BigDecimal sum = y;
        BigDecimal threshold = new BigDecimal("1e-22");

        for (int n = 1; n < 200; n++) {
            term = term.multiply(y2, MC);
            BigDecimal addend = term.divide(BigDecimal.valueOf(2L * n + 1), MC);
            sum = sum.add(addend, MC);
            if (addend.abs().compareTo(threshold) < 0) {
                break;
            }
        }
        BigDecimal lnM = sum.multiply(TWO, MC);
        if (k == 0) {
            return lnM;
        }
        BigDecimal ln2 = new BigDecimal("0.693147180559945309417232121458");
        return lnM.add(ln2.multiply(BigDecimal.valueOf(k), MC), MC);
    }

    private static BigDecimal exp(BigDecimal x) {
        BigDecimal sum = ONE;
        BigDecimal term = ONE;
        BigDecimal threshold = new BigDecimal("1e-22");
        for (int n = 1; n < 200; n++) {
            term = term.multiply(x, MC).divide(BigDecimal.valueOf(n), MC);
            sum = sum.add(term, MC);
            if (term.abs().compareTo(threshold) < 0) {
                break;
            }
        }
        return sum;
    }
}