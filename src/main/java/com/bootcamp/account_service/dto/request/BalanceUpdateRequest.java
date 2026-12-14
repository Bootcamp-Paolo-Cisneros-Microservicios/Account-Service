package com.bootcamp.account_service.dto.request;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record BalanceUpdateRequest(
        @NotNull BigDecimal amount
) {
}
