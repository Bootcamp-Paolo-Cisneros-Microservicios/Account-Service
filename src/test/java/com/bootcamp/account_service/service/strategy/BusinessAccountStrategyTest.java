package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.AccountType;
import com.bootcamp.account_service.model.enums.CustomerType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessAccountStrategyTest {

    private static final String CUSTOMER_ID = "customer-1";
    private static final CustomerResponse CUSTOMER = new CustomerResponse(CUSTOMER_ID, CustomerType.BUSINESS);
    private static final BigDecimal CHECKING_FEE = new BigDecimal("10");

    private final BusinessAccountStrategy strategy = new BusinessAccountStrategy(new AccountProperties(
            20, CHECKING_FEE, new BigDecimal("500"), Map.of(), Map.of(), Map.of()));

    @Test
    void customerType_returnsBusiness() {
        assertThat(strategy.customerType()).isEqualTo(CustomerType.BUSINESS);
    }

    @Test
    void validateUpdate_whenHoldersRemain_completes() {
        Account account = Account.builder().accountType(AccountType.CHECKING).holders(List.of("holder-1")).build();

        strategy.validateUpdate(account, request(AccountType.CHECKING, List.of("holder-2"))).test()
                .assertComplete()
                .assertNoErrors();
    }

    @ParameterizedTest
    @NullAndEmptySource
    void validateUpdate_whenHoldersAreRemoved_returnsBusinessError(List<String> holders) {
        Account account = Account.builder().accountType(AccountType.CHECKING).holders(List.of("holder-1")).build();

        strategy.validateUpdate(account, request(AccountType.CHECKING, holders)).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> "Business accounts require at least one holder".equals(error.getMessage()));
    }

    @Test
    void validate_whenCheckingWithHolders_completes() {
        strategy.validate(CUSTOMER, request(AccountType.CHECKING, List.of("holder-1"))).test()
                .assertComplete()
                .assertNoErrors();
    }

    @ParameterizedTest
    @EnumSource(value = AccountType.class, names = {"SAVINGS", "FIXED_TERM"})
    void validate_whenNotChecking_returnsBusinessError(AccountType accountType) {
        strategy.validate(CUSTOMER, request(accountType, List.of("holder-1"))).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> "Business customers can only have checking accounts".equals(error.getMessage()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void validate_whenCheckingWithoutHolders_returnsBusinessError(List<String> holders) {
        strategy.validate(CUSTOMER, request(AccountType.CHECKING, holders)).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> "Business accounts require at least one holder".equals(error.getMessage()));
    }

    @Test
    void applyConditions_setsCheckingMaintenanceFee() {
        Account account = Account.builder().accountType(AccountType.CHECKING).build();

        strategy.applyConditions(account);

        assertThat(account.getMaintenanceFee()).isEqualByComparingTo(CHECKING_FEE);
    }

    private static AccountRequest request(AccountType accountType, List<String> holders) {
        return new AccountRequest(CUSTOMER_ID, accountType, holders, null, null, BigDecimal.TEN);
    }
}
