package com.aegisai.backend.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.support.converter.JsonMessageConverter;
import org.springframework.kafka.support.converter.RecordMessageConverter;

/**
 * Kafka topic configuration.
 * Topics are auto-created on startup if they don't exist.
 * Partitions set for scalability; replication factor set to 1 for local dev.
 * Override KAFKA_REPLICATION_FACTOR env var in production.
 */
@Configuration
public class KafkaConfig {

    @Value("${aegis.kafka.topics.gateway-requests:aegis.gateway.requests}")
    private String gatewayRequestsTopic;

    @Value("${aegis.kafka.topics.security-violations:aegis.security.violations}")
    private String securityViolationsTopic;

    @Value("${aegis.kafka.topics.audit-events:aegis.audit.events}")
    private String auditEventsTopic;

    @Value("${aegis.kafka.topics.budget-alerts:aegis.budget.alerts}")
    private String budgetAlertsTopic;

    @Bean
    public NewTopic gatewayRequestsTopic() {
        return TopicBuilder.name(gatewayRequestsTopic)
                .partitions(6)
                .replicas(1)
                .compact()
                .build();
    }

    @Bean
    public NewTopic securityViolationsTopic() {
        return TopicBuilder.name(securityViolationsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic auditEventsTopic() {
        return TopicBuilder.name(auditEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic budgetAlertsTopic() {
        return TopicBuilder.name(budgetAlertsTopic)
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public RecordMessageConverter jsonMessageConverter() {
        return new JsonMessageConverter();
    }
}
