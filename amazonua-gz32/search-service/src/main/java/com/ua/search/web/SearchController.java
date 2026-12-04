package com.ua.search.web;

import com.ua.search.index.ProductCardDocument;
import com.ua.search.index.ProductSearchIndex;
import com.ua.search.web.dto.ProductCardDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Публічний пошук карток товарів (заняття 3/2).
 *
 * ШАР: web. Це «обличчя» search-service для клієнта: {@code GET /api/search?q=...} —
 * швидкий повнотекстовий пошук в OpenSearch із ранжуванням за релевантністю.
 * Залежить лише від абстракції {@link ProductSearchIndex} (DIP).
 */
@RestController
@RequestMapping("/api/search")
public class SearchController {

    private final ProductSearchIndex searchIndex;

    public SearchController(ProductSearchIndex searchIndex) {
        this.searchIndex = searchIndex;
    }

    @GetMapping
    public List<ProductCardDto> search(@RequestParam String q) {
        return searchIndex.search(q).stream()
                .map(SearchController::toCard)
                .toList();
    }

    private static ProductCardDto toCard(ProductCardDocument d) {
        return new ProductCardDto(d.id(), d.name(), d.price(), d.imageUrl(), d.category());
    }
}
