package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.AccountType;
import com.bootcamp.account_service.model.enums.CustomerType;
import com.bootcamp.account_service.repository.AccountRepository;
import io.reactivex.rxjava3.core.Single;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PersonalAccountStrategyTest {

    private static final String CUSTOMER_ID = "customer-1";
    private static final CustomerResponse CUSTOMER = new CustomerResponse(CUSTOMER_ID, CustomerType.PERSONAL);
    private static final BigDecimal CHECKING_FEE = new BigDecimal("10");

    @Mock
    private AccountRepository accountRepository;

    private PersonalAccountStrategy strategy;

    @BeforeEach
    void setUp() {
        AccountProperties properties = new AccountProperties(
                20, CHECKING_FEE, new BigDecimal("500"), Map.of(), Map.of(), Map.of());
        strategy = new PersonalAccountStrategy(accountRepository, properties);
    }

    @Test
    void customerType_returnsPersonal() {
        assertThat(strategy.customerType()).isEqualTo(CustomerType.PERSONAL);
    }

    @Test
    void validateUpdate_whenFixedTermKeepsMovementDay_completes() {
        Account account = Account.builder().accountType(AccountType.FIXED_TERM).movementDay(5).build();

        strategy.validateUpdate(account, request(AccountType.FIXED_TERM, 20)).test()
                .assertComplete()
                .assertNoErrors();
    }

    @Test
    void validateUpdate_whenFixedTermLosesMovementDay_returnsBusinessError() {
        Account account = Account.builder().accountType(AccountType.FIXED_TERM).movementDay(5).build();

        strategy.validateUpdate(account, request(AccountType.FIXED_TERM, null)).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> "Fixed term accounts require a movement day".equals(error.getMessage()));
    }

    @Test
    void validateUpdate_whenNotFixedTerm_doesNotNeedMovementDay() {
        Account account = Account.builder().accountType(AccountType.SAVINGS).build();

        strategy.validateUpdate(account, request(AccountType.SAVINGS, null)).test()
                .assertComplete()
                .assertNoErrors();

        verifyNoInteractions(accountRepository);
    }

    @Test
    void validate_whenFixedTermHasMovementDay_completesWithoutCheckingExistingAccounts() {
        strategy.validate(CUSTOMER, request(AccountType.FIXED_TERM, 15)).test()
                .assertComplete()
                .assertNoErrors();

        verifyNoInteractions(accountRepository);
    }

    @Test
    void validate_whenFixedTermHasNoMovementDay_returnsBusinessError() {
        strategy.validate(CUSTOMER, request(AccountType.FIXED_TERM, null)).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().contains("movement day"));

        verifyNoInteractions(accountRepository);
    }

    @Test
    void validate_whenCustomerHasNoAccountOfThatType_completes() {
        when(accountRepository.existsByCustomerIdAndAccountType(CUSTOMER_ID, AccountType.SAVINGS))
                .thenReturn(Single.just(false));

        strategy.validate(CUSTOMER, request(AccountType.SAVINGS, null)).test()
                .assertComplete()
                .assertNoErrors();
    }

    @Test
    void validate_whenCustomerAlreadyHasAccountOfThatType_returnsBusinessError() {
        when(accountRepository.existsByCustomerIdAndAccountType(CUSTOMER_ID, AccountType.CHECKING))
                .thenReturn(Single.just(true));

        strategy.validate(CUSTOMER, request(AccountType.CHECKING, null)).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().contains("already has a CHECKING"));
    }

    @Test
    void applyConditions_whenSavings_setsNoFeeAndMovementLimitAndClearsHoldersAndSigners() {
        Account account = account(AccountType.SAVINGS);

        strategy.applyConditions(account);

        assertThat(account.getMaintenanceFee()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(account.getMonthlyMovementLimit()).isEqualTo(20);
        assertThat(account.getHolders()).isNull();
        assertThat(account.getAuthorizedSigners()).isNull();
    }

    @Test
    void applyConditions_whenChecking_setsMaintenanceFee() {
        Account account = account(AccountType.CHECKING);

        strategy.applyConditions(account);

        assertThat(account.getMaintenanceFee()).isEqualByComparingTo(CHECKING_FEE);
        assertThat(account.getMonthlyMovementLimit()).isNull();
        assertThat(account.getHolders()).isNull();
    }

    @Test
    void applyConditions_whenFixedTerm_setsNoFee() {
        Account account = account(AccountType.FIXED_TERM);

        strategy.applyConditions(account);

        assertThat(account.getMaintenanceFee()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(account.getMonthlyMovementLimit()).isNull();
        assertThat(account.getAuthorizedSigners()).isNull();
    }

    private static AccountRequest request(AccountType accountType, Integer movementDay) {
        return new AccountRequest(CUSTOMER_ID, accountType, null, null, movementDay, BigDecimal.TEN);
    }

    private static Account account(AccountType accountType) {
        return Account.builder()
                .accountType(accountType)
                .holders(List.of("holder-1"))
                .authorizedSigners(List.of("signer-1"))
                .build();
    }
}
