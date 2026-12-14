package com.bootcamp.account_service.service.strategy;


import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.AccountType;
import com.bootcamp.account_service.model.enums.CustomerType;
import com.bootcamp.account_service.service.interfaces.AccountRuleStrategy;
import io.reactivex.rxjava3.core.Completable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class BusinessAccountStrategy implements AccountRuleStrategy {

    private final AccountProperties accountProperties;

    @Override
    public CustomerType customerType() {
        return CustomerType.BUSINESS;
    }

    @Override
    public Completable validate(CustomerResponse customerResponse, AccountRequest accountRequest) {
        if (accountRequest.accountType() != AccountType.CHECKING) {
            return Completable.error(new BusinessLogicException("Business customers can only have checking accounts"));
        }
        return validateHolders(accountRequest.holders());
    }

    @Override
    public Completable validateUpdate(Account account, AccountRequest accountRequest) {
        return validateHolders(accountRequest.holders());
    }

    @Override
    public void applyConditions(Account account) {
        account.setMaintenanceFee(accountProperties.checkingMaintenanceFee());
    }

    private Completable validateHolders(List<String> holders) {
        return holders == null || holders.isEmpty()
                ? Completable.error(new BusinessLogicException("Business accounts require at least one holder"))
                : Completable.complete();
    }



}
