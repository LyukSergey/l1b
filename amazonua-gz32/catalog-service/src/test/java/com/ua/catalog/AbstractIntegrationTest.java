package com.ua.catalog;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Базовий клас інтеграційних тестів catalog-service (заняття 3/2).
 *
 * SINGLETON-контейнери PostgreSQL + MongoDB — по одному на весь прогін (не на кожен клас),
 * щоб уникнути конфліктів портів із вимкненим Ryuk і пришвидшити тести.
 */
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7");

    static {
        POSTGRES.start();
        MONGO.start();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
        // cron-задачу у тестах не женемо автоматично — викликаємо relay() вручну, де треба
        registry.add("outbox.relay.delay-ms", () -> "3600000");
    }
}
