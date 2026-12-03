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
 *  - шукає запитом {@code match_bool_prefix} по полях name + description (через bool/should):
 *    рушій сам токенізує текст, а ОСТАННІЙ термін трактує як префікс — тому знаходить і за
 *    неповним словом ("навуш" → "навушники"); ранжує результати за релевантністю ({@code _score});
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
            // match_bool_prefix: запит аналізується на терміни, а ОСТАННІЙ термін трактується
            // як ПРЕФІКС. Тому пошук спрацьовує й на неповному слові: "навуш" → "навушники",
            // "бездр нав" → "бездротові навушники". Шукаємо в обох полях через bool/should (АБО):
            // достатньо збігу в name АБО в description; _score все одно ранжує релевантніші вище.
            SearchResponse<ProductDocument> response = client.search(s -> s
                            .index(INDEX)
                            .query(q -> q.bool(b -> b
                                    .should(sh -> sh.matchBoolPrefix(m -> m.field("name").query(query)))
                                    .should(sh -> sh.matchBoolPrefix(m -> m.field("description").query(query))))),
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
