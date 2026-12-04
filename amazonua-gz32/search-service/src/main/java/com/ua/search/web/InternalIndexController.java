package com.ua.search.web;

import com.ua.search.index.ProductCardDocument;
import com.ua.search.index.ProductSearchIndex;
import com.ua.search.web.dto.IndexCardRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * ВНУТРІШНІЙ API індексації (заняття 3/2) — НЕ для кінцевого користувача.
 *
 * ШАР: web. Ці ендпоінти викликає cron-задача catalog-service, коли обробляє записи outbox:
 *  - {@code PUT  /internal/index}      — (пере)індексувати картку (створення/оновлення товару);
 *  - {@code DELETE /internal/index/{id}} — зняти картку з індексу (товар видалено).
 *
 * PUT обрано свідомо: операція ІДЕМПОТЕНТНА — повторний виклик із тими самими даними дає той
 * самий стан індексу. Це важливо, бо cron може надіслати запит повторно (при збої/повторі).
 */
@RestController
@RequestMapping("/internal/index")
public class InternalIndexController {

    private final ProductSearchIndex searchIndex;

    public InternalIndexController(ProductSearchIndex searchIndex) {
        this.searchIndex = searchIndex;
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void index(@Valid @RequestBody IndexCardRequest req) {
        searchIndex.save(new ProductCardDocument(
                req.id(), req.name(), req.description(), req.category(), req.price(), req.imageUrl()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        searchIndex.deleteById(id);
    }
}
