package com.ua.catalog;

import com.ua.catalog.domain.OutboxEvent;
import com.ua.catalog.repository.OutboxRepository;
import com.ua.catalog.repository.ProductRepository;
import com.ua.catalog.service.ProductService;
import com.ua.catalog.sync.OutboxRelay;
import com.ua.catalog.sync.SearchIndexClient;
import com.ua.catalog.web.dto.ProductRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Інтеграційний тест transactional outbox + cron-доставки (заняття 3/2).
 *
 * Реальні Postgres + Mongo (Testcontainers), а клієнт до search-service ЗАМОКАНО (@MockBean) —
 * щоб перевіряти логіку outbox/relay без запущеного search-service.
 *
 * Автономний: перед кожним тестом обидві таблиці (products, outbox) очищаються.
 */
@SpringBootTest
class OutboxSyncIntegrationTest extends AbstractIntegrationTest {

    @Autowired private ProductService productService;
    @Autowired private ProductRepository products;
    @Autowired private OutboxRepository outbox;
    @Autowired private OutboxRelay relay;

    @MockBean private SearchIndexClient searchIndexClient;   // не ходимо в реальний search-service

    @BeforeEach
    void clean() {
        outbox.deleteAll();
        products.deleteAll();
    }

    private ProductRequest sample(String name) {
        return new ProductRequest(name, "опис", "Аудіо", new BigDecimal("100.00"), "/i.svg");
    }

    @Test
    void create_writesProductAndOutboxInSameTransaction() {
        var dto = productService.create(sample("Навушники"));

        // товар збережено
        assertThat(products.findById(dto.id())).isPresent();
        // і рівно один НЕопрацьований запис outbox типу INDEX саме для нього
        List<OutboxEvent> pending = outbox.findByProcessedFalseOrderByIdAsc();
        assertThat(pending).hasSize(1);
        assertThat(pending.get(0).getType()).isEqualTo(OutboxEvent.Type.INDEX);
        assertThat(pending.get(0).getAggregateId()).isEqualTo(dto.id());
        assertThat(pending.get(0).getPayload()).contains("Навушники");
    }

    @Test
    void delete_writesDeleteOutboxEvent() {
        var dto = productService.create(sample("Миша"));
        outbox.deleteAll();   // лишаємо тільки подію від видалення

        productService.delete(dto.id());

        List<OutboxEvent> pending = outbox.findByProcessedFalseOrderByIdAsc();
        assertThat(pending).hasSize(1);
        assertThat(pending.get(0).getType()).isEqualTo(OutboxEvent.Type.DELETE);
        assertThat(pending.get(0).getAggregateId()).isEqualTo(dto.id());
    }

    @Test
    void relay_deliversAndMarksProcessed() {
        productService.create(sample("Клавіатура"));

        relay.relay();   // виконуємо тик cron вручну

        // клієнт викликано (доставлено в search-service) і НЕопрацьованих записів не лишилось
        verify(searchIndexClient).index(anyString());
        assertThat(outbox.findByProcessedFalseOrderByIdAsc()).isEmpty();
        // запис не видаляється — лишається в таблиці, але позначений processed=true
        assertThat(outbox.findAll()).singleElement()
                .satisfies(e -> assertThat(e.isProcessed()).isTrue());
    }

    @Test
    void relay_whenDeliveryFails_keepsEventUnprocessedForRetry() {
        productService.create(sample("Монітор"));
        doThrow(new RuntimeException("search-service недоступний"))
                .when(searchIndexClient).index(anyString());

        relay.relay();   // доставка впаде

        // подія лишилась НЕобробленою — спробуємо на наступному тику (нічого не загублено)
        assertThat(outbox.findByProcessedFalseOrderByIdAsc()).hasSize(1);
    }

    @Test
    void relay_whenNoPendingEvents_doesNotCallSearchService() {
        relay.relay();
        verify(searchIndexClient, never()).index(anyString());
        verify(searchIndexClient, never()).delete(org.mockito.ArgumentMatchers.anyLong());
    }
}
