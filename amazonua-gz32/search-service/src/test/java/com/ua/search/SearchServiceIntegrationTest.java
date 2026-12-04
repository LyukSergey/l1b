package com.ua.search;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opensearch.testcontainers.OpensearchContainer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Інтеграційний тест search-service (заняття 3/2) з реальним OpenSearch (Testcontainers).
 *
 * Перевіряє наскрізний шлях: внутрішній PUT /internal/index кладе картку в індекс →
 * публічний GET /api/search її знаходить (зокрема за префіксом) → DELETE прибирає з індексу.
 * Автономний: перед кожним тестом індекс очищається (видаляємо всі картки, що створили).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class SearchServiceIntegrationTest {

    static final OpensearchContainer<?> OPENSEARCH =
            new OpensearchContainer<>(DockerImageName.parse("opensearchproject/opensearch:2.17.1"));

    static {
        OPENSEARCH.start();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("search.opensearch.host", OPENSEARCH::getHost);
        registry.add("search.opensearch.port", () -> OPENSEARCH.getMappedPort(9200));
        registry.add("search.opensearch.scheme", () -> "http");
    }

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void clean() throws Exception {
        // кожен тест починає з чистого індексу: прибираємо картки, які створюють тести
        for (String id : new String[]{"1", "2"}) {
            mockMvc.perform(delete("/internal/index/{id}", id));
        }
    }

    private void indexCard(String id, String name, String description) throws Exception {
        String body = """
                {"id":"%s","name":"%s","description":"%s","category":"Аудіо",
                 "price":100.00,"imageUrl":"/i.svg"}
                """.formatted(id, name, description);
        mockMvc.perform(put("/internal/index").contentType("application/json").content(body))
                .andExpect(status().isNoContent());
    }

    @Test
    void indexedCard_isFoundBySearch() throws Exception {
        indexCard("1", "Навушники бездротові", "Чистий звук");
        indexCard("2", "Монітор великий", "Яскравий екран");

        mockMvc.perform(get("/api/search").param("q", "навушники"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Навушники бездротові"));
    }

    @Test
    void search_findsByPrefix() throws Exception {
        indexCard("1", "Навушники бездротові", "Чистий звук");

        mockMvc.perform(get("/api/search").param("q", "навуш"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Навушники бездротові"));
    }

    @Test
    void deletedCard_isGoneFromSearch() throws Exception {
        indexCard("1", "Навушники бездротові", "Чистий звук");
        mockMvc.perform(delete("/internal/index/{id}", "1")).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/search").param("q", "навушники"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }
}
