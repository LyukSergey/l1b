package com.ua.amazonua.search.opensearch;

import com.ua.amazonua.domain.Product;

import java.math.BigDecimal;

/**
 * Документ товару для індексу OpenSearch (заняття 3/1).
 *
 * ШАР: search/opensearch. Це НЕ доменна сутність і не JPA/DTO — а саме той набір полів, що
 * ми зберігаємо в пошуковому індексі. У нього кладемо лише потрібне для пошуку й картки:
 * текст для match (name, description) + поля картки (price, imageUrl, category).
 *
 * OpenSearch зберігає документи як JSON; клієнт серіалізує/десеріалізує цей record автоматично.
 * id — рядок (ідентифікатор документа в індексі збігається з id товару з Postgres).
 */
public record ProductDocument(
        String id,
        String name,
        String description,
        String category,
        BigDecimal price,
        String imageUrl) {

    /** Побудувати документ із доменного товару (id товару стає id документа). */
    public static ProductDocument from(Product product) {
        return new ProductDocument(
                String.valueOf(product.getId()),
                product.getName(),
                product.getDescription(),
                product.getCategory(),
                product.getPrice(),
                product.getImageUrl());
    }
}
