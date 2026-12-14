package com.bootcamp.account_service.dto.response;

import com.bootcamp.account_service.model.CreditType;

public record CreditResponse(String id, CreditType creditType) {
}
