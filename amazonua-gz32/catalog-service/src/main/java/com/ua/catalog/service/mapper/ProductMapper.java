package com.ua.catalog.service.mapper;

import com.ua.catalog.domain.Product;
import com.ua.catalog.web.dto.ProductDto;
import com.ua.catalog.web.dto.ProductRequest;
import org.springframework.stereotype.Component;

/**
 * Перетворення Product ↔ DTO (заняття 3/2).
 *
 * ШАР: service/mapper. Винесено окремо від сервісу (SRP).
 */
@Component
public class ProductMapper {

    public ProductDto toDto(Product p) {
        return new ProductDto(p.getId(), p.getName(), p.getDescription(),
                p.getCategory(), p.getPrice(), p.getImageUrl());
    }

    public Product toDomain(ProductRequest r) {
        Product p = new Product();
        p.setName(r.name());
        p.setDescription(r.description());
        p.setCategory(r.category());
        p.setPrice(r.price());
        p.setImageUrl(r.imageUrl());
        return p;
    }
}
