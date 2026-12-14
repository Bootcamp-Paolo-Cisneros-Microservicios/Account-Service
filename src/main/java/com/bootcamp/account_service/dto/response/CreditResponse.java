package com.bootcamp.account_service.dto.response;

import com.bootcamp.account_service.model.enums.CreditType;

public record CreditResponse(String id, CreditType creditType) {
}
