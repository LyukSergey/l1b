package com.ua.catalog.exception;

/** Товар із заданим id не знайдено (заняття 3/2). Обробляється глобально → 404. */
public class ProductNotFoundException extends RuntimeException {
    public ProductNotFoundException(Long id) {
        super("Товар не знайдено: id=" + id);
    }
}
