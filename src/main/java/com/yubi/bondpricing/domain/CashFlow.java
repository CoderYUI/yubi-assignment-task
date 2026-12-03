package com.yubi.bondpricing.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CashFlow(
        LocalDate date,
        BigDecimal amount,
        CashFlowType type
) {}