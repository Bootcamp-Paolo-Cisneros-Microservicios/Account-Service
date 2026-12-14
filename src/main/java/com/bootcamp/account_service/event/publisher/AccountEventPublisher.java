package com.bootcamp.account_service.event.publisher;

import com.bootcamp.account_service.config.KafkaTopicConfig;
import com.bootcamp.account_service.event.dto.AccountBalanceUpdatedEvent;
import com.bootcamp.account_service.event.dto.AccountCreatedEvent;
import com.bootcamp.account_service.event.dto.AccountMovementResultEvent;
import com.bootcamp.account_service.model.document.Account;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AccountEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public Completable publishAccountCreated(Account account) {
        AccountCreatedEvent event = new AccountCreatedEvent(
                account.getId(), account.getAccountNumber(), account.getCustomerId(), account.getAccountType(),
                account.getBalance()
        );
        return send(KafkaTopicConfig.ACCOUNT_CREATED_TOPIC, account.getId(), event);
    }

    public Completable publishBalanceUpdated(Account account) {
        AccountBalanceUpdatedEvent event = new AccountBalanceUpdatedEvent(account.getId(), account.getBalance());
        return send(KafkaTopicConfig.ACCOUNT_BALANCE_UPDATED_TOPIC, account.getId(), event);
    }

    public Completable publishMovementResult(AccountMovementResultEvent event) {
        return send(KafkaTopicConfig.ACCOUNT_MOVEMENT_RESULT_TOPIC, event.requestId(), event);
    }

    private Completable send(String topic, String key, Object event) {
        String eventName = event.getClass().getSimpleName();
        return Single.defer(() -> Single.fromCompletionStage(kafkaTemplate.send(topic, key, event)))
                .observeOn(Schedulers.io())
                .doOnSuccess(result -> log.info("Published {} to {} with key {}", eventName, topic, key))
                .doOnError(error -> log.error("Could not publish {} to {} with key {}", eventName, topic, key, error))
                .ignoreElement()
                .onErrorComplete();
    }

}
