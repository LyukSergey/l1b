package com.ua.catalog.service;

import com.ua.catalog.domain.Comment;
import com.ua.catalog.exception.ProductNotFoundException;
import com.ua.catalog.repository.CommentRepository;
import com.ua.catalog.repository.ProductRepository;
import com.ua.catalog.web.dto.CommentDto;
import com.ua.catalog.web.dto.CommentRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * Реалізація {@link CommentService} (заняття 3/2).
 *
 * ШАР: service. Коментарі — у MongoDB, товари — у PostgreSQL. Міжбазового зовнішнього ключа
 * немає, тож перед додаванням коментаря перевіряємо існування товару в Postgres (інакше 404) —
 * узгодженість двох сховищ забезпечує код застосунку (polyglot persistence).
 */
@Service
public class CommentServiceImpl implements CommentService {

    private final CommentRepository comments;
    private final ProductRepository products;

    public CommentServiceImpl(CommentRepository comments, ProductRepository products) {
        this.comments = comments;
        this.products = products;
    }

    @Override
    public List<CommentDto> findByProduct(Long productId) {
        return comments.findByProductIdOrderByCreatedAtDesc(productId).stream()
                .map(CommentServiceImpl::toDto)
                .toList();
    }

    @Override
    public CommentDto add(Long productId, CommentRequest request) {
        if (!products.existsById(productId)) {
            throw new ProductNotFoundException(productId);
        }
        Comment saved = comments.save(new Comment(
                null, productId, request.author(), request.text(), Instant.now()));
        return toDto(saved);
    }

    private static CommentDto toDto(Comment c) {
        return new CommentDto(c.getId(), c.getProductId(), c.getAuthor(), c.getText(), c.getCreatedAt());
    }
}
