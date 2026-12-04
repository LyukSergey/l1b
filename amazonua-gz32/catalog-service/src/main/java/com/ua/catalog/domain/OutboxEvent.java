package com.ua.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Запис таблиці OUTBOX (transactional outbox), заняття 3/2.
 *
 * ШАР: domain. Коли змінюються деталі товару, ми В ТІЙ САМІЙ ТРАНЗАКЦІЇ, що й зміна товару,
 * додаємо сюди запис «що саме сталося» (товар X треба переіндексувати / видалити з індексу).
 * Оскільки і товар, і цей запис зберігаються однією транзакцією PostgreSQL — вони або
 * обидва збережені, або обидва ні. Так зміна гарантовано не загубиться.
 *
 * Далі периодична задача (OutboxRelay) читає НЕопрацьовані записи, доправляє їх у search-service
 * і позначає {@code processed = true}. Поле {@code type} каже, що робити: переіндексувати чи видалити.
 */
@Entity
@Table(name = "outbox")
public class OutboxEvent {

    public enum Type {
        /** товар створено/оновлено → (пере)індексувати картку в search-service */
        INDEX,
        /** товар видалено → зняти картку з індексу */
        DELETE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** id товару, якого стосується подія (aggregate id). */
    @Column(name = "aggregate_id", nullable = false)
    private Long aggregateId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Type type;

    /** Знімок даних картки у форматі JSON (для INDEX); для DELETE може бути null. */
    @Column(columnDefinition = "text")
    private String payload;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Чи вже доправлено в search-service. false = чекає обробки cron-задачею. */
    @Column(nullable = false)
    private boolean processed;

    public OutboxEvent() {
    }

    public OutboxEvent(Long aggregateId, Type type, String payload, Instant createdAt) {
        this.aggregateId = aggregateId;
        this.type = type;
        this.payload = payload;
        this.createdAt = createdAt;
        this.processed = false;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getAggregateId() {
        return aggregateId;
    }

    public void setAggregateId(Long aggregateId) {
        this.aggregateId = aggregateId;
    }

    public Type getType() {
        return type;
    }

    public void setType(Type type) {
        this.type = type;
    }

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public boolean isProcessed() {
        return processed;
    }

    public void setProcessed(boolean processed) {
        this.processed = processed;
    }
}
