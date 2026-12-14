package com.bootcamp.account_service.event.dto;

import java.math.BigDecimal;

public record AccountBalanceUpdatedEvent(
        String accountId,
        BigDecimal balance
) {
}
