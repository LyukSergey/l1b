package com.ua.search.index;

import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.Refresh;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.opensearch.client.opensearch.core.search.Hit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Objects;

/**
 * Реалізація {@link ProductSearchIndex} поверх OpenSearch (заняття 3/2).
 *
 * ШАР: index. Адаптер делегує офіційному клієнту {@link OpenSearchClient}:
 *  - {@link #save} індексує картку (id документа = id товару), {@code refresh=True} — одразу видима;
 *  - {@link #deleteById} знімає картку з індексу (товар видалено в catalog-service);
 *  - {@link #search} шукає {@code match_bool_prefix} по name+description (останнє слово — префікс,
 *    тож знаходить і за неповним словом), через bool/should (збіг у будь-якому полі), ранжує за _score.
 */
@Component
public class OpenSearchProductIndex implements ProductSearchIndex {

    private static final Logger log = LoggerFactory.getLogger(OpenSearchProductIndex.class);

    /** Назва індексу карток (аналог «таблиці» в OpenSearch). */
    static final String INDEX = "product_cards";

    private final OpenSearchClient client;

    public OpenSearchProductIndex(OpenSearchClient client) {
        this.client = client;
        ensureIndexExists();
    }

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
    public void save(ProductCardDocument card) {
        try {
            client.index(i -> i.index(INDEX).id(card.id()).document(card).refresh(Refresh.True));
        } catch (IOException e) {
            throw new UncheckedIOException("Не вдалося заіндексувати картку id=" + card.id(), e);
        }
    }

    @Override
    public void deleteById(String id) {
        try {
            client.delete(d -> d.index(INDEX).id(id).refresh(Refresh.True));
        } catch (IOException e) {
            throw new UncheckedIOException("Не вдалося видалити картку id=" + id, e);
        }
    }

    @Override
    public List<ProductCardDocument> search(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        try {
            SearchResponse<ProductCardDocument> response = client.search(s -> s
                            .index(INDEX)
                            .query(q -> q.bool(b -> b
                                    .should(sh -> sh.matchBoolPrefix(m -> m.field("name").query(query)))
                                    .should(sh -> sh.matchBoolPrefix(m -> m.field("description").query(query))))),
                    ProductCardDocument.class);
            return response.hits().hits().stream()
                    .map(Hit::source)
                    .filter(Objects::nonNull)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Помилка пошуку в OpenSearch за запитом: " + query, e);
        }
    }
}
