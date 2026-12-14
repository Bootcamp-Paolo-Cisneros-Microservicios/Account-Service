package com.bootcamp.account_service.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {
    public static final String ACCOUNT_CREATED_TOPIC = "account-created";

    @Bean
    public NewTopic accountCreatedTopic() {
        return TopicBuilder.name(ACCOUNT_CREATED_TOPIC)
                .partitions(1)
                .replicas(1)
                .build();
    }

}
