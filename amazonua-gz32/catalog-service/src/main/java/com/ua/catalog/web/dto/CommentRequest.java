package com.ua.catalog.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Вхідний DTO для додавання коментаря (заняття 3/2). */
public record CommentRequest(@NotBlank String author, @NotBlank String text) {
}
