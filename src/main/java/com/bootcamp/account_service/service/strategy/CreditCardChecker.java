package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.client.credit.ResilientCreditClient;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.model.enums.CreditType;
import io.reactivex.rxjava3.core.Completable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CreditCardChecker {

    private final ResilientCreditClient resilientCreditClient;

    public Completable requireCreditCard(String customerId) {
        return resilientCreditClient.findByCustomerId(customerId)
                .map(credits -> credits.stream()
                                .anyMatch(credit -> credit.creditType() == CreditType.CREDIT_CARD))
                .flatMapCompletable(hasCard ->
                        hasCard ? Completable.complete()
                                : Completable.error(
                                        new BusinessLogicException(
                                                "Customer must have a credit card to open this account"))
                        );
    }
}
