package com.bootcamp.account_service.event.publisher;

import com.bootcamp.account_service.config.KafkaTopicConfig;
import com.bootcamp.account_service.event.dto.AccountBalanceUpdatedEvent;
import com.bootcamp.account_service.event.dto.AccountCreatedEvent;
import com.bootcamp.account_service.event.dto.AccountMovementRequestedEvent;
import com.bootcamp.account_service.event.dto.AccountMovementResultEvent;
import com.bootcamp.account_service.model.document.Account;
import com.bootcamp.account_service.model.enums.AccountType;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountEventPublisherTest {

    private static final String ACCOUNT_ID = "account-1";
    private static final String ACCOUNT_NUMBER = "123-12345678-0-45";
    private static final String CUSTOMER_ID = "customer-1";
    private static final String REQUEST_ID = "request-1";

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    private AccountEventPublisher accountEventPublisher;

    @Test
    void publishAccountCreated_sendsAccountCreatedEventKeyedByAccountId() {
        String topic = KafkaTopicConfig.ACCOUNT_CREATED_TOPIC;
        AccountCreatedEvent expected = new AccountCreatedEvent(
                ACCOUNT_ID, ACCOUNT_NUMBER, CUSTOMER_ID, AccountType.SAVINGS, new BigDecimal("150"));
        when(kafkaTemplate.send(topic, ACCOUNT_ID, expected)).thenReturn(sent(topic, ACCOUNT_ID, expected));

        accountEventPublisher.publishAccountCreated(account()).test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete()
                .assertNoErrors();

        verify(kafkaTemplate).send(topic, ACCOUNT_ID, expected);
    }

    @Test
    void publishBalanceUpdated_sendsBalanceUpdatedEventKeyedByAccountId() {
        String topic = KafkaTopicConfig.ACCOUNT_BALANCE_UPDATED_TOPIC;
        AccountBalanceUpdatedEvent expected = new AccountBalanceUpdatedEvent(ACCOUNT_ID, new BigDecimal("150"));
        when(kafkaTemplate.send(topic, ACCOUNT_ID, expected)).thenReturn(sent(topic, ACCOUNT_ID, expected));

        accountEventPublisher.publishBalanceUpdated(account()).test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete()
                .assertNoErrors();

        verify(kafkaTemplate).send(topic, ACCOUNT_ID, expected);
    }

    @Test
    void publishMovementResult_sendsResultKeyedByRequestId() {
        String topic = KafkaTopicConfig.ACCOUNT_MOVEMENT_RESULT_TOPIC;
        AccountMovementResultEvent result = movementResult();
        when(kafkaTemplate.send(topic, REQUEST_ID, result)).thenReturn(sent(topic, REQUEST_ID, result));

        accountEventPublisher.publishMovementResult(result).test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete()
                .assertNoErrors();

        verify(kafkaTemplate).send(topic, REQUEST_ID, result);
    }

    @Test
    void publishAccountCreated_whenSendFails_completesWithoutError() {
        when(kafkaTemplate.send(eq(KafkaTopicConfig.ACCOUNT_CREATED_TOPIC), eq(ACCOUNT_ID), any()))
                .thenReturn(CompletableFuture.failedFuture(new TimeoutException("Topic not present in metadata")));

        accountEventPublisher.publishAccountCreated(account()).test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete()
                .assertNoErrors();
    }

    @Test
    void publishBalanceUpdated_whenSendFails_completesWithoutError() {
        when(kafkaTemplate.send(eq(KafkaTopicConfig.ACCOUNT_BALANCE_UPDATED_TOPIC), eq(ACCOUNT_ID), any()))
                .thenReturn(CompletableFuture.failedFuture(new TimeoutException("Topic not present in metadata")));

        accountEventPublisher.publishBalanceUpdated(account()).test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete()
                .assertNoErrors();
    }

    @Test
    void publishMovementResult_whenTemplateThrows_completesWithoutError() {
        AccountMovementResultEvent result = movementResult();
        when(kafkaTemplate.send(KafkaTopicConfig.ACCOUNT_MOVEMENT_RESULT_TOPIC, REQUEST_ID, result))
                .thenThrow(new IllegalStateException("Producer closed"));

        accountEventPublisher.publishMovementResult(result).test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete()
                .assertNoErrors();
    }

    @Test
    void publishAccountCreated_doesNotSendBeforeSubscription() {
        accountEventPublisher.publishAccountCreated(account());

        verifyNoInteractions(kafkaTemplate);
    }

    private static Account account() {
        return Account.builder()
                .id(ACCOUNT_ID)
                .accountNumber(ACCOUNT_NUMBER)
                .customerId(CUSTOMER_ID)
                .accountType(AccountType.SAVINGS)
                .balance(new BigDecimal("150"))
                .build();
    }

    private static AccountMovementResultEvent movementResult() {
        return new AccountMovementResultEvent(
                REQUEST_ID, "transaction-service", AccountMovementRequestedEvent.DEBIT, true, ACCOUNT_ID,
                "Movement applied");
    }

    private static CompletableFuture<SendResult<String, Object>> sent(String topic, String key, Object event) {
        return CompletableFuture.completedFuture(new SendResult<>(new ProducerRecord<>(topic, key, event), null));
    }
}
