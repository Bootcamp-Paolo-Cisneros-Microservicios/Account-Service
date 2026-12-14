package com.bootcamp.account_service.event;

import com.bootcamp.account_service.config.KafkaTopicConfig;
import com.bootcamp.account_service.model.Account;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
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
                account.getId(), account.getAccountNumber(), account.getCustomerId(), account.getAccountType()
        );

        return Single.defer(() -> Single.fromCompletionStage(
                kafkaTemplate.send(KafkaTopicConfig.ACCOUNT_CREATED_TOPIC, account.getId(), event)))
                .doOnSuccess(result -> log.info("Published AccountCreatedEvent for account {}", account.getId()))
                .doOnError(error -> log.error("Could not publish AccountCreatedEvent: {}", error))
                .ignoreElement()
                .onErrorComplete();
    }

}
