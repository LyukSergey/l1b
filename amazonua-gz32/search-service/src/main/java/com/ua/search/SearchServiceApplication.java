package com.ua.search;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * search-service (заняття 3/2) — окремий мікросервіс пошуку карток товарів.
 *
 * Працює ЛИШЕ з OpenSearch. Віддає швидкий повнотекстовий пошук (GET /api/search), а дані в
 * свій індекс отримує від catalog-service через внутрішні ендпоінти (/internal/index).
 * Своєї реляційної БД не має — це свідомий поділ відповідальностей між сервісами.
 */
@SpringBootApplication
public class SearchServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(SearchServiceApplication.class, args);
    }
}
