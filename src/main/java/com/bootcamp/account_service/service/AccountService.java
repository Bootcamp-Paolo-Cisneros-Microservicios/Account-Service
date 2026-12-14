package com.bootcamp.account_service.service;

import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.AccountResponse;
import com.bootcamp.account_service.dto.response.BalanceResponse;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Single;

import java.math.BigDecimal;

public interface AccountService {
    Single<AccountResponse> create(AccountRequest accountRequest);
    Flowable<AccountResponse> findAll();
    Single<AccountResponse> findById(String id);
    Flowable<AccountResponse> findByCustomerId(String customerId);
    Single<AccountResponse> findByAccountNumber(String accountNumber);
    Single<AccountResponse> update(AccountRequest accountRequest, String id);
    Completable delete(String id);
    Single<BalanceResponse> getBalance(String id);
    Single<AccountResponse> updateBalance(String id, BigDecimal amount);
}
