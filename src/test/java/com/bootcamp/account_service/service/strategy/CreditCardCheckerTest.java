package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.client.credit.ResilientCreditClient;
import com.bootcamp.account_service.dto.response.CreditResponse;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.model.enums.CreditType;
import io.reactivex.rxjava3.core.Single;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditCardCheckerTest {

    private static final String CUSTOMER_ID = "customer-1";
    private static final String NO_CARD_MESSAGE = "Customer must have a credit card to open this account";

    @Mock
    private ResilientCreditClient resilientCreditClient;

    @InjectMocks
    private CreditCardChecker creditCardChecker;

    @Test
    void requireCreditCard_whenCustomerHasCreditCard_completes() {
        when(resilientCreditClient.findByCustomerId(CUSTOMER_ID)).thenReturn(Single.just(List.of(
                new CreditResponse("credit-1", CreditType.LOAN),
                new CreditResponse("credit-2", CreditType.CREDIT_CARD))));

        creditCardChecker.requireCreditCard(CUSTOMER_ID).test()
                .assertComplete()
                .assertNoErrors();
    }

    @Test
    void requireCreditCard_whenCustomerHasOnlyLoans_returnsBusinessError() {
        when(resilientCreditClient.findByCustomerId(CUSTOMER_ID))
                .thenReturn(Single.just(List.of(new CreditResponse("credit-1", CreditType.LOAN))));

        creditCardChecker.requireCreditCard(CUSTOMER_ID).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> NO_CARD_MESSAGE.equals(error.getMessage()));
    }

    @Test
    void requireCreditCard_whenCustomerHasNoCredits_returnsBusinessError() {
        when(resilientCreditClient.findByCustomerId(CUSTOMER_ID)).thenReturn(Single.just(List.of()));

        creditCardChecker.requireCreditCard(CUSTOMER_ID).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> NO_CARD_MESSAGE.equals(error.getMessage()));
    }

    @Test
    void requireCreditCard_whenCreditServiceFails_propagatesError() {
        IllegalStateException failure = new IllegalStateException("Credit service unavailable");
        when(resilientCreditClient.findByCustomerId(CUSTOMER_ID)).thenReturn(Single.error(failure));

        creditCardChecker.requireCreditCard(CUSTOMER_ID).test()
                .assertError(failure);
    }
}
