package com.ua.catalog.service;

import com.ua.catalog.web.dto.CommentDto;
import com.ua.catalog.web.dto.CommentRequest;

import java.util.List;

/** Контракт сервісу коментарів (MongoDB), заняття 3/2. */
public interface CommentService {

    List<CommentDto> findByProduct(Long productId);

    /** Додати коментар; перевіряє, що товар існує в Postgres (інакше 404). */
    CommentDto add(Long productId, CommentRequest request);
}
