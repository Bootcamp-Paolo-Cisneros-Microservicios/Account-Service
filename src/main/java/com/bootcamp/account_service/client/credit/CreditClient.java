package com.bootcamp.account_service.client.credit;

import com.bootcamp.account_service.dto.response.CreditResponse;
import io.reactivex.rxjava3.core.Single;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.List;

@HttpExchange("/credits")
public interface CreditClient {

    @GetExchange("/customer/{customerId}")
    Single<List<CreditResponse>> findByCustomerId(@PathVariable String customerId);
}
