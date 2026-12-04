package com.ua.catalog;

import com.ua.catalog.repository.CommentRepository;
import com.ua.catalog.repository.OutboxRepository;
import com.ua.catalog.repository.ProductRepository;
import com.ua.catalog.sync.SearchIndexClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Інтеграційний тест REST API catalog-service (заняття 3/2): товари + коментарі.
 * Реальні Postgres + Mongo (Testcontainers); клієнт search-service замокано.
 * Автономний: перед кожним тестом сховища очищаються, дані створюються через API.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CatalogApiIntegrationTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ProductRepository products;
    @Autowired private OutboxRepository outbox;
    @Autowired private CommentRepository comments;

    @MockBean private SearchIndexClient searchIndexClient;

    @BeforeEach
    void clean() {
        outbox.deleteAll();
        products.deleteAll();
        comments.deleteAll();
    }

    private long givenProduct(String name) throws Exception {
        String body = """
                {"name":"%s","description":"опис","category":"Аудіо","price":100.00,"imageUrl":"/i.svg"}
                """.formatted(name);
        String json = mockMvc.perform(post("/api/products")
                        .contentType("application/json").content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.parse(json).read("$.id", Integer.class).longValue();
    }

    @Test
    void createProduct_returnsCreated() throws Exception {
        givenProduct("Навушники");
        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Навушники"));
    }

    @Test
    void addComment_thenList_roundTrip() throws Exception {
        long id = givenProduct("Миша");
        mockMvc.perform(post("/api/products/{id}/comments", id)
                        .contentType("application/json")
                        .content("{\"author\":\"Іван\",\"text\":\"Чудова миша\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/products/{id}/comments", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].author").value("Іван"));
    }

    @Test
    void addComment_toMissingProduct_returns404() throws Exception {
        mockMvc.perform(post("/api/products/{id}/comments", 999999)
                        .contentType("application/json")
                        .content("{\"author\":\"Іван\",\"text\":\"текст\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void createProduct_withBlankName_returns400() throws Exception {
        mockMvc.perform(post("/api/products")
                        .contentType("application/json")
                        .content("{\"name\":\"\",\"price\":100.00}"))
                .andExpect(status().isBadRequest());
    }
}
