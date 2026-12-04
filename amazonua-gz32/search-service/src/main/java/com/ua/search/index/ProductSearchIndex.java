package com.ua.search.index;

import java.util.List;

/**
 * Контракт пошукового індексу карток товарів (ПОРТ) — заняття 3/2.
 *
 * ШАР: index (абстракція). Сервіс/контролери залежать від цього інтерфейсу, а не від OpenSearch
 * напряму — DIP. Так рушій можна підмінити (реальний OpenSearch ↔ заглушка в тестах), не
 * змінюючи решту коду.
 */
public interface ProductSearchIndex {

    /** Додати/оновити картку товару в індексі (id документа = id товару). */
    void save(ProductCardDocument card);

    /** Видалити картку з індексу за id товару (товар видалено в catalog-service). */
    void deleteById(String id);

    /**
     * Повнотекстовий пошук карток за запитом; повертає картки у порядку спадання релевантності.
     * Порожній запит → порожній список.
     */
    List<ProductCardDocument> search(String query);
}
