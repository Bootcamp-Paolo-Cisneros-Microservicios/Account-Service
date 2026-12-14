package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.CustomerResponse;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.CustomerType;
import com.bootcamp.account_service.service.interfaces.AccountRuleStrategy;
import io.reactivex.rxjava3.core.Completable;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@AllArgsConstructor
public class BusinessPymeAccountStrategy  implements AccountRuleStrategy {

    private final BusinessAccountStrategy businessAccountStrategy;
    private final CreditCardChecker creditCardChecker;

    @Override
    public CustomerType customerType() {
        return CustomerType.PYME;
    }

    @Override
    public Completable validate(CustomerResponse customerResponse, AccountRequest accountRequest) {
        return businessAccountStrategy.validate(customerResponse, accountRequest)
                .andThen(creditCardChecker.requireCreditCard(customerResponse.id()));
    }

    @Override
    public Completable validateUpdate(Account account, AccountRequest accountRequest) {
        return businessAccountStrategy.validateUpdate(account, accountRequest);
    }

    @Override
    public void applyConditions(Account account) {
        businessAccountStrategy.applyConditions(account);
        account.setMaintenanceFee(BigDecimal.ZERO);
    }
}
