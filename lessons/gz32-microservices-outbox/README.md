# Заняття 3.2. Два мікросервіси та синхронізація даних через outbox + cron

**Дисципліна:** Розробка застосунків на Spring Boot
**Модуль 3:** Пошук (OpenSearch), мікросервіси, Redis + Google, Docker, Security
**Тип заняття:** групове (2 год)

## Передумови

Заняття спирається на 3.1 (OpenSearch: індекс, документи, `match`-пошук) і Модуль 2
(PostgreSQL через JPA + Liquibase, MongoDB, polyglot persistence, Testcontainers). Передбачається
знайомство з багатошаровою структурою та інверсією залежностей.

## Навчальні результати

Після заняття студент здатен:

1. пояснити, навіщо застосунок розділяють на **мікросервіси**, і де проходить межа між
   `catalog-service` і `search-service`;
2. пояснити, чому дані в кожному сервісі **власні** й чому їх доводиться **синхронізувати**;
3. описати патерн **transactional outbox**: навіщо писати подію в ту саму транзакцію, що й зміну;
4. реалізувати **доставку без брокера** — періодичну задачу (`@Scheduled` cron), що читає outbox
   і застосовує зміни до іншого сервіса;
5. пояснити чесні властивості підходу: **eventual consistency**, **ідемпотентність**, **повтор
   при збої** — і коли натомість потрібен брокер повідомлень.

Матеріал спирається на офіційну документацію Spring та загальновизнане джерело з патерну outbox
(див. «Джерела»).

---

## 1. Навіщо два сервіси

На занятті 3.1 усе жило в одному застосунку: і каталог (Postgres + Mongo), і пошук (OpenSearch).
Це просто, але має межі: пошук і каталог навантажуються та масштабуються по-різному, мають різні
вимоги й цикл розробки. Тому їх **розділяють на окремі сервіси** — кожен відповідає за своє.

![Два мікросервіси AmazonUA](./media/two-services.svg)

- **catalog-service** (`:8080`) — **джерело правди** про товари: деталі товару в **PostgreSQL**,
  коментарі в **MongoDB**. Дає CRUD деталей і коментарів.
- **search-service** (`:8081`) — лише швидкий пошук карток в **OpenSearch**
  (`GET /api/search?q=...`). Своєї реляційної БД не має.

**Ключове правило мікросервісів:** кожен сервіс володіє **своїми** даними, і ніхто не лізе в
чужу БД безпосередньо — тільки через API сервіса. Тому в search-service лежить **копія** потрібних
полів товару (картка), і цю копію треба тримати в актуальному стані, коли товар змінюється в
catalog-service. Це і є **синхронізація даних між сервісами**.

---

## 2. Проблема: як надійно синхронізувати два сховища

Наївний варіант: у момент зміни товару catalog одразу викликає search-service по HTTP
(«переіндексуй»). Проблема — **два окремі записи в два різні місця** (своя БД + чужий сервіс)
без спільної транзакції:

- якщо запис у свою БД пройшов, а виклик search-service впав (мережа/сервіс лежить) — дані
  розійшлися: у каталозі новий опис, у пошуку старий, і про це ніхто не дізнається;
- транзакції PostgreSQL **не поширюються** на HTTP-виклик іншого сервіса.

Потрібен механізм, що **гарантує**: якщо зміну товару збережено, то її рано чи пізно **буде
доправлено** в пошук. Класичне рішення — патерн **transactional outbox** [3].

---

## 3. Патерн transactional outbox

Ідея: замість того щоб одразу кликати інший сервіс, ми **в тій самій транзакції**, що змінює
товар, додаємо запис у допоміжну таблицю **`outbox`** («що саме змінилось»). А окрема задача
згодом читає ці записи й доправляє їх адресату.

![Transactional outbox + cron](./media/outbox-flow.svg)

