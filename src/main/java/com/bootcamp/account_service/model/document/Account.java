package com.bootcamp.account_service.model.document;

import com.bootcamp.account_service.model.enums.AccountType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "accounts")
public class Account {

    @Id
    private String id;
    private String customerId;
    private AccountType accountType;
    private String accountNumber;
    private BigDecimal balance;
    private BigDecimal maintenanceFee;
    private Integer monthlyMovementLimit;
    private Integer movementDay;
    private List<String> holders;
    private List<String> authorizedSigners;
    private BigDecimal minimumDailyAverage;
    private Integer freeTransactionLimit;
    private BigDecimal transactionFee;
}
