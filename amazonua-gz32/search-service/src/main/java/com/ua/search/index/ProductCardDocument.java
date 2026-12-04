package com.ua.search.index;

import java.math.BigDecimal;

/**
 * Документ картки товару в індексі OpenSearch (заняття 3/2).
 *
 * ШАР: index. Це НЕ сутність БД — search-service своєї реляційної БД не має. Тут лише те, що
 * потрібно для пошуку (name, description — для match) і для показу картки (price, imageUrl,
 * category). Документ надсилає catalog-service через /internal/index; id документа = id товару.
 */
public record ProductCardDocument(
        String id,
        String name,
        String description,
        String category,
        BigDecimal price,
        String imageUrl) {
}
