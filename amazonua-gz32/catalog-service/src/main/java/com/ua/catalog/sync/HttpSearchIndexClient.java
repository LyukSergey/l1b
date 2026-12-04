package com.ua.catalog.sync;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * HTTP-реалізація {@link SearchIndexClient} (заняття 3/2).
 *
 * ШАР: sync. Ходить у внутрішні ендпоінти search-service через {@link RestClient} (клієнт зі
 * Spring Web). Базову адресу беремо з конфігу ({@code search-service.base-url}). payload для
 * index — це готовий JSON-знімок картки з запису outbox, тож пересилаємо його як є.
 */
@Component
public class HttpSearchIndexClient implements SearchIndexClient {

    private final RestClient restClient;

    public HttpSearchIndexClient(RestClient.Builder builder,
                                 @Value("${search-service.base-url:http://localhost:8081}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    @Override
    public void index(String payloadJson) {
        restClient.put()
                .uri("/internal/index")
                .contentType(MediaType.APPLICATION_JSON)
                .body(payloadJson)
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public void delete(Long productId) {
        restClient.delete()
                .uri("/internal/index/{id}", productId)
                .retrieve()
                .toBodilessEntity();
    }
}
