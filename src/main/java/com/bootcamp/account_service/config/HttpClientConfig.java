package com.bootcamp.account_service.config;

import com.bootcamp.account_service.client.credit.CreditClient;
import com.bootcamp.account_service.client.customer.CustomerClient;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.service.registry.HttpServiceGroup;
import org.springframework.web.service.registry.ImportHttpServices;

@Configuration
@ImportHttpServices(
        group = "customer-service",
        types = CustomerClient.class,
        clientType = HttpServiceGroup.ClientType.WEB_CLIENT)
@ImportHttpServices(
        group = "credit-service",
        types = CreditClient.class,
        clientType = HttpServiceGroup.ClientType.WEB_CLIENT
)
public class HttpClientConfig {
}
