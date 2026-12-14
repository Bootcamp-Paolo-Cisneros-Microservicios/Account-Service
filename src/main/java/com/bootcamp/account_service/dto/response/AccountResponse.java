package com.bootcamp.account_service.dto.response;

import com.bootcamp.account_service.model.enums.AccountType;

import java.math.BigDecimal;
import java.util.List;

public record AccountResponse(
        String id,
        String customerId,
        String accountNumber,
        AccountType accountType,
        BigDecimal balance,
        BigDecimal maintenanceFee,
        Integer monthlyMovementLimit,
        Integer movementDay,
        List<String> holders,
        List<String> authorizedSigners,
        Integer freeTransactionLimit,
        BigDecimal transactionFee
) {
}
