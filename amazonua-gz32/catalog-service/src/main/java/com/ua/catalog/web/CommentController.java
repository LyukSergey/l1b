package com.ua.catalog.web;

import com.ua.catalog.service.CommentService;
import com.ua.catalog.web.dto.CommentDto;
import com.ua.catalog.web.dto.CommentRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Коментарі до товару (MongoDB) — під-ресурс товару (заняття 3/2).
 *
 * ШАР: web.
 *   GET  /api/products/{id}/comments — коментарі товару (найновіші спершу)
 *   POST /api/products/{id}/comments — додати (201; 404, якщо товару немає)
 */
@RestController
@RequestMapping("/api/products/{productId}/comments")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @GetMapping
    public List<CommentDto> list(@PathVariable Long productId) {
        return commentService.findByProduct(productId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CommentDto add(@PathVariable Long productId, @Valid @RequestBody CommentRequest request) {
        return commentService.add(productId, request);
    }
}
