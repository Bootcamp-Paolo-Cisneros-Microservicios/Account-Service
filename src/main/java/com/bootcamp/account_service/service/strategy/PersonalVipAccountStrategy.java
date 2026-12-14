package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.exception.BusinessLogicException;
import com.bootcamp.account_service.model.Account;
import com.bootcamp.account_service.model.AccountType;
import com.bootcamp.account_service.model.CustomerType;
import io.reactivex.rxjava3.core.Completable;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Objects;

@Component
@AllArgsConstructor
public class PersonalVipAccountStrategy implements  AccountRuleStrategy {

    private final PersonalAccountStrategy  personalAccountStrategy;
    private final CreditCardChecker creditCardChecker;
    private final AccountProperties accountProperties;

    @Override
    public CustomerType customerType() {
        return CustomerType.VIP;
    }

    @Override
    public Completable validate(CustomerResponse customerResponse, AccountRequest accountRequest) {
        Completable personalRules = personalAccountStrategy.validate(customerResponse, accountRequest);
        if (accountRequest.accountType() != AccountType.SAVINGS) {
            return personalRules;
        }
        return personalRules
                .andThen(validateMinimumBalance(accountRequest))
                .andThen(creditCardChecker.requireCreditCard(customerResponse.id()));
    }

    @Override
    public void applyConditions(Account account) {
        personalAccountStrategy.applyConditions(account);
        if (account.getAccountType() == AccountType.SAVINGS) {
            account.setMinimumDailyAverage(accountProperties.vipMinimumDailyAverage());
        }
    }

    private Completable validateMinimumBalance(AccountRequest accountRequest) {
        BigDecimal openingAmount = Objects.requireNonNullElse(accountRequest.openingAmount(), BigDecimal.ZERO);
        return openingAmount.compareTo(accountProperties.vipMinimumDailyAverage()) < 0
                ? Completable.error(new BusinessLogicException(
                        "VIP savings accounts require an amount of at least" + accountProperties.vipMinimumDailyAverage()))
                : Completable.complete();
    }

}