**Крок 1 — одна транзакція.** `catalog-service` у методі `@Transactional` і зберігає товар, і
додає запис outbox. Оскільки це **одна транзакція PostgreSQL**, вони атомарні: або збережено й
товар, і подію, або нічого. Подія не загубиться й «фантомної» події без товару не буде
([`ProductServiceImpl`](../../amazonua-gz32/catalog-service/src/main/java/com/ua/catalog/service/ProductServiceImpl.java)):

```java
@Transactional
public ProductDto create(ProductRequest request) {
    Product saved = products.save(mapper.toDomain(request));
    enqueueIndex(saved);   // INSERT у outbox — у ТІЙ САМІЙ транзакції
    return mapper.toDto(saved);
}
```

Запис outbox містить тип події (`INDEX` — переіндексувати, `DELETE` — зняти картку), id товару
та **знімок** потрібних полів у форматі JSON
([`OutboxEvent`](../../amazonua-gz32/catalog-service/src/main/java/com/ua/catalog/domain/OutboxEvent.java)).

**Крок 2 — cron читає.** Періодична задача бере необроблені записи (`processed = false`) у порядку
появи. Детальніше — розділ 4.

**Крок 3 — доставка.** Для кожного запису задача викликає внутрішній API search-service
(`PUT /internal/index` або `DELETE /internal/index/{id}`), той оновлює індекс OpenSearch.

**Крок 4 — позначити оброблене.** Лише **після успішної** доставки запис позначається
`processed = true`. Якщо доставка впала — запис лишається необробленим і спробується знову.

---

## 4. Доставка без брокера: `@Scheduled` cron

Доставку робить **периодична задача** всередині catalog-service — без Kafka/RabbitMQ. Підтримку
`@Scheduled` вмикає анотація **`@EnableScheduling`** на `@Configuration`-класі — вона «вмикає
виявлення анотацій `@Scheduled` на бінах» [1] (у нас — на головному класі застосунку).

Задача
([`OutboxRelay`](../../amazonua-gz32/catalog-service/src/main/java/com/ua/catalog/sync/OutboxRelay.java)):

```java
@Scheduled(fixedDelayString = "${outbox.relay.delay-ms:5000}")
@Transactional
public void relay() {
    for (OutboxEvent event : outbox.findByProcessedFalseOrderByIdAsc()) {
        try {
            deliver(event);              // HTTP → search-service
            event.setProcessed(true);    // успіх → позначаємо обробленим
        } catch (RuntimeException ex) {
            // search-service недоступний → лишаємо необробленим, повтор на наступному тику
        }
    }
}
```

**`fixedDelay`** означає, що період відлічується «від часу **завершення** попереднього
виконання» (на відміну від `fixedRate`, що міряє «між **стартами** виконань») [1]. Для доставки
`fixedDelay` зручніший: наступний прогін не почнеться, доки не завершився попередній.

HTTP-виклик робить окремий клієнт
([`HttpSearchIndexClient`](../../amazonua-gz32/catalog-service/src/main/java/com/ua/catalog/sync/HttpSearchIndexClient.java))
через `RestClient`; він схований за інтерфейсом
[`SearchIndexClient`](../../amazonua-gz32/catalog-service/src/main/java/com/ua/catalog/sync/SearchIndexClient.java)
(DIP — у тестах підміняємо заглушкою).

---

## 5. Чесні властивості підходу

Цей механізм простий, але має компроміси — їх треба розуміти.

- **Eventual consistency (поступова узгодженість).** Між зміною товару і оновленням пошуку є
  затримка — до одного періоду задачі (у нас ~5 с). Якийсь час каталог і пошук показують різне.
  Для пошуку товарів це прийнятно; для грошових операцій — ні.
- **Ідемпотентність.** Доставка може повторитися (напр. збій стався **після** виклику, але до
  позначки `processed`). Тому внутрішні ендпоінти search-service **ідемпотентні**: `PUT` індексації
  за тим самим id дає той самий стан індексу, повторний `DELETE` нешкідливий. Повторна доставка
  не псує дані.
