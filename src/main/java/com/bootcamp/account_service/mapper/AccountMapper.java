package com.bootcamp.account_service.mapper;

import com.bootcamp.account_service.dto.request.AccountRequest;
import com.bootcamp.account_service.dto.response.AccountResponse;
import com.bootcamp.account_service.dto.response.BalanceResponse;
import com.bootcamp.account_service.model.document.Account;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AccountMapper {
    Account toAccount(AccountRequest accountRequest);
    AccountResponse toAccountResponse(Account account);

    @Mapping(target = "accountId", source = "id")
    BalanceResponse toBalanceResponse(Account account);

    @Mapping(target = "customerId", ignore = true)
    @Mapping(target = "accountType", ignore = true)
    void updateAccount(@MappingTarget Account account, AccountRequest accountRequest);
}
