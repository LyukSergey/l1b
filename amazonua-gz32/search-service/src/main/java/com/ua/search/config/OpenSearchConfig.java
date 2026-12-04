package com.ua.search.config;

import org.apache.hc.core5.http.HttpHost;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.transport.OpenSearchTransport;
import org.opensearch.client.transport.httpclient5.ApacheHttpClient5TransportBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Клієнт OpenSearch (заняття 3/1–3/2).
 *
 * ШАР: config. OpenSearch — окремий рушій (не частина Spring), тож {@link OpenSearchClient}
 * створюємо самі як бін поверх HTTP-транспорту. Адреса — з application.yaml.
 */
@Configuration
public class OpenSearchConfig {

    @Bean
    public OpenSearchClient openSearchClient(
            @Value("${search.opensearch.host:localhost}") String host,
            @Value("${search.opensearch.port:9200}") int port,
            @Value("${search.opensearch.scheme:http}") String scheme) {
        HttpHost httpHost = new HttpHost(scheme, host, port);
        OpenSearchTransport transport =
                ApacheHttpClient5TransportBuilder.builder(httpHost).build();
        return new OpenSearchClient(transport);
    }
}
