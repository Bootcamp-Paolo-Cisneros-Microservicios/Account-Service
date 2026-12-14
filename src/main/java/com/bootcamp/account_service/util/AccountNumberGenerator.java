package com.bootcamp.account_service.util;

import com.bootcamp.account_service.model.enums.AccountType;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Component
public class AccountNumberGenerator {

    private static final String CURRENCY_SOLES = "0";

    public String generate(AccountType accountType) {
        int numberLength = accountType == AccountType.CHECKING ? 7 : 8;
        return String.join("-",
                randomDigits(3),
                randomDigits(numberLength),
                CURRENCY_SOLES,
                randomDigits(2));
    }

    private String randomDigits(int length) {
        return ThreadLocalRandom.current()
                .ints(length, 0, 10)
                .mapToObj(String::valueOf)
                .collect(Collectors.joining());
    }
}
