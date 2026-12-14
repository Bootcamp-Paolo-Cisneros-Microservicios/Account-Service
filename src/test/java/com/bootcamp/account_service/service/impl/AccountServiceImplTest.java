package com.bootcamp.account_service.service.impl;

import com.bootcamp.account_service.client.customer.ResilientCustomerClient;
import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.AccountResponse;
import com.bootcamp.account_service.dto.response.BalanceResponse;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.event.publisher.AccountEventPublisher;
import com.bootcamp.account_service.event.dto.AccountMovementRequestedEvent;
import com.bootcamp.account_service.event.dto.AccountMovementResultEvent;
import com.bootcamp.account_service.exception.custom.AccountNotFoundException;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.mapper.AccountMapper;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.AccountType;
import com.bootcamp.account_service.model.document.CreditSnapshot;
import com.bootcamp.account_service.model.enums.CustomerType;
import com.bootcamp.account_service.repository.AccountRepository;
import com.bootcamp.account_service.repository.CreditSnapshotRepository;
import com.bootcamp.account_service.service.interfaces.AccountRuleStrategy;
import com.bootcamp.account_service.service.strategy.AccountRuleStrategyFactory;
import com.bootcamp.account_service.util.AccountNumberGenerator;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.subjects.CompletableSubject;
import io.reactivex.rxjava3.subscribers.TestSubscriber;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.bootcamp.account_service.event.dto.AccountMovementRequestedEvent.CREDIT;
import static com.bootcamp.account_service.event.dto.AccountMovementRequestedEvent.DEBIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceImplTest {

    private static final String CUSTOMER_ID = "customer-1";
    private static final String ACCOUNT_ID = "account-1";
    private static final String OTHER_ACCOUNT_ID = "account-2";
    private static final String ACCOUNT_NUMBER = "123-12345678-0-45";
    private static final String REQUEST_ID = "request-1";
    private static final String ORIGIN = "transaction-service";
    private static final BigDecimal VIP_MINIMUM = new BigDecimal("500");

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private ResilientCustomerClient customerClient;
    @Mock
    private AccountRuleStrategyFactory accountRuleStrategyFactory;
    @Mock
    private AccountRuleStrategy accountRuleStrategy;
    @Mock
    private AccountNumberGenerator accountNumberGenerator;
    @Mock
    private AccountEventPublisher accountEventPublisher;
    @Mock
    private CreditSnapshotRepository creditSnapshotRepository;

    private final AccountMapper accountMapper = Mappers.getMapper(AccountMapper.class);

    private final AccountProperties accountProperties = new AccountProperties(
            20,
            new BigDecimal("10"),
            VIP_MINIMUM,
            Map.of(AccountType.SAVINGS, new BigDecimal("100")),
            Map.of(AccountType.SAVINGS, 20, AccountType.CHECKING, 30),
            Map.of(AccountType.SAVINGS, new BigDecimal("1.5"), AccountType.CHECKING, new BigDecimal("2")));

    private AccountServiceImpl accountService;

    @BeforeEach
    void setUp() {
        accountService = new AccountServiceImpl(accountRepository, accountMapper, customerClient, accountProperties,
                accountRuleStrategyFactory, accountNumberGenerator, accountEventPublisher, creditSnapshotRepository);
    }

    @Test
    void create_whenRequestIsValid_savesAccountAndPublishesEvent() {
        AccountRequest request = new AccountRequest(CUSTOMER_ID, AccountType.SAVINGS, List.of("holder-1"), null, 10,
                new BigDecimal("150"));
        when(creditSnapshotRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.empty());
        CustomerResponse customer = stubCustomer(CustomerType.PERSONAL);
        stubAccountCreation(request, customer);

        accountService.create(request).test()
                .assertComplete()
                .assertValue(new AccountResponse(ACCOUNT_ID, CUSTOMER_ID, ACCOUNT_NUMBER, AccountType.SAVINGS,
                        new BigDecimal("150"), null, null, null, List.of("holder-1"), null,
                        20, new BigDecimal("1.5")));

        Account saved = captureSavedAccount();
        assertThat(saved.getMovementDay()).isNull();
        assertThat(saved.getFreeTransactionLimit()).isEqualTo(20);
        assertThat(saved.getTransactionFee()).isEqualByComparingTo("1.5");
        verify(accountRuleStrategy).applyConditions(saved);
        verify(accountEventPublisher).publishAccountCreated(saved);
    }

    @Test
    void create_whenFixedTermWithoutOpeningAmount_keepsMovementDayAndStartsAtZero() {
        AccountRequest request = new AccountRequest(CUSTOMER_ID, AccountType.FIXED_TERM, null, null, 15, null);
        when(creditSnapshotRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.empty());
        CustomerResponse customer = stubCustomer(CustomerType.PERSONAL);
        stubAccountCreation(request, customer);

        accountService.create(request).test()
                .assertComplete()
                .assertValue(response -> response.movementDay() == 15
                        && response.balance().compareTo(BigDecimal.ZERO) == 0);

        Account saved = captureSavedAccount();
        assertThat(saved.getFreeTransactionLimit()).isNull();
        assertThat(saved.getTransactionFee()).isNull();
    }

    @Test
    void create_whenGeneratedNumberAlreadyExists_retriesWithNewNumber() {
        AccountRequest request = savingsRequest("150");
        when(creditSnapshotRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.empty());
        CustomerResponse customer = stubCustomer(CustomerType.PERSONAL);
        when(accountRuleStrategy.validate(customer, request)).thenReturn(Completable.complete());
        when(accountNumberGenerator.generate(AccountType.SAVINGS)).thenReturn("taken-number", ACCOUNT_NUMBER);
        when(accountRepository.existsByAccountNumber("taken-number")).thenReturn(Single.just(true));
        when(accountRepository.existsByAccountNumber(ACCOUNT_NUMBER)).thenReturn(Single.just(false));
        stubSaveReturnsArgument();
        when(accountEventPublisher.publishAccountCreated(any(Account.class))).thenReturn(Completable.complete());

        accountService.create(request).test()
                .assertComplete()
                .assertValue(response -> ACCOUNT_NUMBER.equals(response.accountNumber()));

        verify(accountNumberGenerator, times(2)).generate(AccountType.SAVINGS);
    }

    @Test
    void create_whenCustomerHasOverdueDebt_returnsBusinessError() {
        AccountRequest request = savingsRequest("150");
        when(creditSnapshotRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.just(
                snapshot(new BigDecimal("100"), LocalDate.now().plusDays(10)),
                snapshot(new BigDecimal("250"), LocalDate.now().minusDays(1))));

        accountService.create(request).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> "Customer has overdue debt".equals(error.getMessage()));

        verifyNoInteractions(customerClient, accountRepository, accountEventPublisher);
    }

    @Test
    void create_whenCreditsAreNotOverdue_createsAccount() {
        AccountRequest request = savingsRequest("150");
        when(creditSnapshotRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.just(
                snapshot(new BigDecimal("100"), LocalDate.now().plusDays(1)),
                snapshot(BigDecimal.ZERO, LocalDate.now().minusDays(1)),
                snapshot(null, LocalDate.now().minusDays(1)),
                snapshot(new BigDecimal("100"), null)));
        CustomerResponse customer = stubCustomer(CustomerType.PERSONAL);
        stubAccountCreation(request, customer);

        accountService.create(request).test()
                .assertComplete()
                .assertValue(response -> ACCOUNT_ID.equals(response.id()));
    }

    @Test
    void create_whenCustomerDoesNotExist_returnsBusinessError() {
        AccountRequest request = savingsRequest("150");
        when(creditSnapshotRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.empty());
        when(customerClient.findById(CUSTOMER_ID)).thenReturn(Single.error(httpError(HttpStatus.NOT_FOUND)));

        accountService.create(request).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().startsWith("Customer not found")
                        && error.getMessage().contains(CUSTOMER_ID));

        verifyNoInteractions(accountRuleStrategyFactory, accountRepository);
    }

    @Test
    void create_whenCustomerServiceFails_propagatesOriginalError() {
        AccountRequest request = savingsRequest("150");
        WebClientResponseException serverError = httpError(HttpStatus.INTERNAL_SERVER_ERROR);
        when(creditSnapshotRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.empty());
        when(customerClient.findById(CUSTOMER_ID)).thenReturn(Single.error(serverError));

        accountService.create(request).test()
                .assertError(serverError);

        verifyNoInteractions(accountRuleStrategyFactory, accountRepository);
    }

    @Test
    void create_whenOpeningAmountIsBelowMinimum_returnsBusinessError() {
        AccountRequest request = savingsRequest("50");
        when(creditSnapshotRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.empty());
        CustomerResponse customer = stubCustomer(CustomerType.PERSONAL);
        CompletableSubject strategyValidation = CompletableSubject.create();
        when(accountRuleStrategy.validate(customer, request)).thenReturn(strategyValidation);

        accountService.create(request).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().contains("SAVINGS") && error.getMessage().contains("100"));

        assertThat(strategyValidation.hasObservers()).isFalse();
        verifyNoInteractions(accountNumberGenerator, accountRepository, accountEventPublisher);
    }

    @Test
    void create_whenStrategyRulesFail_returnsBusinessError() {
        AccountRequest request = savingsRequest("150");
        when(creditSnapshotRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.empty());
        CustomerResponse customer = stubCustomer(CustomerType.BUSINESS);
        when(accountRuleStrategy.validate(customer, request)).thenReturn(
                Completable.error(new BusinessLogicException("Business customers can only have checking accounts")));

        accountService.create(request).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> "Business customers can only have checking accounts".equals(error.getMessage()));

        verifyNoInteractions(accountNumberGenerator, accountRepository, accountEventPublisher);
    }

    @Test
    void create_whenNoRulesForCustomerType_returnsBusinessError() {
        AccountRequest request = savingsRequest("150");
        when(creditSnapshotRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.empty());
        when(customerClient.findById(CUSTOMER_ID))
                .thenReturn(Single.just(new CustomerResponse(CUSTOMER_ID, CustomerType.VIP)));
        when(accountRuleStrategyFactory.getStrategy(CustomerType.VIP))
                .thenThrow(new BusinessLogicException("No account rules defined for VIP"));

        accountService.create(request).test()
                .assertError(BusinessLogicException.class);

        verifyNoInteractions(accountRepository, accountEventPublisher);
    }

    @Test
    void findAll_returnsAllAccountsMapped() {
        when(accountRepository.findAll()).thenReturn(Flowable.just(
                account(ACCOUNT_ID, "100"), account(OTHER_ACCOUNT_ID, "200")));

        TestSubscriber<AccountResponse> subscriber = accountService.findAll().test();

        subscriber.assertComplete().assertValueCount(2);
        assertThat(subscriber.values()).extracting(AccountResponse::id).containsExactly(ACCOUNT_ID, OTHER_ACCOUNT_ID);
    }

    @Test
    void findByCustomerId_returnsCustomerAccountsMapped() {
        when(accountRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.just(account(ACCOUNT_ID, "100")));

        accountService.findByCustomerId(CUSTOMER_ID).test()
                .assertComplete()
                .assertValue(response -> ACCOUNT_ID.equals(response.id()) && CUSTOMER_ID.equals(response.customerId()));
    }

    @Test
    void findById_whenAccountExists_returnsResponse() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(account(ACCOUNT_ID, "100")));

        accountService.findById(ACCOUNT_ID).test()
                .assertComplete()
                .assertValue(new AccountResponse(ACCOUNT_ID, CUSTOMER_ID, ACCOUNT_NUMBER, AccountType.SAVINGS,
                        new BigDecimal("100"), null, null, null, null, null, null, null));
    }

    @Test
    void findById_whenAccountDoesNotExist_returnsNotFound() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.empty());

        accountService.findById(ACCOUNT_ID).test()
                .assertError(AccountNotFoundException.class)
                .assertError(error -> ("Account not found: " + ACCOUNT_ID).equals(error.getMessage()));
    }

    @Test
    void findByAccountNumber_whenAccountExists_returnsResponse() {
        when(accountRepository.findByAccountNumber(ACCOUNT_NUMBER)).thenReturn(Maybe.just(account(ACCOUNT_ID, "100")));

        accountService.findByAccountNumber(ACCOUNT_NUMBER).test()
                .assertComplete()
                .assertValue(response -> ACCOUNT_NUMBER.equals(response.accountNumber()));
    }

    @Test
    void findByAccountNumber_whenAccountDoesNotExist_returnsNotFound() {
        when(accountRepository.findByAccountNumber(ACCOUNT_NUMBER)).thenReturn(Maybe.empty());

        accountService.findByAccountNumber(ACCOUNT_NUMBER).test()
                .assertError(AccountNotFoundException.class)
                .assertError(error -> error.getMessage().contains(ACCOUNT_NUMBER));
    }

    @Test
    void update_whenAccountExists_updatesEditableFieldsAndAppliesStrategyConditions() {
        Account existing = account(ACCOUNT_ID, "100");
        AccountRequest request = new AccountRequest("other-customer", AccountType.CHECKING, List.of("holder-1"),
                List.of("signer-1"), 12, new BigDecimal("999"));
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(existing));
        stubCustomer(CustomerType.BUSINESS);
        when(accountRuleStrategy.validateUpdate(existing, request)).thenReturn(Completable.complete());
        stubSaveReturnsArgument();

        accountService.update(request, ACCOUNT_ID).test()
                .assertComplete()
                .assertValue(new AccountResponse(ACCOUNT_ID, CUSTOMER_ID, ACCOUNT_NUMBER, AccountType.SAVINGS,
                        new BigDecimal("100"), null, null, null, List.of("holder-1"), List.of("signer-1"),
                        null, null));

        verify(accountRuleStrategy).applyConditions(existing);
        verify(accountRepository).save(existing);
    }

    @Test
    void update_whenFixedTermAccount_keepsNewMovementDay() {
        Account existing = account(ACCOUNT_ID, "100");
        existing.setAccountType(AccountType.FIXED_TERM);
        existing.setMovementDay(5);
        AccountRequest request = new AccountRequest(CUSTOMER_ID, AccountType.FIXED_TERM, null, null, 20, null);
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(existing));
        stubCustomer(CustomerType.PERSONAL);
        when(accountRuleStrategy.validateUpdate(existing, request)).thenReturn(Completable.complete());
        stubSaveReturnsArgument();

        accountService.update(request, ACCOUNT_ID).test()
                .assertComplete()
                .assertValue(response -> response.movementDay() == 20);
    }

    @Test
    void update_whenStrategyRejectsTheChange_returnsBusinessErrorWithoutSaving() {
        Account existing = account(ACCOUNT_ID, "100");
        existing.setAccountType(AccountType.FIXED_TERM);
        existing.setMovementDay(5);
        AccountRequest request = new AccountRequest(CUSTOMER_ID, AccountType.FIXED_TERM, null, null, null, null);
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(existing));
        stubCustomer(CustomerType.PERSONAL);
        when(accountRuleStrategy.validateUpdate(existing, request)).thenReturn(Completable.error(
                new BusinessLogicException("Fixed term accounts require a movement day")));

        accountService.update(request, ACCOUNT_ID).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> "Fixed term accounts require a movement day".equals(error.getMessage()));

        assertThat(existing.getMovementDay()).isEqualTo(5);
        verify(accountRuleStrategy, never()).applyConditions(any(Account.class));
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void update_whenCustomerDoesNotExist_returnsBusinessErrorWithoutSaving() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(account(ACCOUNT_ID, "100")));
        when(customerClient.findById(CUSTOMER_ID)).thenReturn(Single.error(httpError(HttpStatus.NOT_FOUND)));

        accountService.update(savingsRequest("100"), ACCOUNT_ID).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> ("Customer not found: " + CUSTOMER_ID).equals(error.getMessage()));

        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void update_whenAccountDoesNotExist_returnsNotFound() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.empty());

        accountService.update(savingsRequest("100"), ACCOUNT_ID).test()
                .assertError(AccountNotFoundException.class);

        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(customerClient);
    }

    @Test
    void delete_whenAccountExists_deletesIt() {
        Account existing = account(ACCOUNT_ID, "100");
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(existing));
        when(accountRepository.delete(existing)).thenReturn(Completable.complete());

        accountService.delete(ACCOUNT_ID).test()
                .assertComplete()
                .assertNoErrors();

        verify(accountRepository).delete(existing);
    }

    @Test
    void delete_whenAccountDoesNotExist_returnsNotFound() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.empty());

        accountService.delete(ACCOUNT_ID).test()
                .assertError(AccountNotFoundException.class);

        verify(accountRepository, never()).delete(any(Account.class));
    }

    @Test
    void getBalance_whenAccountExists_returnsBalance() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(account(ACCOUNT_ID, "250")));

        accountService.getBalance(ACCOUNT_ID).test()
                .assertComplete()
                .assertValue(new BalanceResponse(ACCOUNT_ID, AccountType.SAVINGS, new BigDecimal("250")));
    }

    @Test
    void getBalance_whenAccountDoesNotExist_returnsNotFound() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.empty());

        accountService.getBalance(ACCOUNT_ID).test()
                .assertError(AccountNotFoundException.class);
    }

    @Test
    void updateBalance_whenDeposit_savesNewBalanceAndPublishesEvent() {
        Account existing = account(ACCOUNT_ID, "100");
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(existing));
        stubSaveReturnsArgument();
        stubBalanceUpdatedEvent();

        accountService.updateBalance(ACCOUNT_ID, new BigDecimal("50")).test()
                .assertComplete()
                .assertValue(response -> response.balance().compareTo(new BigDecimal("150")) == 0);

        verify(accountRepository).save(existing);
        verify(accountEventPublisher).publishBalanceUpdated(existing);
    }

    @Test
    void updateBalance_whenWithdrawalLeavesZero_savesNewBalance() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(account(ACCOUNT_ID, "100")));
        stubSaveReturnsArgument();
        stubBalanceUpdatedEvent();

        accountService.updateBalance(ACCOUNT_ID, new BigDecimal("-100")).test()
                .assertComplete()
                .assertValue(response -> response.balance().signum() == 0);
    }

    @Test
    void updateBalance_whenWithdrawalExceedsBalance_returnsInsufficientBalance() {
        Account existing = account(ACCOUNT_ID, "100");
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(existing));

        accountService.updateBalance(ACCOUNT_ID, new BigDecimal("-150")).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> "Insufficient balance".equals(error.getMessage()));

        assertThat(existing.getBalance()).isEqualByComparingTo("100");
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(accountEventPublisher);
    }

    @Test
    void updateBalance_whenWithdrawalBreaksVipMinimum_returnsBusinessError() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(vipSavingsAccount(ACCOUNT_ID, "600")));

        accountService.updateBalance(ACCOUNT_ID, new BigDecimal("-200")).test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().contains("minimum balance of " + VIP_MINIMUM));

        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void updateBalance_whenVipWithdrawalKeepsMinimum_savesNewBalance() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(vipSavingsAccount(ACCOUNT_ID, "600")));
        stubSaveReturnsArgument();
        stubBalanceUpdatedEvent();

        accountService.updateBalance(ACCOUNT_ID, new BigDecimal("-100")).test()
                .assertComplete()
                .assertValue(response -> response.balance().compareTo(VIP_MINIMUM) == 0);
    }

    @Test
    void updateBalance_whenAccountDoesNotExist_returnsNotFound() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.empty());

        accountService.updateBalance(ACCOUNT_ID, BigDecimal.TEN).test()
                .assertError(AccountNotFoundException.class);
    }

    @Test
    void processMovement_whenDebitAndFirstAccountHasFunds_debitsFirstAccount() {
        Account first = account(ACCOUNT_ID, "200");
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(first));
        stubSaveReturnsArgument();
        stubBalanceUpdatedEvent();

        accountService.processMovement(movement(DEBIT, "100", ACCOUNT_ID, OTHER_ACCOUNT_ID)).test()
                .assertComplete()
                .assertValue(successResult(DEBIT, ACCOUNT_ID));

        assertThat(first.getBalance()).isEqualByComparingTo("100");
        verify(accountRepository, never()).findById(OTHER_ACCOUNT_ID);
        verify(accountEventPublisher).publishBalanceUpdated(first);
    }

    @Test
    void processMovement_whenDebitAndFirstAccountLacksFunds_debitsNextAccountWithFunds() {
        Account first = account(ACCOUNT_ID, "50");
        Account second = account(OTHER_ACCOUNT_ID, "500");
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(first));
        when(accountRepository.findById(OTHER_ACCOUNT_ID)).thenReturn(Maybe.just(second));
        stubSaveReturnsArgument();
        stubBalanceUpdatedEvent();

        accountService.processMovement(movement(DEBIT, "100", ACCOUNT_ID, OTHER_ACCOUNT_ID)).test()
                .assertComplete()
                .assertValue(successResult(DEBIT, OTHER_ACCOUNT_ID));

        assertThat(first.getBalance()).isEqualByComparingTo("50");
        assertThat(second.getBalance()).isEqualByComparingTo("400");
        verify(accountRepository).save(second);
        verify(accountRepository, never()).save(first);
    }

    @Test
    void processMovement_whenDebitWouldBreakVipMinimum_debitsNextAccount() {
        Account vip = vipSavingsAccount(ACCOUNT_ID, "550");
        Account regular = account(OTHER_ACCOUNT_ID, "300");
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(vip));
        when(accountRepository.findById(OTHER_ACCOUNT_ID)).thenReturn(Maybe.just(regular));
        stubSaveReturnsArgument();
        stubBalanceUpdatedEvent();

        accountService.processMovement(movement(DEBIT, "100", ACCOUNT_ID, OTHER_ACCOUNT_ID)).test()
                .assertComplete()
                .assertValue(successResult(DEBIT, OTHER_ACCOUNT_ID));

        assertThat(vip.getBalance()).isEqualByComparingTo("550");
        assertThat(regular.getBalance()).isEqualByComparingTo("200");
    }

    @Test
    void processMovement_whenDebitAndNoAccountHasFunds_returnsInsufficientBalanceResult() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(account(ACCOUNT_ID, "50")));
        when(accountRepository.findById(OTHER_ACCOUNT_ID))
                .thenReturn(Maybe.just(vipSavingsAccount(OTHER_ACCOUNT_ID, "550")));

        accountService.processMovement(movement(DEBIT, "100", ACCOUNT_ID, OTHER_ACCOUNT_ID)).test()
                .assertComplete()
                .assertNoErrors()
                .assertValue(failedResult(DEBIT, "Insufficient balance"));

        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(accountEventPublisher);
    }

    @Test
    void processMovement_whenDebitAccountDoesNotExist_returnsFailedResult() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.empty());

        accountService.processMovement(movement(DEBIT, "100", ACCOUNT_ID)).test()
                .assertNoErrors()
                .assertValue(failedResult(DEBIT, "Account not found: " + ACCOUNT_ID));
    }

    @Test
    void processMovement_whenCredit_creditsFirstAccount() {
        Account first = account(ACCOUNT_ID, "100");
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(first));
        stubSaveReturnsArgument();
        stubBalanceUpdatedEvent();

        accountService.processMovement(movement(CREDIT, "50", ACCOUNT_ID, OTHER_ACCOUNT_ID)).test()
                .assertComplete()
                .assertValue(successResult(CREDIT, ACCOUNT_ID));

        assertThat(first.getBalance()).isEqualByComparingTo("150");
        verify(accountRepository, never()).findById(OTHER_ACCOUNT_ID);
        verify(accountEventPublisher).publishBalanceUpdated(first);
    }

    @Test
    void processMovement_whenCreditAccountDoesNotExist_returnsFailedResult() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.empty());

        accountService.processMovement(movement(CREDIT, "50", ACCOUNT_ID)).test()
                .assertNoErrors()
                .assertValue(failedResult(CREDIT, "Account not found: " + ACCOUNT_ID));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void processMovement_whenNoAccountIds_returnsFailedResult(List<String> accountIds) {
        AccountMovementRequestedEvent event = new AccountMovementRequestedEvent(
                REQUEST_ID, ORIGIN, DEBIT, accountIds, BigDecimal.TEN);

        accountService.processMovement(event).test()
                .assertNoErrors()
                .assertValue(failedResult(DEBIT, "No accounts to apply the movement"));

        verifyNoInteractions(accountRepository);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-10"})
    void processMovement_whenAmountIsNotPositive_returnsFailedResult(BigDecimal amount) {
        AccountMovementRequestedEvent event = new AccountMovementRequestedEvent(
                REQUEST_ID, ORIGIN, CREDIT, List.of(ACCOUNT_ID), amount);

        accountService.processMovement(event).test()
                .assertNoErrors()
                .assertValue(failedResult(CREDIT, "Amount must be positive"));

        verifyNoInteractions(accountRepository);
    }

    @Test
    void processMovement_whenTypeIsUnknown_returnsFailedResult() {
        accountService.processMovement(movement("TRANSFER", "10", ACCOUNT_ID)).test()
                .assertNoErrors()
                .assertValue(failedResult("TRANSFER", "Unknown movement type: TRANSFER"));

        verifyNoInteractions(accountRepository);
    }

    @Test
    void processMovement_whenUnexpectedErrorHasNoMessage_returnsDefaultMessage() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Maybe.just(account(ACCOUNT_ID, "100")));
        when(accountRepository.save(any(Account.class))).thenReturn(Single.error(new IllegalStateException()));

        accountService.processMovement(movement(CREDIT, "50", ACCOUNT_ID)).test()
                .assertNoErrors()
                .assertValue(failedResult(CREDIT, "Unexpected error"));

        verifyNoInteractions(accountEventPublisher);
    }

    private CustomerResponse stubCustomer(CustomerType customerType) {
        CustomerResponse customer = new CustomerResponse(CUSTOMER_ID, customerType);
        when(customerClient.findById(CUSTOMER_ID)).thenReturn(Single.just(customer));
        when(accountRuleStrategyFactory.getStrategy(customerType)).thenReturn(accountRuleStrategy);
        return customer;
    }

    private void stubAccountCreation(AccountRequest request, CustomerResponse customer) {
        when(accountRuleStrategy.validate(customer, request)).thenReturn(Completable.complete());
        when(accountNumberGenerator.generate(request.accountType())).thenReturn(ACCOUNT_NUMBER);
        when(accountRepository.existsByAccountNumber(ACCOUNT_NUMBER)).thenReturn(Single.just(false));
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> {
            Account account = invocation.getArgument(0);
            account.setId(ACCOUNT_ID);
            return Single.just(account);
        });
        when(accountEventPublisher.publishAccountCreated(any(Account.class))).thenReturn(Completable.complete());
    }

    private void stubSaveReturnsArgument() {
        when(accountRepository.save(any(Account.class)))
                .thenAnswer(invocation -> Single.just(invocation.getArgument(0)));
    }

    private void stubBalanceUpdatedEvent() {
        when(accountEventPublisher.publishBalanceUpdated(any(Account.class))).thenReturn(Completable.complete());
    }

    private Account captureSavedAccount() {
        ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(captor.capture());
        return captor.getValue();
    }

    private static AccountRequest savingsRequest(String openingAmount) {
        return new AccountRequest(CUSTOMER_ID, AccountType.SAVINGS, null, null, null, new BigDecimal(openingAmount));
    }

    private static Account account(String id, String balance) {
        return Account.builder()
                .id(id)
                .customerId(CUSTOMER_ID)
                .accountType(AccountType.SAVINGS)
                .accountNumber(ACCOUNT_NUMBER)
                .balance(new BigDecimal(balance))
                .build();
    }

    private static Account vipSavingsAccount(String id, String balance) {
        Account account = account(id, balance);
        account.setMinimumDailyAverage(VIP_MINIMUM);
        return account;
    }

    private static CreditSnapshot snapshot(BigDecimal outstandingBalance, LocalDate dueDate) {
        return CreditSnapshot.builder()
                .creditId("credit-1")
                .customerId(CUSTOMER_ID)
                .outstandingBalance(outstandingBalance)
                .dueDate(dueDate)
                .build();
    }

    private static WebClientResponseException httpError(HttpStatus status) {
        return WebClientResponseException.create(
                status, status.getReasonPhrase(), new HttpHeaders(), new byte[0], null, null);
    }

    private static AccountMovementRequestedEvent movement(String type, String amount, String... accountIds) {
        return new AccountMovementRequestedEvent(
                REQUEST_ID, ORIGIN, type, List.of(accountIds), new BigDecimal(amount));
    }

    private static AccountMovementResultEvent successResult(String type, String accountId) {
        return new AccountMovementResultEvent(REQUEST_ID, ORIGIN, type, true, accountId, "Movement applied");
    }

    private static AccountMovementResultEvent failedResult(String type, String message) {
        return new AccountMovementResultEvent(REQUEST_ID, ORIGIN, type, false, null, message);
    }
}
