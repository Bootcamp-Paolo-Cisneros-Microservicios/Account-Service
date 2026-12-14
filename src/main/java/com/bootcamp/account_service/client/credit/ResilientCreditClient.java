package com.bootcamp.account_service.client.credit;

import com.bootcamp.account_service.dto.response.CreditResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import io.reactivex.rxjava3.core.Single;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@CircuitBreaker(name = "credit-service")
@TimeLimiter(name = "credit-service")
public class ResilientCreditClient {

    private final CreditClient creditClient;

    public Single<List<CreditResponse>> findByCustomerId(String customerId) {
        return creditClient.findByCustomerId(customerId);
    }


}
