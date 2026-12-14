package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.AccountType;
import com.bootcamp.account_service.model.enums.CustomerType;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.subjects.CompletableSubject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BusinessPymeAccountStrategyTest {

    private static final String CUSTOMER_ID = "customer-1";
    private static final CustomerResponse CUSTOMER = new CustomerResponse(CUSTOMER_ID, CustomerType.PYME);
    private static final AccountRequest REQUEST = new AccountRequest(
            CUSTOMER_ID, AccountType.CHECKING, List.of("holder-1"), null, null, BigDecimal.TEN);

    @Mock
    private BusinessAccountStrategy businessAccountStrategy;
    @Mock
    private CreditCardChecker creditCardChecker;

    @InjectMocks
    private BusinessPymeAccountStrategy strategy;

    @Test
    void customerType_returnsPyme() {
        assertThat(strategy.customerType()).isEqualTo(CustomerType.PYME);
    }

    @Test
    void validateUpdate_appliesBusinessUpdateRulesOnly() {
        Account account = Account.builder().accountType(AccountType.CHECKING).build();
        when(businessAccountStrategy.validateUpdate(account, REQUEST)).thenReturn(Completable.complete());

        strategy.validateUpdate(account, REQUEST).test()
                .assertComplete()
                .assertNoErrors();

        verifyNoInteractions(creditCardChecker);
    }

    @Test
    void validate_whenBusinessRulesPassAndCustomerHasCreditCard_completes() {
        when(businessAccountStrategy.validate(CUSTOMER, REQUEST)).thenReturn(Completable.complete());
        when(creditCardChecker.requireCreditCard(CUSTOMER_ID)).thenReturn(Completable.complete());

        strategy.validate(CUSTOMER, REQUEST).test()
                .assertComplete()
                .assertNoErrors();
    }

    @Test
    void validate_whenBusinessRulesFail_returnsTheirErrorWithoutCheckingCreditCard() {
        when(businessAccountStrategy.validate(CUSTOMER, REQUEST)).thenReturn(Completable.error(
                new BusinessLogicException("Business accounts require at least one holder")));
        CompletableSubject creditCardCheck = CompletableSubject.create();
        when(creditCardChecker.requireCreditCard(CUSTOMER_ID)).thenReturn(creditCardCheck);

        strategy.validate(CUSTOMER, REQUEST).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> "Business accounts require at least one holder".equals(error.getMessage()));

        assertThat(creditCardCheck.hasObservers()).isFalse();
    }

    @Test
    void validate_whenCustomerHasNoCreditCard_returnsBusinessError() {
        when(businessAccountStrategy.validate(CUSTOMER, REQUEST)).thenReturn(Completable.complete());
        when(creditCardChecker.requireCreditCard(CUSTOMER_ID)).thenReturn(Completable.error(
                new BusinessLogicException("Customer must have a credit card to open this account")));

        strategy.validate(CUSTOMER, REQUEST).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().contains("credit card"));
    }

    @Test
    void applyConditions_appliesBusinessConditionsWithoutMaintenanceFee() {
        Account account = Account.builder()
                .accountType(AccountType.CHECKING)
                .maintenanceFee(new BigDecimal("10"))
                .build();

        strategy.applyConditions(account);

        verify(businessAccountStrategy).applyConditions(account);
        assertThat(account.getMaintenanceFee()).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
