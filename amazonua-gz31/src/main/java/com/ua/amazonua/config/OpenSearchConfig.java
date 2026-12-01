package com.ua.amazonua.config;

import org.apache.hc.core5.http.HttpHost;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.transport.OpenSearchTransport;
import org.opensearch.client.transport.httpclient5.ApacheHttpClient5TransportBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Конфігурація клієнта OpenSearch (заняття 3/1).
 *
 * ШАР: config. OpenSearch — окремий пошуковий рушій (не частина Spring), тож клієнт до нього
 * ми створюємо самі як біну. Використовуємо ОФІЦІЙНИЙ Java-клієнт {@code opensearch-java}:
 * {@link OpenSearchClient} поверх HTTP-транспорту.
 *
 * Біна створюється ЛИШЕ коли {@code amazonua.opensearch.enabled=true} (за замовчуванням true).
 * Це дозволяє вимкнути OpenSearch (напр. у тестах інших шарів), і тоді замість реального
 * індексу підставиться заглушка {@code NoOpProductSearchIndex} — решта застосунку не зміниться (DIP).
 */
@Configuration
@ConditionalOnProperty(name = "amazonua.opensearch.enabled", havingValue = "true", matchIfMissing = true)
public class OpenSearchConfig {

    @Bean
    public OpenSearchClient openSearchClient(
            @Value("${amazonua.opensearch.host:localhost}") String host,
            @Value("${amazonua.opensearch.port:9200}") int port,
            @Value("${amazonua.opensearch.scheme:http}") String scheme) {
        // Транспорт по HTTP до вузла OpenSearch (локально — http://localhost:9200).
        HttpHost httpHost = new HttpHost(scheme, host, port);
        OpenSearchTransport transport =
                ApacheHttpClient5TransportBuilder.builder(httpHost).build();
        return new OpenSearchClient(transport);
    }
}
