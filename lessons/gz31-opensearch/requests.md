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

# подивитися ОДИН документ за id (як він лежить в індексі: _index, _id, _source)
curl "http://localhost:9200/products/_doc/1"
```

## «Сирі» запити до OpenSearch (те, що під капотом робить Java-клієнт)

Корисно бачити справжнє API рушія. Застосунок не потрібен — звертаємося прямо до `:9200`.

### match_bool_prefix у двох полях (як виглядає наш пошук у сирому API)

Саме цей запит надсилає наш застосунок: збіг у `name` АБО `description`, останнє слово — як
префікс (тому знаходить і неповне слово).

```bash
curl -X POST "http://localhost:9200/products/_search?pretty" \
  -H "Content-Type: application/json" \
  -d '{
        "query": {
          "bool": {
            "should": [
              { "match_bool_prefix": { "name":        "бездротові навуш" } },
              { "match_bool_prefix": { "description": "бездротові навуш" } }
            ]
          }
        }
      }'
# → hits.hits[]: кожен збіг має _id, _score (релевантність) і _source (наші поля);
#   відсортовано за _score спаданням. "навуш" (неповне слово) знаходить "навушники".
```

### match_bool_prefix: неповне слово (префікс)

```bash
curl -X POST "http://localhost:9200/products/_search?pretty" \
  -H "Content-Type: application/json" \
  -d '{ "query": { "match_bool_prefix": { "name": "навуш" } } }'
# → знаходить "Навушники ..." (останній термін запиту трактується як префікс)
```

### Пошук цілим словом в одному полі (match)

```bash
curl -X POST "http://localhost:9200/products/_search?pretty" \
  -H "Content-Type: application/json" \
  -d '{ "query": { "match": { "description": "шумопоглинання" } } }'
# match шукає за ЦІЛИМ терміном: "шумопогл" тут нічого не знайде (на відміну від match_bool_prefix)
```

### Підсвітка збігів (highlight)

```bash
curl -X POST "http://localhost:9200/products/_search?pretty" \
  -H "Content-Type: application/json" \
  -d '{
        "query": { "match": { "description": "шумопоглинання" } },
        "highlight": { "fields": { "description": {} } }
      }'
# → у кожному hit зʼявляється "highlight": слово запиту обгорнуте в <em>...</em>
```

### Фасети: скільки знайдено товарів у кожній категорії (aggregations)

```bash
curl -X POST "http://localhost:9200/products/_search?pretty" \
  -H "Content-Type: application/json" \
  -d '{
        "size": 0,
        "query": { "multi_match": { "query": "навушники", "fields": ["name","description"] } },
        "aggs": {
          "by_category": { "terms": { "field": "category.keyword" } }
        }
      }'
# → aggregations.by_category.buckets[]: {"key":"Аудіо","doc_count":12}, ...
#   size:0 — самі документи не потрібні, лише підрахунки для фільтрів із лічильниками
```

### Фасет-діапазони цін (range aggregation)

```bash
curl -X POST "http://localhost:9200/products/_search?pretty" \
  -H "Content-Type: application/json" \
  -d '{
        "size": 0,
        "aggs": {
          "price_ranges": {
            "range": {
              "field": "price",
              "ranges": [ {"to": 1000}, {"from": 1000, "to": 3000}, {"from": 3000} ]
            }
          }
        }
      }'
# → buckets із doc_count для кожного діапазону ціни (до 1000 / 1000–3000 / від 3000)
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
