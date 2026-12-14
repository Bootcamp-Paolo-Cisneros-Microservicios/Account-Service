package com.bootcamp.account_service.event.listener;

import com.bootcamp.account_service.config.KafkaTopicConfig;
import com.bootcamp.account_service.event.dto.AccountMovementRequestedEvent;
import com.bootcamp.account_service.event.dto.AccountMovementResultEvent;
import com.bootcamp.account_service.event.publisher.AccountEventPublisher;
import com.bootcamp.account_service.service.interfaces.AccountService;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountMovementListenerTest {

    private static final String REQUEST_ID = "request-1";
    private static final String ORIGIN = "transaction-service";
    private static final AccountMovementRequestedEvent EVENT = new AccountMovementRequestedEvent(
            REQUEST_ID, ORIGIN, AccountMovementRequestedEvent.DEBIT, List.of("account-1"), new BigDecimal("100"));

    @Mock
    private AccountService accountService;
    @Mock
    private AccountEventPublisher accountEventPublisher;
    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    private AccountMovementListener listener;

    @Test
    void onMovementRequested_processesMovementAndPublishesResult() {
        AccountMovementResultEvent result = new AccountMovementResultEvent(
                REQUEST_ID, ORIGIN, AccountMovementRequestedEvent.DEBIT, true, "account-1", "Movement applied");
        when(accountService.processMovement(EVENT)).thenReturn(Single.just(result));
        when(accountEventPublisher.publishMovementResult(result)).thenReturn(Completable.complete());

        listener.onMovementRequested(EVENT);

        verify(accountService).processMovement(EVENT);
        verify(accountEventPublisher).publishMovementResult(result);
    }

    @Test
    void onMovementRequested_whenMovementFails_publishesFailedResultWithoutThrowing() {
        AccountMovementResultEvent failed = new AccountMovementResultEvent(
                REQUEST_ID, ORIGIN, AccountMovementRequestedEvent.DEBIT, false, null, "Insufficient balance");
        when(accountService.processMovement(EVENT)).thenReturn(Single.just(failed));
        when(accountEventPublisher.publishMovementResult(failed)).thenReturn(Completable.complete());

        assertDoesNotThrow(() -> listener.onMovementRequested(EVENT));

        verify(accountEventPublisher).publishMovementResult(failed);
    }

    @Test
    void onMovementRequested_whenResultCannotBePublished_doesNotThrow() {
        AccountMovementResultEvent result = new AccountMovementResultEvent(
                REQUEST_ID, ORIGIN, AccountMovementRequestedEvent.DEBIT, true, "account-1", "Movement applied");
        when(accountService.processMovement(EVENT)).thenReturn(Single.just(result));
        when(kafkaTemplate.send(eq(KafkaTopicConfig.ACCOUNT_MOVEMENT_RESULT_TOPIC), eq(REQUEST_ID), any()))
                .thenReturn(CompletableFuture.failedFuture(new TimeoutException("Topic not present in metadata")));
        AccountMovementListener listenerWithRealPublisher =
                new AccountMovementListener(accountService, new AccountEventPublisher(kafkaTemplate));

        assertDoesNotThrow(() -> listenerWithRealPublisher.onMovementRequested(EVENT));

        verify(kafkaTemplate).send(KafkaTopicConfig.ACCOUNT_MOVEMENT_RESULT_TOPIC, REQUEST_ID, result);
    }
}
