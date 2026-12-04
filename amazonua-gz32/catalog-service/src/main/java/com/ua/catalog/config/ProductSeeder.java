package com.ua.catalog.config;

import com.ua.catalog.repository.ProductRepository;
import com.ua.catalog.service.ProductService;
import com.ua.catalog.web.dto.ProductRequest;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Стартові товари (заняття 3/2).
 *
 * ШАР: config. Створюємо кілька товарів ЧЕРЕЗ сервіс (а не напряму в репозиторій) — щоб на
 * кожен з них утворився запис outbox, і після старту cron заіндексував їх у search-service.
 * Так магазин одразу має товари й у каталозі, і в пошуку. Працює лише на порожній базі.
 */
@Component
public class ProductSeeder implements ApplicationRunner {

    private final ProductRepository products;
    private final ProductService productService;

    public ProductSeeder(ProductRepository products, ProductService productService) {
        this.products = products;
        this.productService = productService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (products.count() > 0) {
            return;   // база вже заповнена — не дублюємо
        }
        List<ProductRequest> seed = List.of(
                new ProductRequest("Навушники бездротові преміум",
                        "Чистий звук, активне шумопоглинання", "Аудіо",
                        new BigDecimal("2499.00"), "/images/headphones.svg"),
                new ProductRequest("Навушники ігрові",
                        "Об'ємний звук для ігор", "Аудіо",
                        new BigDecimal("1799.00"), "/images/headphones-2.svg"),
                new ProductRequest("Клавіатура механічна",
                        "Тактильні перемикачі, підсвітка", "Периферія",
                        new BigDecimal("1599.00"), "/images/keyboard.svg"),
                new ProductRequest("Миша безпровідна",
                        "Тихі кліки, акумулятор", "Периферія",
                        new BigDecimal("749.00"), "/images/mouse.svg"),
                new ProductRequest("Монітор 27\"",
                        "Яскравий екран, тонкі рамки", "Монітори",
                        new BigDecimal("6999.00"), "/images/monitor.svg"));
        seed.forEach(productService::create);
    }
}
