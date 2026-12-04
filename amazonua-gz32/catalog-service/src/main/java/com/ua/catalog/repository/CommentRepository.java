package com.ua.catalog.repository;

import com.ua.catalog.domain.Comment;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/**
 * Репозиторій коментарів (MongoDB), заняття 3/2.
 *
 * ШАР: repository. Похідний метод (derived query) повертає коментарі товару, найновіші спершу.
 */
public interface CommentRepository extends MongoRepository<Comment, String> {

    List<Comment> findByProductIdOrderByCreatedAtDesc(Long productId);
}
