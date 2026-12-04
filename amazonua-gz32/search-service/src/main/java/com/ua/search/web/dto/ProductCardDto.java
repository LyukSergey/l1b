package com.ua.search.web.dto;

import java.math.BigDecimal;

/** Картка товару у відповіді пошуку (заняття 3/2). */
public record ProductCardDto(String id, String name, BigDecimal price, String imageUrl, String category) {
}
