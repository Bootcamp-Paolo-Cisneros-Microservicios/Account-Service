package com.bootcamp.account_service.dto.response;

import com.bootcamp.account_service.model.CustomerType;

public record CustomerResponse(
        String id,
        CustomerType customerType
) {
}
