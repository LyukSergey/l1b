package com.ua.catalog.web.dto;

import java.time.Instant;

/** Вихідний DTO коментаря (заняття 3/2). */
public record CommentDto(String id, Long productId, String author, String text, Instant createdAt) {
}
