# Приклади запитів — заняття 3.2 (два мікросервіси + outbox/cron)

Передумови: `docker compose up -d` і обидва сервіси запущені
(`catalog-service` на `:8080`, `search-service` на `:8081`). OpenSearch — `:9200`.

## 1. Каталог (catalog-service, :8080)

```bash
# перелік товарів
curl http://localhost:8080/api/products

# один товар
curl http://localhost:8080/api/products/1

# створити товар (201) → одразу з'явиться запис в outbox
curl -X POST http://localhost:8080/api/products \
  -H "Content-Type: application/json" \
  -d '{"name":"Навушники OpenTest","description":"тест синхронізації",
       "category":"Аудіо","price":1499.00,"imageUrl":"/i.svg"}'
```

## 2. Пошук (search-service, :8081)

```bash
# пошук карток (ранжування за релевантністю; знаходить і за неповним словом)
curl "http://localhost:8081/api/search?q=навушники"
curl "http://localhost:8081/api/search?q=навуш"
```

## 3. Демонстрація синхронізації (головний сценарій заняття)

```bash
# 3.1. зміни опис/назву товару в КАТАЛОЗІ
curl -X PUT http://localhost:8080/api/products/1 \
  -H "Content-Type: application/json" \
  -d '{"name":"Навушники бездротові ОНОВЛЕНО","description":"новий опис",
       "category":"Аудіо","price":2599.00,"imageUrl":"/images/headphones.svg"}'

# 3.2. одразу після зміни пошук ще може віддавати СТАРУ назву (eventual consistency)
curl "http://localhost:8081/api/search?q=навушники"

# 3.3. зачекай ~5 секунд (один тик cron) і повтори — тепер картка ОНОВЛЕНА
sleep 6
curl "http://localhost:8081/api/search?q=оновлено"
```

## 4. Видалення: картка зникає з пошуку

```bash
curl -X DELETE http://localhost:8080/api/products/2      # 204
sleep 6                                                  # тик cron доправить подію DELETE
curl "http://localhost:8081/api/search?q=<слово з назви товару 2>"   # → картки вже немає
```

## 5. Зазирнути в таблицю outbox (у Postgres)

```bash
# необроблені записи (processed=false) — те, що cron ще не доправив
docker exec -it amazonua-postgres psql -U amazonua -d catalog \
  -c "SELECT id, aggregate_id, type, processed FROM outbox ORDER BY id;"
# після роботи cron усі рядки стають processed = t
```

## 6. Що відбувається, якщо search-service лежить

```bash
# зупини search-service (Ctrl+C у його терміналі), тоді зміни товар:
curl -X PUT http://localhost:8080/api/products/3 \
  -H "Content-Type: application/json" \
  -d '{"name":"Зміна поки пошук лежить","price":999.00}'

# запис outbox лишається НЕобробленим (processed=false) — нічого не загублено:
docker exec -it amazonua-postgres psql -U amazonua -d catalog \
  -c "SELECT id, type, processed FROM outbox WHERE processed = false;"

# підніми search-service знову — на наступному тику cron сам доправить зміну,
# і запис стане processed = true (повтор при збої).
```

## 7. Внутрішній API search-service (зазвичай кличе лише cron)

```bash
# (пере)індексувати картку вручну
curl -X PUT http://localhost:8081/internal/index \
  -H "Content-Type: application/json" \
  -d '{"id":"100","name":"Ручна картка","description":"demo",
       "category":"Аудіо","price":10.00,"imageUrl":"/i.svg"}'   # 204

curl "http://localhost:8081/api/search?q=ручна"                 # знайде

curl -X DELETE http://localhost:8081/internal/index/100         # 204 (зняти з індексу)
```
