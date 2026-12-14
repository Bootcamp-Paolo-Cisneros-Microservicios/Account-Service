package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.exception.BusinessLogicException;
import com.bootcamp.account_service.model.CustomerType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class AccountRuleStrategyFactory {

    private final List<AccountRuleStrategy> strategies;

    public AccountRuleStrategy getStrategy(CustomerType customerType) {
        return strategies.stream()
                .filter(strategy -> strategy.customerType() == customerType)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException("No account rules defined for" + customerType));
    }
}