- **Повтор при збої.** Якщо search-service лежить, записи просто накопичуються як необроблені й
  доправляться, щойно він підніметься. Нічого не губиться.
- **Порядок.** Записи обробляємо за `id` (порядок появи), щоб зміни застосовувались у тій
  послідовності, в якій сталися.

**Чому це простіше за брокер** (Kafka/RabbitMQ): не треба піднімати й супроводжувати окрему
інфраструктуру — достатньо таблиці в БД, яка вже є. **Коли потрібен брокер:** велика кількість
подій, кілька різних споживачів, потреба в високій пропускній здатності чи складніших гарантіях
доставки — усього, чого періодичне опитування таблиці не дає.

---

## 6. search-service: внутрішній API індексації

search-service має дві групи ендпоінтів:

- **публічний пошук** — `GET /api/search?q=...`
  ([`SearchController`](../../amazonua-gz32/search-service/src/main/java/com/ua/search/web/SearchController.java));
- **внутрішній** API індексації, який кличе лише cron catalog-service
  ([`InternalIndexController`](../../amazonua-gz32/search-service/src/main/java/com/ua/search/web/InternalIndexController.java)):
  `PUT /internal/index` (переіндексувати картку) і `DELETE /internal/index/{id}` (зняти картку).

`PUT` обрано свідомо — операція **ідемпотентна**: повторний виклик із тими самими даними дає той
самий стан. Пошук виконується тим самим прийомом, що й на 3.1 — `match_bool_prefix` по полях
`name` і `description` (знаходить і за неповним словом), з ранжуванням за релевантністю [2].

---

## 7. Тестування

Обидва сервіси покрито інтеграційними тестами на Testcontainers [4] (реальні БД у контейнерах),
усі **автономні** (чистий старт + кожен тест готує свої дані).

- **catalog-service** (Postgres + Mongo; клієнт search-service **замокано**, щоб перевіряти лише
  логіку outbox):
  [`OutboxSyncIntegrationTest`](../../amazonua-gz32/catalog-service/src/test/java/com/ua/catalog/OutboxSyncIntegrationTest.java)
  — створення товару пише запис `INDEX` в outbox у тій самій транзакції; видалення пише `DELETE`;
  `relay()` доправляє й позначає оброблене; при збої доставки запис лишається для повтору.
  [`CatalogApiIntegrationTest`](../../amazonua-gz32/catalog-service/src/test/java/com/ua/catalog/CatalogApiIntegrationTest.java)
  — CRUD товарів, коментарі (Mongo), `404` на коментар до неіснуючого товару, `400` на невалідні дані.
- **search-service** (реальний OpenSearch):
  [`SearchServiceIntegrationTest`](../../amazonua-gz32/search-service/src/test/java/com/ua/search/SearchServiceIntegrationTest.java)
  — заіндексована через `/internal/index` картка знаходиться пошуком (зокрема за префіксом), а
  після `DELETE` зникає з результатів.

---

## 8. Запуск і перевірка

### Вимоги до середовища

**Spring Boot 3.4.13**, **Java 21**, запущений **Docker** (PostgreSQL + MongoDB + OpenSearch).
Тести запускайте **під JDK 21** — під новішою JDK Mockito падає:
```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)    # macOS
```

### Структура проєкту (multi-module Maven)

`amazonua-gz32/` — це **батьківський Maven-проєкт** (`packaging=pom`), а обидва сервіси —
його **модулі**:

```
amazonua-gz32/
├── pom.xml              ← батьківський (parent): спільні версії залежностей + конфіг плагінів
├── mvnw                 ← один Maven-wrapper на весь проєкт (запускаємо звідси)
├── docker-compose.yml
├── catalog-service/     ← модуль (parent = amazonua-gz32)
└── search-service/      ← модуль (parent = amazonua-gz32)
```

