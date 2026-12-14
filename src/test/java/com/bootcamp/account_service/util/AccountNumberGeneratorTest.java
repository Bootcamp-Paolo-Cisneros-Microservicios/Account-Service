package com.bootcamp.account_service.util;

import com.bootcamp.account_service.model.enums.AccountType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class AccountNumberGeneratorTest {

    private final AccountNumberGenerator generator = new AccountNumberGenerator();

    @Test
    void generate_whenChecking_returnsNumberWithSevenDigitBody() {
        assertThat(generator.generate(AccountType.CHECKING)).matches("\\d{3}-\\d{7}-0-\\d{2}");
    }

    @ParameterizedTest
    @EnumSource(value = AccountType.class, names = {"SAVINGS", "FIXED_TERM"})
    void generate_whenNotChecking_returnsNumberWithEightDigitBody(AccountType accountType) {
        assertThat(generator.generate(accountType)).matches("\\d{3}-\\d{8}-0-\\d{2}");
    }
}
