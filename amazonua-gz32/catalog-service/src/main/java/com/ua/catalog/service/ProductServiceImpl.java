package com.ua.catalog.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ua.catalog.domain.OutboxEvent;
import com.ua.catalog.domain.Product;
import com.ua.catalog.exception.ProductNotFoundException;
import com.ua.catalog.repository.OutboxRepository;
import com.ua.catalog.repository.ProductRepository;
import com.ua.catalog.service.mapper.ProductMapper;
import com.ua.catalog.web.dto.ProductDto;
import com.ua.catalog.web.dto.ProductRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Реалізація {@link ProductService} (заняття 3/2).
 *
 * ШАР: service. Ключовий момент — TRANSACTIONAL OUTBOX. Кожен метод, що ЗМІНЮЄ товар,
 * позначено {@code @Transactional}, і в ТІЙ САМІЙ транзакції ми:
 *   1) зберігаємо/видаляємо товар у PostgreSQL;
 *   2) додаємо запис у таблицю {@code outbox} (що саме змінилось).
 * Оскільки обидві дії — в одній транзакції БД, вони атомарні: або збережено і товар, і подію,
 * або нічого. Тому зміна гарантовано не загубиться, навіть якщо search-service зараз недоступний
 * — подію згодом доправить cron-задача (OutboxRelay). Жодного брокера повідомлень.
 */
@Service
@Transactional(readOnly = true)
public class ProductServiceImpl implements ProductService {

    private final ProductRepository products;
    private final OutboxRepository outbox;
    private final ProductMapper mapper;
    private final ObjectMapper json;

    public ProductServiceImpl(ProductRepository products, OutboxRepository outbox,
                              ProductMapper mapper, ObjectMapper json) {
        this.products = products;
        this.outbox = outbox;
        this.mapper = mapper;
        this.json = json;
    }

    @Override
    public List<ProductDto> findAll() {
        return products.findAll().stream().map(mapper::toDto).toList();
    }

    @Override
    public ProductDto findById(Long id) {
        return products.findById(id).map(mapper::toDto)
                .orElseThrow(() -> new ProductNotFoundException(id));
    }

    @Override
    @Transactional   // read-write: товар + запис outbox однією транзакцією
    public ProductDto create(ProductRequest request) {
        Product saved = products.save(mapper.toDomain(request));
        enqueueIndex(saved);
        return mapper.toDto(saved);
    }

    @Override
    @Transactional
    public ProductDto update(Long id, ProductRequest request) {
        Product existing = products.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id));
        existing.setName(request.name());
        existing.setDescription(request.description());
        existing.setCategory(request.category());
        existing.setPrice(request.price());
        existing.setImageUrl(request.imageUrl());
        Product saved = products.save(existing);
        enqueueIndex(saved);
        return mapper.toDto(saved);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Product existing = products.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id));
        products.delete(existing);
        // подія DELETE: cron згодом зніме картку з індексу пошуку
        outbox.save(new OutboxEvent(id, OutboxEvent.Type.DELETE, null, Instant.now()));
    }

    /** Додати в outbox подію INDEX зі знімком картки (JSON) — у поточній транзакції. */
    private void enqueueIndex(Product product) {
        String payload = toJson(CardPayload.from(product));
        outbox.save(new OutboxEvent(product.getId(), OutboxEvent.Type.INDEX, payload, Instant.now()));
    }

    private String toJson(CardPayload card) {
        try {
            return json.writeValueAsString(card);
        } catch (JsonProcessingException e) {
            // практично неможливо для простого record; загортаємо, щоб не ламати сигнатуру
            throw new IllegalStateException("Не вдалося серіалізувати картку в JSON", e);
        }
    }
}
