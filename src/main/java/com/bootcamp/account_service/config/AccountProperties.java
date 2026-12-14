package com.bootcamp.account_service.config;

import com.bootcamp.account_service.model.enums.AccountType;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.Map;

@ConfigurationProperties(prefix = "account")
public record AccountProperties(
        Integer savingsMonthlyMovementLimit,
        BigDecimal checkingMaintenanceFee,
        BigDecimal vipMinimumDailyAverage,
        Map<AccountType, BigDecimal> minimumOpeningAmount,
        Map<AccountType, Integer> freeTransactionLimit,
        Map<AccountType, BigDecimal> transactionFee
) {
}
