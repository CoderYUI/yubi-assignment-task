package com.yubi.bondpricing.service.daycount;

import com.yubi.bondpricing.domain.DayCountConvention;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

@Component
public class DayCountFactory {

    private final Map<DayCountConvention, DayCountCalculator> calculators;

    public DayCountFactory() {
        this.calculators = new EnumMap<>(DayCountConvention.class);
        this.calculators.put(DayCountConvention.ACT_360, new Act360Calculator());
        this.calculators.put(DayCountConvention.ACT_365_FIXED, new Act365FixedCalculator());
        this.calculators.put(DayCountConvention.THIRTY_360, new Thirty360Calculator());
    }

    public DayCountCalculator getCalculator(DayCountConvention convention) {
        DayCountCalculator calculator = calculators.get(convention);
        if (calculator == null) {
            throw new IllegalArgumentException("Unsupported day count convention: " + convention);
        }
        return calculator;
    }
}