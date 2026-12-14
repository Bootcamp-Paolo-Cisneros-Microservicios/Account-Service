package com.bootcamp.account_service.event;

import com.bootcamp.account_service.model.AccountType;

public record AccountCreatedEvent (
        String accountId,
        String accountNumber,
        String customerId,
        AccountType accountType
) {
}
