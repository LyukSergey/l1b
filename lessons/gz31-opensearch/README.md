# Заняття 3.1. Повнотекстовий пошук із OpenSearch (частина 1 — основи)

**Дисципліна:** Розробка застосунків на Spring Boot
**Модуль 3:** Пошук (OpenSearch), мікросервіси, Redis + Google, Docker, Security
**Тип заняття:** групове (2 год)

## Передумови

Заняття продовжує Модуль 2. Передбачається, що ви знайомі з повнотекстовим пошуком PostgreSQL
(`tsvector`/`tsquery`, `@@`, `ts_rank`, GIN-індекс — заняття 2.4), багатошаровою структурою
(`domain`/`repository`/`service`/`web`) з інверсією залежностей, запуском сховищ у Docker та
інтеграційними тестами на Testcontainers. Код цього заняття — приріст до застосунку 2.4.

## Навчальні результати

Після заняття студент здатен:

1. пояснити, що таке пошуковий рушій **OpenSearch** і які поняття він використовує — **індекс**,
   **документ**, **mapping**, **аналізатор** (токенізація, нормалізація), **інвертований індекс**;
2. запустити OpenSearch у Docker і підключитися до нього з застосунку офіційним Java-клієнтом;
3. заіндексувати дані (товари) і виконати повнотекстовий пошук запитом `match`/`multi_match`
   з ранжуванням за релевантністю;
4. пояснити, чому OpenSearch — **окреме сховище**, і чому дані між ним і основною БД треба
   **синхронізувати**;
5. чесно порівняти **Postgres FTS та OpenSearch** і сказати, **коли достатньо Postgres FTS,
   а коли потрібен OpenSearch**.

Матеріал спирається на офіційну документацію OpenSearch та Spring (див. «Джерела»).

---

## 1. Навіщо окремий пошуковий рушій

Повнотекстовий пошук PostgreSQL (заняття 2.4) добре працює на помірних обсягах: `tsvector`,
оператор `@@`, ранжування `ts_rank`, GIN-індекс. Але коли товарів дуже багато, а від пошуку
хочуть якісної релевантності, підсвітки збігів, автодоповнення й агрегацій (фасетів), реляційна
БД для цього не призначена. Для таких задач існують спеціалізовані **пошукові рушії** —
**OpenSearch** [1] (форк Elasticsearch з відкритим кодом).

Головна ідея: пошук виносять в **окреме сховище**, оптимізоване саме під текстовий пошук.
Ціна — дані доводиться **тримати в двох місцях** і синхронізувати (про це — Модуль 3, заняття 3.2).

---

## 2. Поняття OpenSearch

OpenSearch зберігає дані як **документи** — записи у форматі JSON. Документи групуються в
**індекс** — приблизний аналог таблиці в реляційній БД (набір однотипних документів). Структуру
полів документа описує **mapping** (які поля є та якого вони типу) — його можна задати явно або
дозволити рушію визначити типи автоматично [2].

Швидкий пошук за словами забезпечує **інвертований індекс**.

![Інвертований індекс](./media/inverted-index.svg)

- **Інвертований індекс** зберігає зв'язок **слово (термін) → список документів, де воно є**
  (а не «документ → його слова»). Коли приходить запит, рушій одразу бере зі слова готовий
  список документів, а не перебирає всі — тому пошук швидкий навіть на мільйонах записів.
- Перш ніж текст потрапить до індексу, він проходить **аналіз (analysis)**: **аналізатор**
  розбиває текст на **токени** (слова) — це **токенізація** — і нормалізує їх (регістр, форми).
  Завдяки цьому «Навушники» і «навушник» зводяться до спільного терміна й знаходять одне одного.
  Це та сама ідея, що й у `to_tsvector` Postgres, але рушій дає більше готових аналізаторів під
  різні мови й сценарії.

---

## 3. Запуск OpenSearch у Docker

OpenSearch піднімаємо окремим сервісом у `docker-compose.yml` поряд із PostgreSQL і MongoDB.
Для навчання беремо один вузол (`discovery.type=single-node`) і **вимикаємо плагін безпеки**
(`DISABLE_SECURITY_PLUGIN=true`) — тоді підключення йде простим HTTP без логіна/паролю. **У
промисловому середовищі безпеку не вимикають.**

```yaml
opensearch:
  image: opensearchproject/opensearch:2.17.1
  environment:
    - discovery.type=single-node
    - DISABLE_SECURITY_PLUGIN=true
    - "OPENSEARCH_JAVA_OPTS=-Xms512m -Xmx512m"
  ports:
    - "9200:9200"
```

Перевірити, що рушій живий: `curl http://localhost:9200/_cluster/health`.

---

## 4. Підключення зі Spring Boot

Інтеграцію робимо **офіційним Java-клієнтом OpenSearch** `opensearch-java` [3] (а не через
Spring Data) — щоб працювати напряму з API рушія й бачити механіку. Залежність (`pom.xml`):

