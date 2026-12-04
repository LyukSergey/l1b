package com.ua.catalog.web.dto;

import java.math.BigDecimal;

/** Вихідний DTO деталей товару (заняття 3/2). */
public record ProductDto(
        Long id,
        String name,
        String description,
        String category,
        BigDecimal price,
        String imageUrl) {
}
