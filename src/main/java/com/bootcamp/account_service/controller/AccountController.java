package com.bootcamp.account_service.controller;

import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.AccountResponse;
import com.bootcamp.account_service.dto.response.BalanceResponse;
import com.bootcamp.account_service.dto.request.BalanceUpdateRequest;
import com.bootcamp.account_service.service.interfaces.AccountService;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Single;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Single<AccountResponse> create(@Valid  @RequestBody AccountRequest accountRequest) {
        return accountService.create(accountRequest);
    }

    @GetMapping
    public Flowable<AccountResponse> findAll() {
        return accountService.findAll();
    }

    @GetMapping("/{id}")
    public Single<AccountResponse> findAccountById(@PathVariable String id) {
        return accountService.findById(id);
    }

    @GetMapping("/customer/{customerId}")
    public Flowable<AccountResponse> findByCustomerId(@PathVariable String customerId) {
        return accountService.findByCustomerId(customerId);
    }

    @GetMapping("/number/{accountNumber}")
    public Single <AccountResponse> findByAccountNumber(@PathVariable String accountNumber) {
        return accountService.findByAccountNumber(accountNumber);
    }

    @PutMapping("/{id}")
    public Single<AccountResponse> update(@Valid @RequestBody AccountRequest accountRequest, @PathVariable String id) {
        return accountService.update(accountRequest, id);
    }

    @GetMapping("/{id}/balance")
    public Single<BalanceResponse> getBalance(@PathVariable String id) {
        return accountService.getBalance(id);
    }

    @PatchMapping("/{id}/balance")
    public Single<AccountResponse> update(@Valid @RequestBody BalanceUpdateRequest balanceUpdateRequest,
            @PathVariable String id) {
        return accountService.updateBalance(id, balanceUpdateRequest.amount());
    }

    @DeleteMapping("/{id}")
    public Completable delete(@PathVariable String id) {
        return accountService.delete(id);
    }



}
