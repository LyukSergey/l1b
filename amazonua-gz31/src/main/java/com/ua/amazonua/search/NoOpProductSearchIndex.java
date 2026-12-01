package com.ua.amazonua.search;

import com.ua.amazonua.domain.Product;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Заглушка {@link ProductSearchIndex} на випадок ВИМКНЕНОГО OpenSearch (заняття 3/1).
 *
 * ШАР: search. Активна лише коли {@code amazonua.opensearch.enabled=false} — тобто дзеркально
 * до {@code OpenSearchConfig}/{@code OpenSearchProductIndex}, що вмикаються при {@code true}
 * (за замовчуванням). Нічого не індексує й повертає порожній результат. Сенс — застосунок і
 * тести інших шарів працюють без запущеного OpenSearch, а сервіс/контролер лишаються
 * незмінними (DIP): просто інша реалізація того самого інтерфейсу.
 */
@Component
@ConditionalOnProperty(name = "amazonua.opensearch.enabled", havingValue = "false")
public class NoOpProductSearchIndex implements ProductSearchIndex {

    @Override
    public void index(Product product) {
        // OpenSearch вимкнено — нічого не робимо
    }

    @Override
    public void reindexAll(List<Product> products) {
        // OpenSearch вимкнено — нічого не робимо
    }

    @Override
    public List<Long> search(String query) {
        return List.of();   // без індексу шукати нічим
    }
}
