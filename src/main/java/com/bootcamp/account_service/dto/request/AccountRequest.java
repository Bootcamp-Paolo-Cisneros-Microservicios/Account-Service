package com.bootcamp.account_service.dto.request;

import com.bootcamp.account_service.model.enums.AccountType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.List;


public record AccountRequest(
        @NotBlank String customerId,
        @NotNull AccountType accountType,
        List<String> holders,
        List<String> authorizedSigners,
        @Min(1) @Max(28) Integer movementDay,
        @PositiveOrZero BigDecimal openingAmount
        ) {
}
