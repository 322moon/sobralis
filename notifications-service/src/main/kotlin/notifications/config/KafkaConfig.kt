package com.example.notifications.config

import org.apache.kafka.clients.admin.NewTopic
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder

@Configuration
class KafkaConfig {
    @Bean fun decisionTopic(): NewTopic =
        TopicBuilder
            .name("application-decisions.v1")
            .partitions(3)
            .replicas(1)
            .config("retention.ms", "604800000")
            .build()

    @Bean fun deadLetterTopic(): NewTopic =
        TopicBuilder
            .name("application-decisions.v1.DLT")
            .partitions(3)
            .replicas(1)
            .config("retention.ms", "2592000000")
            .build()
}
