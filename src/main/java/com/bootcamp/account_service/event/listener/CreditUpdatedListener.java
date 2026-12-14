package com.bootcamp.account_service.event.listener;

import com.bootcamp.account_service.config.KafkaTopicConfig;
import com.bootcamp.account_service.event.dto.CreditUpdatedEvent;
import com.bootcamp.account_service.model.document.CreditSnapshot;
import com.bootcamp.account_service.repository.CreditSnapshotRepository;
import io.reactivex.rxjava3.core.Completable;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CreditUpdatedListener {

    private final CreditSnapshotRepository creditSnapshotRepository;

    @KafkaListener(topics = KafkaTopicConfig.CREDIT_UPDATED_TOPIC)
    public void onCreditUpdated(CreditUpdatedEvent event) {
        log.info("Received CreditUpdatedEvent for credit {} (deleted={})", event.creditId(), event.deleted());
        Completable operation = event.deleted()
                ? creditSnapshotRepository.deleteById(event.creditId())
                : creditSnapshotRepository.save(toSnapshot(event)).ignoreElement();
        operation.blockingAwait();
    }

    private CreditSnapshot toSnapshot(CreditUpdatedEvent event) {
        return CreditSnapshot.builder()
                .creditId(event.creditId())
                .customerId(event.customerId())
                .outstandingBalance(event.outstandingBalance())
                .dueDate(event.dueDate())
                .build();
    }
}
