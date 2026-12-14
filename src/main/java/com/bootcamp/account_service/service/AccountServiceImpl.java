package com.bootcamp.account_service.service;

import com.bootcamp.account_service.client.customer.ResilientCustomerClient;
import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.AccountResponse;
import com.bootcamp.account_service.dto.response.BalanceResponse;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.event.AccountEventPublisher;
import com.bootcamp.account_service.exception.AccountNotFoundException;
import com.bootcamp.account_service.exception.BusinessLogicException;
import com.bootcamp.account_service.mapper.AccountMapper;
import com.bootcamp.account_service.model.Account;
import com.bootcamp.account_service.model.AccountType;
import com.bootcamp.account_service.model.CustomerType;
import com.bootcamp.account_service.repository.AccountRepository;
import com.bootcamp.account_service.service.strategy.AccountRuleStrategy;
import com.bootcamp.account_service.service.strategy.AccountRuleStrategyFactory;
import com.bootcamp.account_service.util.AccountNumberGenerator;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Single;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService{

    private final AccountRepository accountRepository;
    private final AccountMapper accountMapper;
    private final ResilientCustomerClient customerClientAdapter;
    private final AccountProperties accountProperties;
    private final AccountRuleStrategyFactory accountRuleStrategyFactory;
    private final AccountNumberGenerator accountNumberGenerator;
    private final AccountEventPublisher accountEventPublisher;

    @Override
    public Single<AccountResponse> create(AccountRequest accountRequest) {
        log.info("Creating {} account for customer {}", accountRequest.accountType(), accountRequest.customerId());

        return findCustomer(accountRequest.customerId())
                .flatMap(customer -> {
                    AccountRuleStrategy strategy = accountRuleStrategyFactory.getStrategy(customer.customerType());
                    return validateOpeningAmount(accountRequest)
                            .andThen(strategy.validate(customer, accountRequest))
                            .andThen(generateUniqueAccountNumber(accountRequest.accountType()))
                            .flatMap(accountNumber -> accountRepository.save(buildAccount(accountRequest, strategy, accountNumber)));
                })
                .flatMap(saved -> accountEventPublisher.publishAccountCreated(saved).andThen(Single.just(saved)))
                .map(accountMapper::toAccountResponse);
    }

    @Override
    public Flowable<AccountResponse> findAll() {
        log.debug("Finding all accounts");
        return accountRepository.findAll()
                .map(accountMapper::toAccountResponse);
    }

    @Override
    public Single<AccountResponse> findById(String id) {
        log.debug("Finding account {}", id);
        return findAccount(id)
                .map(accountMapper::toAccountResponse);
    }

    @Override
    public Flowable<AccountResponse> findByCustomerId(String customerId) {
        log.debug("Findings accounts of customer {}", customerId);
        return accountRepository.findByCustomerId(customerId)
                .map(accountMapper::toAccountResponse);
    }

    @Override
    public Single<AccountResponse> findByAccountNumber(String accountNumber) {
        log.debug("Finding account by number {}" , accountNumber);
        return accountRepository.findByAccountNumber(accountNumber)
                .switchIfEmpty(Single.error(new AccountNotFoundException(accountNumber)))
                .map(accountMapper::toAccountResponse);
    }

    @Override
    public Single<AccountResponse> update(AccountRequest accountRequest, String id) {
        log.info("Updating account {}", id);
        return findAccount(id)
                .flatMap(account -> {
                    accountMapper.updateAccount(account, accountRequest);
                    if (account.getAccountType() != AccountType.FIXED_TERM) {
                        account.setMovementDay(null);
                    }
                    return accountRepository.save(account);
                })
                .map(accountMapper::toAccountResponse);
    }

    @Override
    public Completable delete(String id) {
        log.info("Deleting account {}" , id);
        return findAccount(id)
                .flatMapCompletable(accountRepository::delete);
    }

    @Override
    public Single<BalanceResponse> getBalance(String id) {
        log.debug("Getting balance of account {}", id);
        return findAccount(id)
                .map(accountMapper::toBalanceResponse);
    }

    @Override
    public Single<AccountResponse> updateBalance(String id, BigDecimal amount) {
        log.debug("Updating balance of account {} with amount {}", id, amount);
        return findAccount(id)
                .flatMap(account -> {
                    BigDecimal newBalance = account.getBalance().add(amount);
                    if (newBalance.compareTo(BigDecimal.ZERO) < 0) {
                        return Single.error(new BusinessLogicException("Insufficient balance"));
                    }
                    if (account.getMinimumDailyAverage() != null && newBalance.compareTo(account.getMinimumDailyAverage()) < 0) {
                        return Single.error(new BusinessLogicException("VIP savings accounts must keep a minimum balance of" + account.getMinimumDailyAverage()));
                    }
                    account.setBalance(newBalance);
                    return accountRepository.save(account);
                })
                .map(accountMapper::toAccountResponse);
    }


    private Single<CustomerResponse> findCustomer(String customerId) {
        return customerClientAdapter.findById(customerId)
                .onErrorResumeNext(error ->
                        error instanceof WebClientResponseException.NotFound
                        ? Single.error(new BusinessLogicException("Customer not found" + customerId))
                        : Single.error(error)
                );
    }

    private Single<Account> findAccount(String id) {
        return accountRepository.findById(id)
                .switchIfEmpty(Single.error(new AccountNotFoundException(id)));
    }

    private Completable validateOpeningAmount(AccountRequest accountRequest) {
        BigDecimal openingAmount = Objects.requireNonNullElse(accountRequest.openingAmount(), BigDecimal.ZERO);
        BigDecimal minimum = accountProperties.minimumOpeningAmount()
                .getOrDefault(accountRequest.accountType(), BigDecimal.ZERO);
        return openingAmount.compareTo(minimum) < 0
                ? Completable.error(new BusinessLogicException("Minimum opening amount for" + accountRequest.accountType() + "is " + minimum))
                : Completable.complete();
    }

    private Single<String> generateUniqueAccountNumber(AccountType accountType) {
        return Single.defer(() -> {
            String accountNumber = accountNumberGenerator.generate(accountType);
            return accountRepository.existsByAccountNumber(accountNumber)
                    .flatMap(exists -> exists
                     ? generateUniqueAccountNumber(accountType)
                     : Single.just(accountNumber));
        });
    }

    private Account buildAccount(AccountRequest accountRequest, AccountRuleStrategy strategy, String accountNumber) {
        Account account = accountMapper.toAccount(accountRequest);
        account.setAccountNumber(accountNumber);
        account.setBalance(Objects.requireNonNullElse(accountRequest.openingAmount(), BigDecimal.ZERO));
        if (account.getAccountType() != AccountType.FIXED_TERM) {
            account.setMovementDay(null);
        }
        account.setFreeTransactionLimit(accountProperties.freeTransactionLimit().get(account.getAccountType()));
        account.setTransactionFee(accountProperties.transactionFee().get(account.getAccountType()));

        strategy.applyConditions(account);
        return account;
    }
}
