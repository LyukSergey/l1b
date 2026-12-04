package com.ua.catalog.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Коментар до товару — документ MongoDB (заняття 3/2).
 *
 * ШАР: domain. Коментарі — гнучкі документи (polyglot persistence): товари в Postgres,
 * коментарі в Mongo. productId зв'язує коментар із товаром у Postgres — це НЕ зовнішній ключ
 * БД, узгодженість забезпечує застосунок. (Той самий підхід, що й у 2/4.)
 */
@Document("comments")
public class Comment {

    @Id
    private String id;

    private Long productId;
    private String author;
    private String text;
    private Instant createdAt;

    public Comment() {
    }

    public Comment(String id, Long productId, String author, String text, Instant createdAt) {
        this.id = id;
        this.productId = productId;
        this.author = author;
        this.text = text;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
