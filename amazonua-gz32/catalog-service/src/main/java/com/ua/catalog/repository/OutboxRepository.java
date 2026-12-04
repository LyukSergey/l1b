package com.ua.catalog.repository;

import com.ua.catalog.domain.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Репозиторій таблиці outbox (PostgreSQL), заняття 3/2.
 *
 * ШАР: repository. {@link #findByProcessedFalseOrderByIdAsc} дає НЕопрацьовані записи в
 * порядку появи — саме їх читає cron-задача OutboxRelay, щоб доправити зміни в search-service.
 * Порядок за id гарантує, що події застосовуються в тій послідовності, в якій сталися.
 */
public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findByProcessedFalseOrderByIdAsc();
}
