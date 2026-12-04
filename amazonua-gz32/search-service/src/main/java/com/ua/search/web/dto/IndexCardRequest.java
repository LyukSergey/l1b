package com.ua.search.web.dto;

import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;

/**
 * Тіло внутрішнього запиту на (пере)індексацію картки (заняття 3/2).
 *
 * Його надсилає catalog-service, коли його cron обробляє запис outbox. Усі поля картки
 * потрібні, бо search-service своєї БД не має — він зберігає присланий знімок у свій індекс.
 */
public record IndexCardRequest(
        @NotBlank String id,
        @NotBlank String name,
        String description,
        String category,
        BigDecimal price,
        String imageUrl) {
}
