package com.bootcamp.account_service.dto.request;

import com.bootcamp.account_service.model.AccountType;
import jakarta.validation.constraints.*;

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
