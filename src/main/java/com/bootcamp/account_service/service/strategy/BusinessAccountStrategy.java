package com.bootcamp.account_service.service.strategy;


import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.exception.BusinessLogicException;
import com.bootcamp.account_service.model.Account;
import com.bootcamp.account_service.model.AccountType;
import com.bootcamp.account_service.model.CustomerType;
import io.reactivex.rxjava3.core.Completable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BusinessAccountStrategy implements AccountRuleStrategy {

    private final AccountProperties accountProperties;

    @Override
    public CustomerType customerType(){
        return CustomerType.BUSINESS;
    }

    @Override
    public Completable validate(CustomerResponse customerResponse, AccountRequest accountRequest) {
        if (accountRequest.accountType() != AccountType.CHECKING) {
            return Completable.error(new BusinessLogicException("Business customers can only have checking accounts"));
        }
        if (accountRequest.holders() == null || accountRequest.holders().isEmpty()){
            return Completable.error(new BusinessLogicException("Business accounts require at least one holder"));
        }
        return Completable.complete();
    }

    @Override
    public void applyConditions(Account account) {
        account.setMaintenanceFee(accountProperties.checkingMaintenanceFee());
    }



}
