package com.ua.catalog.service;

import com.ua.catalog.web.dto.ProductDto;
import com.ua.catalog.web.dto.ProductRequest;

import java.util.List;

/**
 * Контракт сервісу товарів catalog-service (заняття 3/2).
 *
 * ШАР: service (абстракція). Кожна ЗМІНА деталей товару супроводжується записом у outbox —
 * це гарантує, що зміну згодом буде доправлено в search-service (див. реалізацію).
 */
public interface ProductService {

    List<ProductDto> findAll();

    ProductDto findById(Long id);

    ProductDto create(ProductRequest request);

    ProductDto update(Long id, ProductRequest request);

    void delete(Long id);
}
