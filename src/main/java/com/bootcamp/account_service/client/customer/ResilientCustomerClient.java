package com.bootcamp.account_service.client.customer;

import com.bootcamp.account_service.dto.response.CustomerResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import io.reactivex.rxjava3.core.Single;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ResilientCustomerClient {
    private final CustomerClient customerClient;

    @CircuitBreaker(name = "customer-service")
    @TimeLimiter(name = "customer-service")
    public Single<CustomerResponse> findById(String id) {
        return customerClient.findById(id);
    }

}
