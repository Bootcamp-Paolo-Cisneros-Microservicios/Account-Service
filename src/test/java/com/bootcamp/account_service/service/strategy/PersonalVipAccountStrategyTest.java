package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.AccountType;
import com.bootcamp.account_service.model.enums.CustomerType;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.subjects.CompletableSubject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PersonalVipAccountStrategyTest {

    private static final String CUSTOMER_ID = "customer-1";
    private static final CustomerResponse CUSTOMER = new CustomerResponse(CUSTOMER_ID, CustomerType.VIP);
    private static final BigDecimal VIP_MINIMUM = new BigDecimal("500");

    @Mock
    private PersonalAccountStrategy personalAccountStrategy;
    @Mock
    private CreditCardChecker creditCardChecker;

    private PersonalVipAccountStrategy strategy;

    @BeforeEach
    void setUp() {
        AccountProperties properties = new AccountProperties(
                20, new BigDecimal("10"), VIP_MINIMUM, Map.of(), Map.of(), Map.of());
        strategy = new PersonalVipAccountStrategy(personalAccountStrategy, creditCardChecker, properties);
    }

    @Test
    void customerType_returnsVip() {
        assertThat(strategy.customerType()).isEqualTo(CustomerType.VIP);
    }

    @Test
    void validateUpdate_appliesPersonalUpdateRulesOnly() {
        Account account = Account.builder().accountType(AccountType.SAVINGS).build();
        AccountRequest request = request(AccountType.SAVINGS, BigDecimal.ZERO);
        when(personalAccountStrategy.validateUpdate(account, request)).thenReturn(Completable.complete());

        strategy.validateUpdate(account, request).test()
                .assertComplete()
                .assertNoErrors();

        verifyNoInteractions(creditCardChecker);
    }

    @Test
    void validate_whenNotSavings_appliesOnlyPersonalRules() {
        AccountRequest request = request(AccountType.CHECKING, null);
        when(personalAccountStrategy.validate(CUSTOMER, request)).thenReturn(Completable.complete());

        strategy.validate(CUSTOMER, request).test()
                .assertComplete()
                .assertNoErrors();

        verifyNoInteractions(creditCardChecker);
    }

    @Test
    void validate_whenSavingsMeetsMinimumAndCustomerHasCreditCard_completes() {
        AccountRequest request = request(AccountType.SAVINGS, VIP_MINIMUM);
        when(personalAccountStrategy.validate(CUSTOMER, request)).thenReturn(Completable.complete());
        when(creditCardChecker.requireCreditCard(CUSTOMER_ID)).thenReturn(Completable.complete());

        strategy.validate(CUSTOMER, request).test()
                .assertComplete()
                .assertNoErrors();
    }

    @Test
    void validate_whenSavingsOpeningAmountIsBelowMinimum_returnsBusinessError() {
        AccountRequest request = request(AccountType.SAVINGS, null);
        when(personalAccountStrategy.validate(CUSTOMER, request)).thenReturn(Completable.complete());
        CompletableSubject creditCardCheck = CompletableSubject.create();
        when(creditCardChecker.requireCreditCard(CUSTOMER_ID)).thenReturn(creditCardCheck);

        strategy.validate(CUSTOMER, request).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().contains(VIP_MINIMUM.toString()));

        assertThat(creditCardCheck.hasObservers()).isFalse();
    }

    @Test
    void validate_whenSavingsCustomerHasNoCreditCard_returnsBusinessError() {
        AccountRequest request = request(AccountType.SAVINGS, new BigDecimal("600"));
        when(personalAccountStrategy.validate(CUSTOMER, request)).thenReturn(Completable.complete());
        when(creditCardChecker.requireCreditCard(CUSTOMER_ID)).thenReturn(Completable.error(
                new BusinessLogicException("Customer must have a credit card to open this account")));

        strategy.validate(CUSTOMER, request).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().contains("credit card"));
    }

    @Test
    void validate_whenPersonalRulesFail_returnsTheirErrorWithoutCheckingCreditCard() {
        AccountRequest request = request(AccountType.SAVINGS, new BigDecimal("600"));
        when(personalAccountStrategy.validate(CUSTOMER, request)).thenReturn(Completable.error(
                new BusinessLogicException("Personal customer already has a SAVINGS account")));
        CompletableSubject creditCardCheck = CompletableSubject.create();
        when(creditCardChecker.requireCreditCard(CUSTOMER_ID)).thenReturn(creditCardCheck);

        strategy.validate(CUSTOMER, request).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().contains("already has a SAVINGS"));

        assertThat(creditCardCheck.hasObservers()).isFalse();
    }

    @Test
    void applyConditions_whenSavings_appliesPersonalConditionsAndVipMinimum() {
        Account account = Account.builder().accountType(AccountType.SAVINGS).build();

        strategy.applyConditions(account);

        verify(personalAccountStrategy).applyConditions(account);
        assertThat(account.getMinimumDailyAverage()).isEqualByComparingTo(VIP_MINIMUM);
    }

    @Test
    void applyConditions_whenChecking_doesNotSetVipMinimum() {
        Account account = Account.builder().accountType(AccountType.CHECKING).build();

        strategy.applyConditions(account);

        verify(personalAccountStrategy).applyConditions(account);
        assertThat(account.getMinimumDailyAverage()).isNull();
    }

    private static AccountRequest request(AccountType accountType, BigDecimal openingAmount) {
        return new AccountRequest(CUSTOMER_ID, accountType, null, null, null, openingAmount);
    }
}
