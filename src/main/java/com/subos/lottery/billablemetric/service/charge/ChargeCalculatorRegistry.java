package com.subos.lottery.billablemetric.service.charge;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.subos.lottery.billablemetric.enums.ChargeModel;

@Component
public class ChargeCalculatorRegistry {

    private final Map<ChargeModel, ChargeCalculator> calculators;

    public ChargeCalculatorRegistry(List<ChargeCalculator> chargeCalculators) {
        this.calculators = new EnumMap<>(ChargeModel.class);
        for (ChargeCalculator calculator : chargeCalculators) {
            this.calculators.put(calculator.model(), calculator);
        }
    }

    public ChargeCalculator require(ChargeModel chargeModel) {
        ChargeCalculator calculator = calculators.get(chargeModel);
        if (calculator == null) {
            throw new IllegalArgumentException("Unsupported charge model: " + chargeModel);
        }
        return calculator;
    }
}
