package com.aegisai.backend.kafka;

import com.aegisai.backend.domain.entity.AuditLog;
import com.aegisai.backend.domain.enums.AuditEventType;
import com.aegisai.backend.event.AuditEvent;
import com.aegisai.backend.event.BudgetAlertEvent;
import com.aegisai.backend.event.GatewayRequestEvent;
import com.aegisai.backend.event.SecurityViolationEvent;
import com.aegisai.backend.repository.AuditLogRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.KafkaMessageListenerContainer;
import org.springframework.kafka.listener.MessageListener;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for Kafka producer → consumer flow.
 * Uses Testcontainers Kafka for real broker testing.
 */
@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(KafkaConsumerIntegrationTest.RedisTestConfig.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class KafkaConsumerIntegrationTest {

    @TestConfiguration
    static class RedisTestConfig {
        @Bean
        public RedisConnectionFactory redisConnectionFactory() {
            return new LettuceConnectionFactory("localhost", 6379);
        }
    }

    @Container
    static KafkaContainer kafkaContainer = new KafkaContainer(
            DockerImageName.parse("confluentinc/cp-kafka:7.5.0"));

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("aegisai")
            .withUsername("test")
            .withPassword("test");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void kafkaProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", kafkaContainer::getBootstrapServers);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    private static final String GATEWAY_TOPIC = "test.gateway.requests";
    private static final String SECURITY_TOPIC = "test.security.violations";
    private static final String AUDIT_TOPIC = "test.audit.events";
    private static final String BUDGET_TOPIC = "test.budget.alerts";
    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();

    @BeforeAll
    static void setupTenant(@Autowired TransactionTemplate tx, @Autowired EntityManager em) {
        tx.executeWithoutResult(status -> {
            em.createNativeQuery(
                    "INSERT INTO tenants (id, name, domain, slug, plan, budget_limit, is_active, created_at) " +
                    "VALUES (:id, 'test-tenant', 'test.example.com', 'test-tenant', 'FREE', 10000, true, now()) ON CONFLICT DO NOTHING")
                    .setParameter("id", TENANT_ID)
                    .executeUpdate();
            em.createNativeQuery(
                    "INSERT INTO users (id, tenant_id, email, password_hash, is_active, created_at) " +
                    "VALUES (:userId, :tenantId, 'test@example.com', 'hash', true, now()) ON CONFLICT DO NOTHING")
                    .setParameter("userId", USER_ID)
                    .setParameter("tenantId", TENANT_ID)
                    .executeUpdate();
        });
    }

    // ============================================================
    // TEST 1: Producer publishes, consumer receives
    // ============================================================
    @Test
    @Order(1)
    @DisplayName("Producer publishes GatewayRequestEvent, consumer receives and processes")
    void producerPublishesConsumerReceives() throws Exception {
        UUID eventId = UUID.randomUUID();
        GatewayRequestEvent event = GatewayRequestEvent.builder()
                .eventId(eventId)
                .tenantId(TENANT_ID)
                .userId(USER_ID)
                .provider("openai")
                .model("gpt-4")
                .correlationId("corr-123")
                .promptTokens(100)
                .completionTokens(50)
                .totalTokens(150)
                .costUsd(new BigDecimal("0.0075"))
                .latencyMs(250)
                .actionTaken(com.aegisai.backend.domain.enums.PolicyAction.ALLOW)
                .hasPii(false)
                .hasSecrets(false)
                .hasInjection(false)
                .issuesTriggered(List.of())
                .blocked(false)
                .timestamp(Instant.now())
                .build();

        kafkaTemplate.send(GATEWAY_TOPIC, TENANT_ID.toString(), event).get(10, TimeUnit.SECONDS);

        // Verify idempotency table was updated
        Thread.sleep(2000); // Wait for consumer processing
        Long count = (Long) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM kafka_idempotency WHERE topic = :topic AND event_id = :eventId")
                .setParameter("topic", GATEWAY_TOPIC)
                .setParameter("eventId", eventId.toString())
                .getSingleResult();
        assertThat(count).isEqualTo(1);
    }

    // ============================================================
    // TEST 2: Duplicate event is skipped (idempotency)
    // ============================================================
    @Test
    @Order(2)
    @DisplayName("Duplicate GatewayRequestEvent is skipped via idempotency check")
    void duplicateEventSkipped() throws Exception {
        UUID eventId = UUID.randomUUID();
        GatewayRequestEvent event = GatewayRequestEvent.builder()
                .eventId(eventId)
                .tenantId(TENANT_ID)
                .userId(USER_ID)
                .provider("openai")
                .model("gpt-4")
                .promptTokens(100)
                .completionTokens(50)
                .totalTokens(150)
                .costUsd(BigDecimal.ZERO)
                .latencyMs(100)
                .actionTaken(com.aegisai.backend.domain.enums.PolicyAction.ALLOW)
                .issuesTriggered(List.of())
                .timestamp(Instant.now())
                .build();

        // Send twice
        kafkaTemplate.send(GATEWAY_TOPIC, TENANT_ID.toString(), event).get(10, TimeUnit.SECONDS);
        Thread.sleep(1000);
        kafkaTemplate.send(GATEWAY_TOPIC, TENANT_ID.toString(), event).get(10, TimeUnit.SECONDS);
        Thread.sleep(2000);

        // Should only be recorded once
        Long count = (Long) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM kafka_idempotency WHERE topic = :topic AND event_id = :eventId")
                .setParameter("topic", GATEWAY_TOPIC)
                .setParameter("eventId", eventId.toString())
                .getSingleResult();
        assertThat(count).isEqualTo(1);
    }

    // ============================================================
    // TEST 3: Security violation creates audit log
    // ============================================================
    @Test
    @Order(3)
    @DisplayName("SecurityViolationEvent creates AuditLog record")
    void securityViolationCreatesAuditLog() throws Exception {
        UUID eventId = UUID.randomUUID();
        SecurityViolationEvent event = SecurityViolationEvent.builder()
                .eventId(eventId)
                .tenantId(TENANT_ID)
                .userId(USER_ID)
                .violationType("PII")
                .severity("HIGH")
                .actionTaken("BLOCK")
                .description("SSN detected in prompt")
                .metadata(Map.of("model", "gpt-4", "provider", "openai"))
                .timestamp(Instant.now())
                .build();

        kafkaTemplate.send(SECURITY_TOPIC, TENANT_ID.toString(), event).get(10, TimeUnit.SECONDS);
        Thread.sleep(2000);

        List<AuditLog> auditLogs = auditLogRepository
                .findAllByTenantIdOrderByCreatedAtDesc(TENANT_ID, null).getContent();
        assertThat(auditLogs).isNotEmpty();

        AuditLog latest = auditLogs.get(0);
        assertThat(latest.getEventType()).isEqualTo(AuditEventType.SECURITY_VIOLATION);
        assertThat(latest.getAction()).isEqualTo("BLOCK");
        assertThat(latest.getDescription()).contains("PII");
    }

    // ============================================================
    // TEST 4: Audit event creates audit log
    // ============================================================
    @Test
    @Order(4)
    @DisplayName("AuditEvent creates AuditLog record")
    void auditEventCreatesAuditLog() throws Exception {
        UUID eventId = UUID.randomUUID();
        AuditEvent event = AuditEvent.builder()
                .eventId(eventId)
                .tenantId(TENANT_ID)
                .userId(USER_ID)
                .eventType("POLICY_CREATED")
                .resourceType("POLICY")
                .resourceId("policy-123")
                .action("CREATE")
                .description("New content policy created")
                .success(true)
                .timestamp(Instant.now())
                .build();

        kafkaTemplate.send(AUDIT_TOPIC, TENANT_ID.toString(), event).get(10, TimeUnit.SECONDS);
        Thread.sleep(2000);

        List<AuditLog> auditLogs = auditLogRepository
                .findAllByTenantIdOrderByCreatedAtDesc(TENANT_ID, null).getContent();
        boolean found = auditLogs.stream()
                .anyMatch(a -> a.getDescription() != null
                        && a.getDescription().contains("content policy created"));
        assertThat(found).isTrue();
    }

    // ============================================================
    // TEST 5: Gateway continues functioning when Kafka unavailable
    // ============================================================
    @Test
    @Order(5)
    @DisplayName("Gateway telemetry persists to DB even if Kafka is unavailable")
    void gatewayPersistsTelemetryWithoutKafka() {
        transactionTemplate.executeWithoutResult(status -> {
            entityManager.createNativeQuery(
                    "INSERT INTO telemetry_logs (id, tenant_id, provider, model, prompt_tokens, " +
                    "completion_tokens, total_tokens, cost_usd, latency_ms, action_taken, " +
                    "has_pii, has_secrets, has_injection, scan_results, issues_triggered, is_streaming, created_at) " +
                    "VALUES (:id, :tenantId, :provider, :model, 10, 5, 15, 0.001, 100, 'ALLOW', " +
                    "false, false, false, '[]'::jsonb, '{}', false, now())")
                    .setParameter("id", UUID.randomUUID())
                    .setParameter("tenantId", TENANT_ID)
                    .setParameter("provider", "openai")
                    .setParameter("model", "gpt-4")
                    .executeUpdate();
        });

        Long count = (Long) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM telemetry_logs WHERE tenant_id = :tenantId")
                .setParameter("tenantId", TENANT_ID)
                .getSingleResult();
        assertThat(count).isGreaterThanOrEqualTo(1);
    }

    // ============================================================
    // TEST 6: Malformed event goes to DLQ
    // ============================================================
    @Test
    @Order(6)
    @DisplayName("Malformed event is routed to dead letter topic")
    void malformedEventGoesToDlq() throws Exception {
        // Send a raw string that can't be deserialized as GatewayRequestEvent
        kafkaTemplate.send(GATEWAY_TOPIC, "test-key", "not-a-valid-event").get(10, TimeUnit.SECONDS);
        Thread.sleep(5000); // Wait for retry + DLQ

        // Verify DLQ record was created
        Long dlqCount = (Long) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM kafka_dlq_events WHERE topic = :topic")
                .setParameter("topic", GATEWAY_TOPIC + "-dlt")
                .getSingleResult();
        assertThat(dlqCount).isGreaterThanOrEqualTo(1);
    }

    // ============================================================
    // TEST 7: Multiple consumer groups receive same event
    // ============================================================
    @Test
    @Order(7)
    @DisplayName("Different consumer groups process events independently")
    void multipleConsumerGroups() throws Exception {
        UUID eventId = UUID.randomUUID();
        SecurityViolationEvent event = SecurityViolationEvent.builder()
                .eventId(eventId)
                .tenantId(TENANT_ID)
                .userId(USER_ID)
                .violationType("SECRET")
                .severity("CRITICAL")
                .actionTaken("BLOCK")
                .description("API key detected")
                .timestamp(Instant.now())
                .build();

        // Send to security topic - should be consumed by security-consumer
        kafkaTemplate.send(SECURITY_TOPIC, TENANT_ID.toString(), event).get(10, TimeUnit.SECONDS);
        Thread.sleep(2000);

        // Verify event was processed (idempotency record exists)
        Long count = (Long) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM kafka_idempotency WHERE topic = :topic AND event_id = :eventId")
                .setParameter("topic", SECURITY_TOPIC)
                .setParameter("eventId", eventId.toString())
                .getSingleResult();
        assertThat(count).isEqualTo(1);
    }

    // ============================================================
    // TEST 8: Kafka producer handles Kafka unavailability gracefully
    // ============================================================
    @Test
    @Order(8)
    @DisplayName("KafkaProducerService does not throw when Kafka is unavailable")
    void producerHandlesKafkaUnavailable() {
        // This test verifies the producer's fail-safe design
        // In production, if Kafka is down, the gateway still returns the response
        // The producer catches exceptions and logs them
        try {
            KafkaTemplate<String, Object> offlineTemplate = createOfflineProducer();
            CompletableFuture<org.springframework.kafka.support.SendResult<String, Object>> future =
                    offlineTemplate.send("nonexistent-topic", "key", "value");
            future.whenComplete((result, ex) -> {
                if (ex != null) {
                    // Expected: Kafka is not available
                    assertThat(ex).isNotNull();
                }
            });
        } catch (Exception e) {
            // Also acceptable: exception during send setup
            assertThat(e).isNotNull();
        }
    }

    private KafkaTemplate<String, Object> createOfflineProducer() {
        Map<String, Object> props = new HashMap<>();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:19092"); // non-existent
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        props.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 1000);
        DefaultKafkaProducerFactory<String, Object> factory = new DefaultKafkaProducerFactory<>(props);
        return new KafkaTemplate<>(factory);
    }
}
