package com.bootcamp.account_service.repository;

import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.AccountType;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import org.springframework.data.repository.reactive.RxJava3CrudRepository;

public interface AccountRepository extends RxJava3CrudRepository<Account, String> {
    Flowable<Account> findByCustomerId(String customerId);
    Single<Boolean> existsByCustomerIdAndAccountType(String customerId, AccountType accountType);
    Single<Boolean> existsByAccountNumber(String accountNumber);
    Maybe<Account> findByAccountNumber(String accountNumber);

}
