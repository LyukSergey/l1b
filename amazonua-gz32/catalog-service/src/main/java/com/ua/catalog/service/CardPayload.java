package com.ua.catalog.service;

import com.ua.catalog.domain.Product;

import java.math.BigDecimal;

/**
 * Знімок картки товару, який пишемо в payload запису outbox (заняття 3/2).
 *
 * ШАР: service. Це саме ті поля, що потрібні search-service для картки. Записуємо знімок у
 * момент зміни — тож cron доправить у пошук саме той стан, що був на момент події (навіть якщо
 * товар згодом ще раз змінять — для цього буде окремий запис outbox).
 */
public record CardPayload(
        String id,
        String name,
        String description,
        String category,
        BigDecimal price,
        String imageUrl) {

    public static CardPayload from(Product p) {
        return new CardPayload(
                String.valueOf(p.getId()),
                p.getName(),
                p.getDescription(),
                p.getCategory(),
                p.getPrice(),
                p.getImageUrl());
    }
}