```xml
<dependency>
    <groupId>org.opensearch.client</groupId>
    <artifactId>opensearch-java</artifactId>
    <version>2.25.0</version>
</dependency>
```

Клієнт — це біна `OpenSearchClient` поверх HTTP-транспорту. Створюємо її у
[`OpenSearchConfig`](../../amazonua-gz31/src/main/java/com/ua/amazonua/config/OpenSearchConfig.java) [3]:

```java
HttpHost host = new HttpHost(scheme, host, port);          // http://localhost:9200
OpenSearchTransport transport = ApacheHttpClient5TransportBuilder.builder(host).build();
return new OpenSearchClient(transport);
```

Біна створюється лише коли `amazonua.opensearch.enabled=true` (за замовчуванням так). Якщо
OpenSearch вимкнено, активується заглушка
[`NoOpProductSearchIndex`](../../amazonua-gz31/src/main/java/com/ua/amazonua/search/NoOpProductSearchIndex.java),
і застосунок працює без рушія — зручно для тестів інших шарів.

---

## 5. Шар пошуку в застосунку (ПОРТ + адаптер)

Пошуковий індекс підключаємо тим самим принципом інверсії залежностей, що й сховища: сервіс
залежить від **інтерфейсу**
[`ProductSearchIndex`](../../amazonua-gz31/src/main/java/com/ua/amazonua/search/ProductSearchIndex.java)
(порт), а реалізація
[`OpenSearchProductIndex`](../../amazonua-gz31/src/main/java/com/ua/amazonua/search/opensearch/OpenSearchProductIndex.java)
(адаптер) делегує офіційному клієнту. Так рушій можна підмінити (реальний OpenSearch ↔ заглушка),
не змінюючи сервіс/контролер.

![Як працює пошук через OpenSearch](./media/index-search-flow.svg)

### 5.1. Індексування документів

Товар перетворюємо на
[`ProductDocument`](../../amazonua-gz31/src/main/java/com/ua/amazonua/search/opensearch/ProductDocument.java)
(лише потрібні поля) і кладемо в індекс `products` [3]:

```java
client.index(i -> i.index("products").id(doc.id()).document(doc).refresh(Refresh.True));
```

`refresh(Refresh.True)` робить документ одразу видимим для пошуку — зручно для навчання (у проді
це дорого, зазвичай спираються на періодичний refresh рушія). Наявні (seed) товари індексуються
при старті застосунку
([`OpenSearchIndexRunner`](../../amazonua-gz31/src/main/java/com/ua/amazonua/config/OpenSearchIndexRunner.java)),
а нові/змінені — одразу у сервісі при `create`/`update`.

### 5.2. Пошук запитом `multi_match`

Шукаємо той самий запит одразу в кількох полях (`name` і `description`) запитом `multi_match`;
рушій сам токенізує текст, знаходить збіги й ранжує за релевантністю (`_score`) [3]:

```java
SearchResponse<ProductDocument> response = client.search(s -> s
        .index("products")
        .query(q -> q.multiMatch(m -> m.query(query).fields("name", "description"))),
        ProductDocument.class);
// response.hits().hits() → документи у порядку спадання релевантності
```

Адаптер повертає **id товарів** у порядку релевантності; за цими id сервіс дістає актуальні
картки з PostgreSQL (джерело правди) і **зберігає порядок** рушія.

### 5.3. Ендпоінт

Пошук додано в наявний ендпоінт із перемиканням режиму
([`ProductController`](../../amazonua-gz31/src/main/java/com/ua/amazonua/web/ProductController.java)):

```
GET /api/products/search?q=...&mode=fts          # Postgres FTS (за словами), з 2.4
GET /api/products/search?q=...&mode=vector       # pgvector (за змістом), з 2.4
GET /api/products/search?q=...&mode=opensearch   # рушій OpenSearch, це заняття
```

---

## 6. Postgres FTS vs OpenSearch: коли що брати

![Postgres FTS vs OpenSearch](./media/opensearch-vs-fts.svg)

| | Postgres FTS | OpenSearch |
|---|---|---|
| **Де живе пошук** | у самій БД (один стор) | окремий рушій (окреме сховище) |
| **Релевантність/масштаб** | достатня на помірних обсягах | краща; розрахований на великі обсяги |
| **Підсвітка, агрегації, автодоповнення** | обмежено/вручну | з коробки |
| **Узгодженість даних** | завжди (один стор) | треба **синхронізувати** (копія даних) |
| **Інфраструктура** | проста (вже є Postgres) | складніша (ще один сервіс) |
| **Транзакції** | так | ні (пошуковий рушій) |

**Коли достатньо Postgres FTS:** звичайний пошук товарів за назвою/описом, помірні обсяги, не
потрібні складні фасети/підсвітка — не варто ускладнювати систему ще одним сховищем.

