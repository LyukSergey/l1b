package com.ua.amazonua.search.opensearch;

import com.ua.amazonua.domain.Product;
import com.ua.amazonua.search.ProductSearchIndex;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.Refresh;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.opensearch.client.opensearch.core.search.Hit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * Реалізація {@link ProductSearchIndex} поверх OpenSearch (заняття 3/1).
 *
 * ШАР: search/opensearch. Адаптер: реалізує наш порт {@link ProductSearchIndex}, делегуючи
 * виклики офіційному клієнту {@link OpenSearchClient}. Завдяки цьому сервіс/контролер не знають
 * про OpenSearch — вони бачать лише інтерфейс (DIP).
 *
 * Створюється лише коли в контексті є біна {@link OpenSearchClient} (тобто OpenSearch увімкнено,
 * див. {@code OpenSearchConfig}). Інакше активна заглушка {@code NoOpProductSearchIndex}.
 *
 * Що робить:
 *  - індексує товар як {@link ProductDocument} (id документа = id товару);
 *  - шукає запитом {@code multi_match} по полях name + description — це повнотекстовий пошук
 *    рушія: він сам токенізує текст і ранжує результати за релевантністю (поле {@code _score});
 *  - повертає id товарів у порядку спадання релевантності.
 */
@Component
@ConditionalOnBean(OpenSearchClient.class)
public class OpenSearchProductIndex implements ProductSearchIndex {

    private static final Logger log = LoggerFactory.getLogger(OpenSearchProductIndex.class);

    /** Назва індексу (аналог «таблиці» в OpenSearch). */
    static final String INDEX = "products";

    private final OpenSearchClient client;

    public OpenSearchProductIndex(OpenSearchClient client) {
        this.client = client;
        ensureIndexExists();
    }

    /** Створити індекс, якщо його ще немає (mapping за замовчуванням — рушій визначить типи сам). */
    private void ensureIndexExists() {
        try {
            boolean exists = client.indices().exists(e -> e.index(INDEX)).value();
            if (!exists) {
                client.indices().create(c -> c.index(INDEX));
                log.info("Створено індекс OpenSearch '{}'", INDEX);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Не вдалося підготувати індекс OpenSearch", e);
        }
    }

    @Override
    public void index(Product product) {
        ProductDocument doc = ProductDocument.from(product);
        try {
            // refresh=True: документ одразу видимий для пошуку (навчально зручно; у проді —
            // обережно, це дорого, зазвичай спираються на періодичний refresh рушія).
            client.index(i -> i.index(INDEX).id(doc.id()).document(doc).refresh(Refresh.True));
        } catch (IOException e) {
            throw new UncheckedIOException("Не вдалося заіндексувати товар id=" + product.getId(), e);
        }
    }

    @Override
    public void reindexAll(List<Product> products) {
        products.forEach(this::index);
        log.info("Заіндексовано товарів у OpenSearch: {}", products.size());
    }

    @Override
    public List<Long> search(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        try {
            // multi_match: той самий запит шукаємо в кількох полях (name та description).
            // Рушій токенізує текст, знаходить збіги й ранжує за релевантністю (_score).
            SearchResponse<ProductDocument> response = client.search(s -> s
                            .index(INDEX)
                            .query(q -> q.multiMatch(m -> m
                                    .query(query)
                                    .fields("name", "description"))),
                    ProductDocument.class);

            return response.hits().hits().stream()
                    .map(Hit::source)
                    .filter(java.util.Objects::nonNull)
                    .map(doc -> Long.valueOf(doc.id()))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Помилка пошуку в OpenSearch за запитом: " + query, e);
        }
    }
}