Одна команда з кореня збирає/тестує обидва модулі (reactor). Кожен сервіс лишається окремим
Spring Boot застосунком — поділ на мікросервіси від цього не зникає; multi-module лише спрощує
збірку й тримає версії залежностей в одному місці.

### Підняти інфраструктуру і обидва сервіси

```bash
cd amazonua-gz32
docker compose up -d                      # Postgres + Mongo + OpenSearch

# у двох окремих терміналах — кожен сервіс запускаємо з КОРЕНЯ через -pl (вибір модуля):
./mvnw -pl catalog-service spring-boot:run     # :8080
./mvnw -pl search-service  spring-boot:run     # :8081
```

Після старту catalog-service засіває кілька товарів і пише на них записи outbox; за кілька секунд
cron доправить їх у search-service, і пошук почне їх знаходити. Повний сценарій демонстрації
синхронізації — у [`requests.md`](./requests.md).

### Клієнтська частина (UI)

UI — той самий інтерфейс, що й на занятті 3/1, але налаштований на ДВА сервіси. Запити
розводить проксі Vite (`amazonua-ui-gz32/vite.config.js`): **пошук → search-service (:8081)**,
решта (товари, деталі, коментарі) → **catalog-service (:8080)**. У коді UI шляхи лишаються
відносними — проксі прозоро пересилає кожен у потрібний сервіс.

```bash
cd amazonua-gz32/amazonua-ui-gz32
npm install
npm run dev          # http://localhost:5173 (потрібні запущені обидва сервіси)
```

Наочна демонстрація eventual consistency: змініть/додайте товар у каталозі — у пошуку він
з'явиться (оновиться) за кілька секунд, коли cron доправить подію outbox у search-service.

### Тести (обидва модулі однією командою, через Testcontainers)

```bash
cd amazonua-gz32
JAVA_HOME="$(/usr/libexec/java_home -v 21)" ./mvnw test            # обидва модулі (reactor)
# або один модуль:
JAVA_HOME="$(/usr/libexec/java_home -v 21)" ./mvnw -pl search-service test
```

> Потрібен запущений Docker. На Rancher Desktop Ryuk вимкнено на рівні проєкту (у батьківському
> `pom.xml`) — при `kill -9` контейнери можуть лишитися, чистити вручну. Перший прогін тягне образ OpenSearch.

### Порт зайнято

macOS/Linux: `lsof -i :8080` (чи `:8081`) і `kill $(lsof -t -i :8080)`.
Windows: `netstat -ano | findstr :8080` → `taskkill /PID <PID> /F`.
Або інший порт: `./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8090`.

---

## 9. Завдання для самостійної роботи

Самостійна робота готує до практичного 3.3: для **власного проєкту** спроєктувати поділ на два
сервіси й таблицю outbox. Повна інструкція — в окремому файлі:

**→ [`gz32_student_task.md`](./gz32_student_task.md)**

Коротко очікуваний результат:
1. Схема поділу власного застосунку на `catalog`-подібний і `search`-подібний сервіси.
2. Структура таблиці `outbox` для вашої сутності (які поля, що в payload, як cron їх обробляє).
3. Короткий опис, де у вашому випадку доречна eventual consistency, а де — ні.

---

## Джерела

1. Spring Framework Documentation. *Task Execution and Scheduling — @Scheduled, @EnableScheduling, fixedDelay vs fixedRate.* https://docs.spring.io/spring-framework/reference/integration/scheduling.html
2. OpenSearch Documentation. *OpenSearch Java client (opensearch-java): indexing, search/match.* https://docs.opensearch.org/latest/clients/java/
3. Chris Richardson. *Pattern: Transactional outbox (microservices.io).* https://microservices.io/patterns/data/transactional-outbox.html
4. Spring Boot Documentation. *Testcontainers for integration testing.* https://docs.spring.io/spring-boot/reference/testing/testcontainers.html
