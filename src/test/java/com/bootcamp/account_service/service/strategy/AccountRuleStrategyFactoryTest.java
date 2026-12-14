package com.bootcamp.account_service.service.strategy;

import com.bootcamp.account_service.config.AccountProperties;
import com.bootcamp.account_service.exception.custom.BusinessLogicException;
import com.bootcamp.account_service.model.enums.CustomerType;
import com.bootcamp.account_service.repository.AccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class AccountRuleStrategyFactoryTest {

    private static final AccountProperties PROPERTIES = new AccountProperties(
            20, new BigDecimal("10"), new BigDecimal("500"), Map.of(), Map.of(), Map.of());

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private CreditCardChecker creditCardChecker;

    private PersonalAccountStrategy personalStrategy;
    private AccountRuleStrategyFactory factory;

    @BeforeEach
    void setUp() {
        personalStrategy = new PersonalAccountStrategy(accountRepository, PROPERTIES);
        BusinessAccountStrategy businessStrategy = new BusinessAccountStrategy(PROPERTIES);
        factory = new AccountRuleStrategyFactory(List.of(
                personalStrategy,
                new PersonalVipAccountStrategy(personalStrategy, creditCardChecker, PROPERTIES),
                businessStrategy,
                new BusinessPymeAccountStrategy(businessStrategy, creditCardChecker)));
    }

    @ParameterizedTest
    @EnumSource(CustomerType.class)
    void getStrategy_returnsStrategyForCustomerType(CustomerType customerType) {
        assertThat(factory.getStrategy(customerType).customerType()).isEqualTo(customerType);
    }

    @Test
    void getStrategy_whenPersonal_returnsPersonalStrategyInstance() {
        assertThat(factory.getStrategy(CustomerType.PERSONAL)).isSameAs(personalStrategy);
    }

    @Test
    void getStrategy_whenNoStrategyMatches_throwsBusinessError() {
        AccountRuleStrategyFactory personalOnlyFactory = new AccountRuleStrategyFactory(List.of(personalStrategy));

        assertThatThrownBy(() -> personalOnlyFactory.getStrategy(CustomerType.BUSINESS))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessageContaining("BUSINESS");
    }
}
