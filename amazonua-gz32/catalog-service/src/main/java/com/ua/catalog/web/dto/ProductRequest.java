package com.ua.catalog.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Вхідний DTO для створення/оновлення товару (заняття 3/2). */
public record ProductRequest(
        @NotBlank String name,
        String description,
        String category,
        @Positive BigDecimal price,
        String imageUrl) {
}
