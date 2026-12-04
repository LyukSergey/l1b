package com.ua.catalog.sync;

/**
 * Клієнт до search-service для доставки змін (заняття 3/2).
 *
 * ШАР: sync (абстракція). catalog-service не знає OpenSearch — він лише каже search-service
 * «переіндексуй цю картку» або «видали цю картку». Реалізація ходить по HTTP у внутрішні
 * ендпоінти search-service. Інтерфейс дозволяє підмінити клієнт у тестах (DIP).
 */
public interface SearchIndexClient {

    /** (Пере)індексувати картку: PUT /internal/index із JSON-знімком картки. */
    void index(String payloadJson);

    /** Зняти картку з індексу: DELETE /internal/index/{id}. */
    void delete(Long productId);
}
