package com.bootcamp.account_service.service.impl;

import com.bootcamp.account_service.client.customer.ResilientCustomerClient;
import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.AccountResponse;
import com.bootcamp.account_service.dto.response.BalanceResponse;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.event.dto.AccountMovementRequestedEvent;
import com.bootcamp.account_service.event.dto.AccountMovementResultEvent;
import com.bootcamp.account_service.event.publisher.AccountEventPublisher;
import com.bootcamp.account_service.exception.custom.AccountNotFoundException;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.mapper.AccountMapper;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.document.CreditSnapshot;
import com.bootcamp.account_service.model.enums.AccountType;
import com.bootcamp.account_service.repository.AccountRepository;
import com.bootcamp.account_service.repository.CreditSnapshotRepository;
import com.bootcamp.account_service.service.interfaces.AccountRuleStrategy;
import com.bootcamp.account_service.service.interfaces.AccountService;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {

    private final AccountRepository accountRepository;
    private final AccountMapper accountMapper;
    private final ResilientCustomerClient customerClientAdapter;
    private final AccountProperties accountProperties;
    private final AccountRuleStrategyFactory accountRuleStrategyFactory;
    private final AccountNumberGenerator accountNumberGenerator;
    private final AccountEventPublisher accountEventPublisher;
    private final CreditSnapshotRepository creditSnapshotRepository;

    @Override
    public Single<AccountResponse> create(AccountRequest accountRequest) {
        log.info("Creating {} account for customer {}", accountRequest.accountType(), accountRequest.customerId());

        return validateNoOverdueDebt(accountRequest.customerId())
                .andThen(Single.defer(() -> findCustomer(accountRequest.customerId())))
                .flatMap(customer -> {
                    AccountRuleStrategy strategy = accountRuleStrategyFactory.getStrategy(customer.customerType());
                    return validateOpeningAmount(accountRequest)
                            .andThen(strategy.validate(customer, accountRequest))
                            .andThen(generateUniqueAccountNumber(accountRequest.accountType()))
                            .flatMap(accountNumber -> accountRepository.save(
                                    buildAccount(accountRequest, strategy, accountNumber)));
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
                .flatMap(account -> findCustomer(account.getCustomerId())
                        .flatMap(customer -> updateAccount(account, customer, accountRequest)))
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
                .flatMap(account -> applyBalanceChange(account, amount))
                .map(accountMapper::toAccountResponse);
    }

    @Override
    public Single<AccountMovementResultEvent> processMovement(AccountMovementRequestedEvent event) {
        log.info("Processing {} movement {} of {} requested by {}",
                event.type(), event.requestId(), event.amount(), event.origin());
        return Single.defer(() -> applyRequestedMovement(event))
                .map(account -> new AccountMovementResultEvent(
                        event.requestId(), event.origin(), event.type(), true, account.getId(), "Movement applied"))
                .onErrorReturn(error -> {
                    String message = Objects.requireNonNullElse(error.getMessage(), "Unexpected error");
                    log.warn("Movement {} failed: {}", event.requestId(), message);
                    return new AccountMovementResultEvent(
                            event.requestId(), event.origin(), event.type(), false, null, message);
                });
    }

    private Single<Account> applyRequestedMovement(AccountMovementRequestedEvent event) {
        if (event.accountIds() == null || event.accountIds().isEmpty()) {
            return Single.error(new BusinessLogicException("No accounts to apply the movement"));
        }
        if (event.amount() == null || event.amount().signum() <= 0) {
            return Single.error(new BusinessLogicException("Amount must be positive"));
        }
        if (AccountMovementRequestedEvent.DEBIT.equals(event.type())) {
            return debitFirstAvailable(event.accountIds(), event.amount());
        }
        if (AccountMovementRequestedEvent.CREDIT.equals(event.type())) {
            return findAccount(event.accountIds().get(0))
                    .flatMap(account -> applyBalanceChange(account, event.amount()));
        }
        return Single.error(new BusinessLogicException("Unknown movement type: " + event.type()));
    }

    private Single<Account> updateAccount(Account account, CustomerResponse customer, AccountRequest accountRequest) {
        AccountRuleStrategy strategy = accountRuleStrategyFactory.getStrategy(customer.customerType());
        return strategy.validateUpdate(account, accountRequest)
                .andThen(Single.defer(() -> accountRepository.save(applyChanges(account, accountRequest, strategy))));
    }

    private Account applyChanges(Account account, AccountRequest accountRequest, AccountRuleStrategy strategy) {
        accountMapper.updateAccount(account, accountRequest);
        if (account.getAccountType() != AccountType.FIXED_TERM) {
            account.setMovementDay(null);
        }
        strategy.applyConditions(account);
        return account;
    }

    private Single<Account> debitFirstAvailable(List<String> accountIds, BigDecimal amount) {
        return Flowable.fromIterable(accountIds)
                .concatMapSingle(this::findAccount)
                .filter(account -> canDebit(account, amount))
                .firstElement()
                .switchIfEmpty(Single.error(new BusinessLogicException("Insufficient balance")))
                .flatMap(account -> applyBalanceChange(account, amount.negate()));
    }

    private boolean canDebit(Account account, BigDecimal amount) {
        return findBalanceViolation(account, account.getBalance().subtract(amount)).isEmpty();
    }

    private Single<Account> applyBalanceChange(Account account, BigDecimal amount) {
        BigDecimal newBalance = account.getBalance().add(amount);
        Optional<String> violation = findBalanceViolation(account, newBalance);
        if (violation.isPresent()) {
            return Single.error(new BusinessLogicException(violation.get()));
        }
        account.setBalance(newBalance);
        return accountRepository.save(account)
                .flatMap(saved -> accountEventPublisher.publishBalanceUpdated(saved).andThen(Single.just(saved)));
    }

    private Optional<String> findBalanceViolation(Account account, BigDecimal newBalance) {
        if (newBalance.compareTo(BigDecimal.ZERO) < 0) {
            return Optional.of("Insufficient balance");
        }
        if (account.getMinimumDailyAverage() != null && newBalance.compareTo(account.getMinimumDailyAverage()) < 0) {
            return Optional.of("VIP savings accounts must keep a minimum balance of "
                    + account.getMinimumDailyAverage());
        }
        return Optional.empty();
    }


    private Completable validateNoOverdueDebt(String customerId) {
        return creditSnapshotRepository.findByCustomerId(customerId)
                .any(this::isOverdue)
                .flatMapCompletable(hasOverdueDebt -> hasOverdueDebt
                        ? Completable.error(new BusinessLogicException("Customer has overdue debt"))
                        : Completable.complete());
    }

    private boolean isOverdue(CreditSnapshot snapshot) {
        return snapshot.getOutstandingBalance() != null
                && snapshot.getOutstandingBalance().compareTo(BigDecimal.ZERO) > 0
                && snapshot.getDueDate() != null
                && snapshot.getDueDate().isBefore(LocalDate.now());
    }

    private Single<CustomerResponse> findCustomer(String customerId) {
        return customerClientAdapter.findById(customerId)
                .onErrorResumeNext(error ->
                        error instanceof WebClientResponseException.NotFound
                        ? Single.error(new BusinessLogicException("Customer not found: " + customerId))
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
                ? Completable.error(new BusinessLogicException(
                        "Minimum opening amount for " + accountRequest.accountType() + " is " + minimum))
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
