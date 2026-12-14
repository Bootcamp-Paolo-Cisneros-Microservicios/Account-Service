package com.bootcamp.account_service.model.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "credit_snapshots")
public class CreditSnapshot {

    @Id
    private String creditId;
    private String customerId;
    private BigDecimal outstandingBalance;
    private LocalDate dueDate;
}
