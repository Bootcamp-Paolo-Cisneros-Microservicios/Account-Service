package com.bootcamp.account_service.service.interfaces;

import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.CustomerType;
import io.reactivex.rxjava3.core.Completable;

public interface AccountRuleStrategy {
    CustomerType customerType();

    Completable validate(CustomerResponse customerResponse, AccountRequest accountRequest);

    void applyConditions(Account account);

    Completable validateUpdate(Account account, AccountRequest accountRequest);
}