**Коли потрібен OpenSearch:** великі обсяги, висока якість релевантності, підсвітка збігів,
автодоповнення, агрегації/фасети, навантажений пошук. Ціна — окреме сховище, яке треба тримати
узгодженим із БД (саме це розбиратимемо на занятті 3.2: синхронізація через outbox + cron).

---

## 7. Клієнтська частина

На головній сторінці біля рядка пошуку — **перемикач режиму** з трьома кнопками: **«слова
(FTS)»**, **«за змістом (pgvector)»** і **«рушій (OpenSearch)»**. Активний режим підсвічено;
при перемиканні поточний запит одразу виконується в новому режимі, а поряд із заголовком
результатів показано мітку режиму. Запит іде на той самий `GET /api/products/search` із
відповідним `mode` (`amazonua-ui-gz31/src/api.js`).

---

## 8. Тестування

Інтеграційний тест пошуку
([`OpenSearchProductSearchIntegrationTest`](../../amazonua-gz31/src/test/java/com/ua/amazonua/web/OpenSearchProductSearchIntegrationTest.java))
піднімає **реальний OpenSearch** у контейнері (Testcontainers [4]) разом із Postgres і Mongo й
перевіряє наскрізний шлях: створили товар → він заіндексувався → пошук `mode=opensearch`
знаходить його за словом із назви та за словом з опису. Тест **автономний**: перед кожним
методом БД очищається, товари створюються через API.

Решта інтеграційних тестів OpenSearch **не піднімають** (у базовому класі
[`AbstractIntegrationTest`](../../amazonua-gz31/src/test/java/com/ua/amazonua/AbstractIntegrationTest.java)
встановлено `amazonua.opensearch.enabled=false` → працює заглушка), щоб не стартувати важкий
контейнер пошуку там, де він не потрібен. Unit-тест сервісу перевіряє, що пошук зберігає порядок
релевантності рушія й що товар індексується при створенні (пошуковий індекс замокано).

---

## 9. Запуск і перевірка

### Вимоги до середовища

**Spring Boot 3.4.13**, **Java 21**, запущений **Docker** (PostgreSQL + MongoDB + OpenSearch).
Тести запускайте **під JDK 21** — під новішою JDK Mockito падає:
```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)    # macOS
```

### Підняти сховища й застосунок

```bash
cd amazonua-gz31
docker compose up -d          # PostgreSQL + MongoDB + OpenSearch
./mvnw spring-boot:run
```

Перевірка (три режими того самого ендпоінта):
```bash
curl "http://localhost:8080/api/products/search?q=навушники&mode=opensearch"
curl "http://localhost:8080/api/products/search?q=навушники&mode=fts"
```

### Запустити без OpenSearch

Якщо не хочете піднімати рушій — вимкніть інтеграцію (працюватиме заглушка, режим `opensearch`
повертатиме порожньо):
```bash
AMAZONUA_OPENSEARCH_ENABLED=false ./mvnw spring-boot:run
```

### Тести (Postgres + Mongo + OpenSearch через Testcontainers)

```bash
cd amazonua-gz31
JAVA_HOME="$(/usr/libexec/java_home -v 21)" ./mvnw test
```

> Потрібен запущений Docker. На Rancher Desktop Ryuk вимкнено на рівні проєкту (`pom.xml`) —
> при `kill -9` контейнери можуть лишитися, чистити вручну. Перший прогін завантажує образ
> OpenSearch — трохи довше.

### Порт 8080 уже зайнято

macOS/Linux: `lsof -i :8080` і `kill $(lsof -t -i :8080)`.
Windows: `netstat -ano | findstr :8080` → `taskkill /PID <PID> /F`. Або інший порт через
`--server.port=8081`.

---

## 10. Завдання для самостійної роботи

Самостійна робота — продовження **власного проєкту**: заіндексувати свою сутність в OpenSearch
і зробити ендпоінт пошуку. Повна покрокова інструкція — в окремому файлі:

**→ [`gz31_student_task.md`](./gz31_student_task.md)**

Коротко очікуваний результат:
1. OpenSearch піднято у Docker; підключено `opensearch-java`.
2. Своя сутність індексується; ендпоінт пошуку `match`/`multi_match` із релевантністю.
3. У README — таблиця «Postgres FTS vs OpenSearch: коли що».

---

## Джерела

1. OpenSearch Documentation. *About OpenSearch / Getting started (search engine, index, document).* https://docs.opensearch.org/latest/getting-started/intro/
2. OpenSearch Documentation. *Mappings and field types.* https://docs.opensearch.org/latest/field-types/
3. OpenSearch Documentation. *OpenSearch Java client (opensearch-java): building the client, indexing, search/match.* https://docs.opensearch.org/latest/clients/java/
4. Spring Boot Documentation. *Testcontainers for integration testing.* https://docs.spring.io/spring-boot/reference/testing/testcontainers.html
