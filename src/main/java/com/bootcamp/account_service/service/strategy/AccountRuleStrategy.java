package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.model.Account;
import com.bootcamp.account_service.model.CustomerType;
import io.reactivex.rxjava3.core.Completable;

public interface AccountRuleStrategy {
    CustomerType customerType();

    Completable validate(CustomerResponse customerResponse, AccountRequest accountRequest);

    void applyConditions(Account account);
}
