package com.nikkssy.library_management.services.businessLogic.payment.resolver;

import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.services.businessLogic.payment.strategy.PaymentStrategy;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class PaymentStrategyResolver {
    HashMap<PaymentGateways, PaymentStrategy> strategies;

    public PaymentStrategyResolver(
            List<PaymentStrategy> paymentStrategies
    ){
        this.strategies = (HashMap<PaymentGateways, PaymentStrategy>) paymentStrategies.stream()
                .collect(Collectors.toMap(
                        PaymentStrategy::getPaymentMethod,
                        Function.identity()
                ));

    }

    public PaymentStrategy resolve(PaymentGateways paymentMethod){
        PaymentStrategy strategy = strategies.get(paymentMethod);

        if (strategy == null) {
            throw new IllegalArgumentException(
                    "Unsupported payment method: " + paymentMethod
            );
        }

        return strategy;
    }


}
