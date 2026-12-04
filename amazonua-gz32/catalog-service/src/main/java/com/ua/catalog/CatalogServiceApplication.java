package com.ua.catalog;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * catalog-service (заняття 3/2) — окремий мікросервіс каталогу.
 *
 * Володіє ДЖЕРЕЛОМ ПРАВДИ про товари: деталі товару — у PostgreSQL, коментарі — у MongoDB.
 * Кожну зміну деталей записує в таблицю {@code outbox} У ТІЙ САМІЙ ТРАНЗАКЦІЇ, а періодична
 * задача ({@code @Scheduled}) доправляє ці зміни в search-service (переіндексація картки).
 *
 * {@code @EnableScheduling} вмикає роботу cron-задачі (OutboxRelay) — без неї @Scheduled не діє.
 */
@SpringBootApplication
@EnableScheduling
public class CatalogServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CatalogServiceApplication.class, args);
    }
}
