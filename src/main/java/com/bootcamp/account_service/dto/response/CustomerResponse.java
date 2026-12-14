package com.bootcamp.account_service.dto.response;

import com.bootcamp.account_service.model.enums.CustomerType;

public record CustomerResponse(
        String id,
        CustomerType customerType
) {
}
