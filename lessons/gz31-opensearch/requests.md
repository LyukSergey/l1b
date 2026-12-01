# Приклади запитів — заняття 3.1 (OpenSearch)

Передумови: піднято сховища (`docker compose up -d`) і застосунок (`./mvnw spring-boot:run`).
OpenSearch доступний на `http://localhost:9200`, застосунок — на `http://localhost:8080`.

## Перевірити, що OpenSearch живий

```bash
curl http://localhost:9200/_cluster/health
# → {"cluster_name":"...","status":"green"|"yellow", ...}
```

## Подивитися індекс товарів

```bash
# скільки документів у індексі products
curl "http://localhost:9200/products/_count"
# → {"count": N, ...}

# подивитися mapping (які поля та їх типи визначив рушій)
curl "http://localhost:9200/products/_mapping"
```

## Пошук через застосунок — три режими одного ендпоінта

```bash
# OpenSearch (це заняття): повнотекстовий пошук рушієм, ранжування за релевантністю
curl "http://localhost:8080/api/products/search?q=навушники&mode=opensearch"
# → [ {"id":..,"name":"Навушники ...","price":..,"imageUrl":".."}, ... ]  (найкращий збіг першим)

# Postgres FTS (з 2.4): повнотекстовий пошук у БД за словами (tsvector)
curl "http://localhost:8080/api/products/search?q=навушники&mode=fts"

# pgvector (з 2.4): пошук за змістом (вектори)
curl "http://localhost:8080/api/products/search?q=навушники&mode=vector"
```

## Пошук знаходить за словом з опису (не лише з назви)

```bash
# multi_match шукає і в name, і в description
curl "http://localhost:8080/api/products/search?q=бездротові&mode=opensearch"
```

## Створити товар → він одразу в індексі

```bash
curl -X POST http://localhost:8080/api/products \
  -H "Content-Type: application/json" \
  -d '{
        "name": "Навушники OpenTest",
        "price": 1499.00,
        "imageUrl": "/images/h.svg",
        "images": ["/images/h.svg"],
        "description": "Тестовий товар для перевірки індексації",
        "category": "Аудіо",
        "characteristics": []
      }'
# → 201 Created

# одразу шукаємо новостворений товар у режимі OpenSearch
curl "http://localhost:8080/api/products/search?q=opentest&mode=opensearch"
# → містить щойно створений товар
```

## Запуск без OpenSearch (заглушка)

```bash
# якщо рушій не піднято — вимкнути інтеграцію; режим opensearch поверне []
AMAZONUA_OPENSEARCH_ENABLED=false ./mvnw spring-boot:run
curl "http://localhost:8080/api/products/search?q=навушники&mode=opensearch"
# → []
```
