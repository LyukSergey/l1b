package com.ua.amazonua.config;

import com.ua.amazonua.domain.Product;
import com.ua.amazonua.repository.ProductRepository;
import com.ua.amazonua.search.ProductSearchIndex;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Первинне заповнення пошукового індексу OpenSearch при старті застосунку (заняття 3/1).
 *
 * ШАР: config. OpenSearch — ОКРЕМЕ сховище, тож товари з PostgreSQL треба в нього спершу
 * заіндексувати, інакше пошук нічого не знайде. Цей {@link ApplicationRunner} при старті бере
 * всі товари з БД і перебудовує індекс. Нові/змінені товари індексуються одразу при
 * створенні/оновленні (у сервісі), тож цей прохід — для наявних (seed) товарів.
 *
 * Якщо OpenSearch вимкнено, активною буде заглушка {@code NoOpProductSearchIndex}, і
 * {@code reindexAll} просто нічого не зробить — застосунок стартує як завжди.
 */
@Component
public class OpenSearchIndexRunner implements ApplicationRunner {

    private final ProductRepository repository;
    private final ProductSearchIndex searchIndex;

    public OpenSearchIndexRunner(ProductRepository repository, ProductSearchIndex searchIndex) {
        this.repository = repository;
        this.searchIndex = searchIndex;
    }

    @Override
    @Transactional(readOnly = true)
    public void run(ApplicationArguments args) {
        searchIndex.reindexAll(repository.findAll());
    }
}
