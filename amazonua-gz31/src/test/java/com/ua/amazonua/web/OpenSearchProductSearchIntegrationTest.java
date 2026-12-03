package com.ua.amazonua.web;

import com.ua.amazonua.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opensearch.testcontainers.OpensearchContainer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Інтеграційний тест пошуку через OpenSearch (заняття 3/1).
 *
 * На відміну від решти інтеграційних тестів, цей УВІМКАЄ OpenSearch і піднімає його СВІЙ
 * контейнер (Testcontainers), а також Postgres і Mongo (застосунок стартує з усіма сховищами).
 * Перевіряє наскрізний шлях: створили товар → він заіндексувався → пошук {@code mode=opensearch}
 * знаходить його за словом з назви/опису.
 *
 * Тест АВТОНОМНИЙ: перед кожним методом БД очищається, товари створюються через API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class OpenSearchProductSearchIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(
                    DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7");

    // Безпеку OpenSearch вимикаємо (http без логіна) — так само, як у docker-compose для навчання.
    static final OpensearchContainer<?> OPENSEARCH =
            new OpensearchContainer<>(DockerImageName.parse("opensearchproject/opensearch:2.17.1"));

    static {
        POSTGRES.start();
        MONGO.start();
        OPENSEARCH.start();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
        // вмикаємо OpenSearch і вказуємо адресу контейнера (getHttpHostAddress → "host:port")
        registry.add("amazonua.opensearch.enabled", () -> "true");
        registry.add("amazonua.opensearch.host", () -> OPENSEARCH.getHost());
        registry.add("amazonua.opensearch.port",
                () -> OPENSEARCH.getMappedPort(9200));
        registry.add("amazonua.opensearch.scheme", () -> "http");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository repository;

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    private void givenProduct(String name, String description) throws Exception {
        String body = """
                {"name":"%s","price":100.00,"imageUrl":"/i.svg","images":["/i.svg"],
                 "description":"%s","category":"Аудіо","characteristics":[]}
                """.formatted(name, description);
        mockMvc.perform(post("/api/products")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isCreated());
    }

    @Test
    void opensearchMode_findsProductByWordFromName() throws Exception {
        givenProduct("Навушники бездротові", "Чистий звук");
        givenProduct("Монітор великий", "Яскравий екран");

        // пошук за словом із назви першого товару в режимі OpenSearch
        mockMvc.perform(get("/api/products/search")
                        .param("q", "навушники")
                        .param("mode", "opensearch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Навушники бездротові"));
    }

    @Test
    void opensearchMode_findsByWordFromDescription() throws Exception {
        givenProduct("Навушники бездротові", "Шумопоглинання активне");

        mockMvc.perform(get("/api/products/search")
                        .param("q", "шумопоглинання")
                        .param("mode", "opensearch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Навушники бездротові"));
    }

    @Test
    void opensearchMode_findsByWordPrefix() throws Exception {
        // match_bool_prefix: неповне слово (префікс) теж знаходить — "навуш" → "Навушники"
        givenProduct("Навушники бездротові", "Чистий звук");
        givenProduct("Монітор великий", "Яскравий екран");

        mockMvc.perform(get("/api/products/search")
                        .param("q", "навуш")
                        .param("mode", "opensearch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Навушники бездротові"));
    }
}
