package com.bootcamp.account_service.event.listener;

import com.bootcamp.account_service.config.KafkaTopicConfig;
import com.bootcamp.account_service.event.dto.AccountMovementRequestedEvent;
import com.bootcamp.account_service.event.publisher.AccountEventPublisher;
import com.bootcamp.account_service.service.interfaces.AccountService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AccountMovementListener {

    private final AccountService accountService;
    private final AccountEventPublisher accountEventPublisher;

    @KafkaListener(topics = KafkaTopicConfig.ACCOUNT_MOVEMENT_REQUESTED_TOPIC)
    public void onMovementRequested(AccountMovementRequestedEvent event) {
        log.info("Received AccountMovementRequestedEvent {} ({} of {} from {})",
                event.requestId(), event.type(), event.amount(), event.origin());
        accountService.processMovement(event)
                .flatMapCompletable(accountEventPublisher::publishMovementResult)
                .blockingAwait();
    }
}
