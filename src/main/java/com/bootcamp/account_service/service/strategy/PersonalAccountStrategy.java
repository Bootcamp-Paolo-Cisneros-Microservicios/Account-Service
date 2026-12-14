package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.AccountType;
import com.bootcamp.account_service.model.enums.CustomerType;
import com.bootcamp.account_service.repository.AccountRepository;
import com.bootcamp.account_service.service.interfaces.AccountRuleStrategy;
import io.reactivex.rxjava3.core.Completable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class PersonalAccountStrategy implements AccountRuleStrategy {

    private final AccountRepository accountRepository;
    private final AccountProperties accountProperties;

    @Override
    public CustomerType customerType() {
        return CustomerType.PERSONAL;
    }

    @Override
    public Completable validate(CustomerResponse customerResponse, AccountRequest accountRequest) {
        if (accountRequest.accountType() == AccountType.FIXED_TERM) {
            return validateMovementDay(accountRequest.accountType(), accountRequest.movementDay());
        }
        return accountRepository
                .existsByCustomerIdAndAccountType(accountRequest.customerId(), accountRequest.accountType())
                .flatMapCompletable(
                        exists -> exists ? Completable.error(
                                new BusinessLogicException("Personal customer already has a "
                                        + accountRequest.accountType() + " account"))
                                : Completable.complete());
    }

    @Override
    public void applyConditions(Account account) {
     switch (account.getAccountType()) {
         case SAVINGS -> {
             account.setMaintenanceFee(BigDecimal.ZERO);
             account.setMonthlyMovementLimit(accountProperties.savingsMonthlyMovementLimit());
         }
         case CHECKING -> account.setMaintenanceFee(accountProperties.checkingMaintenanceFee());
         case FIXED_TERM -> account.setMaintenanceFee(BigDecimal.ZERO);
     }
     account.setHolders(null);
     account.setAuthorizedSigners(null);
    }

    @Override
    public Completable validateUpdate(Account account, AccountRequest accountRequest) {
        return validateMovementDay(account.getAccountType(), accountRequest.movementDay());
    }

    private Completable validateMovementDay(AccountType accountType, Integer movementDay) {
        return accountType == AccountType.FIXED_TERM && movementDay == null
                ? Completable.error(new BusinessLogicException("Fixed term accounts require a movement day"))
                : Completable.complete();
    }
}
