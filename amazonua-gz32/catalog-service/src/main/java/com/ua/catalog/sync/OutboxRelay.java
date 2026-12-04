package com.ua.catalog.sync;

import com.ua.catalog.domain.OutboxEvent;
import com.ua.catalog.repository.OutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Доставка подій з outbox у search-service (заняття 3/2) — БЕЗ брокера повідомлень.
 *
 * ШАР: sync. Це периодична задача ({@code @Scheduled}): кожні кілька секунд вона читає
 * НЕопрацьовані записи outbox (у порядку появи) і застосовує їх до search-service —
 * переіндексовує або видаляє картку. Успішно оброблений запис позначає {@code processed = true}.
 *
 * Чесно про властивості цього підходу:
 *  - EVENTUAL CONSISTENCY (поступова узгодженість): між зміною товару й оновленням пошуку є
 *    невелика затримка (до одного періоду задачі). Для каталогу це прийнятно.
 *  - ПОВТОР ПРИ ЗБОЇ: якщо search-service недоступний, подія НЕ позначається обробленою й
 *    спробується знову на наступному тику — нічого не губиться.
 *  - ІДЕМПОТЕНТНІСТЬ: доставка може повторитися (напр. збій уже ПІСЛЯ виклику, але до позначки).
 *    Тому ендпоінти search-service ідемпотентні: PUT index за тим самим id дає той самий стан,
 *    повторний DELETE нешкідливий. Повторна доставка не псує індекс.
 *
 * Чому це простіше за брокер (Kafka/RabbitMQ): не треба піднімати й супроводжувати брокер —
 * достатньо таблиці в БД, яка в нас і так є. Брокер потрібен, коли подій дуже багато, споживачів
 * кілька, або потрібні гарантії/throughput, яких periodic polling не дає.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository outbox;
    private final SearchIndexClient searchIndex;

    public OutboxRelay(OutboxRepository outbox, SearchIndexClient searchIndex) {
        this.outbox = outbox;
        this.searchIndex = searchIndex;
    }

    /**
     * Тик доставки. {@code fixedDelayString} — пауза між завершенням одного прогону й початком
     * наступного (за замовчуванням 5 секунд). Транзакція тут потрібна, щоб позначки
     * {@code processed} зберігалися; невдалі події лишаються необробленими до наступного тику.
     */
    @Scheduled(fixedDelayString = "${outbox.relay.delay-ms:5000}")
    @Transactional
    public void relay() {
        List<OutboxEvent> pending = outbox.findByProcessedFalseOrderByIdAsc();
        if (pending.isEmpty()) {
            return;
        }
        for (OutboxEvent event : pending) {
            try {
                deliver(event);
                event.setProcessed(true);   // зберігається в межах транзакції методу
            } catch (RuntimeException ex) {
                // search-service недоступний/помилка — лишаємо необробленим, спробуємо на наступному тику
                log.warn("Не вдалося доправити подію outbox id={} (спробуємо пізніше): {}",
                        event.getId(), ex.getMessage());
            }
        }
    }

    private void deliver(OutboxEvent event) {
        switch (event.getType()) {
            case INDEX -> searchIndex.index(event.getPayload());
            case DELETE -> searchIndex.delete(event.getAggregateId());
        }
    }
}
