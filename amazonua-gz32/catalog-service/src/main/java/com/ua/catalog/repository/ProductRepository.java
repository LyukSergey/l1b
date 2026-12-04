package com.ua.catalog.repository;

import com.ua.catalog.domain.Product;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Репозиторій товарів (PostgreSQL), заняття 3/2.
 *
 * ШАР: repository. Spring Data JPA генерує реалізацію CRUD-методів.
 */
public interface ProductRepository extends JpaRepository<Product, Long> {
}
