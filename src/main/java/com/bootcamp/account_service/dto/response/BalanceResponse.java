package com.bootcamp.account_service.dto.response;

import com.bootcamp.account_service.model.enums.AccountType;

import java.math.BigDecimal;

public record BalanceResponse(
        String accountId,
        AccountType accountType,
        BigDecimal balance
) {
}
