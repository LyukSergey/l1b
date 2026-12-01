# Самостійна робота до заняття 3.1 — пошук власної сутності через OpenSearch

Робота виконується у **власному проєкті** (власний репозиторій), на **власній предметній
області**. Наскрізний приклад тут — **книгарня** (сутність `Book`); ви робите те саме для своєї
сутності з ВАШИМИ полями. Готового коду рішення немає — лише орієнтири, анотації та скелети.

## Мета

Заіндексувати власну сутність у пошуковому рушії **OpenSearch** і зробити ендпоінт
повнотекстового пошуку (`match`/`multi_match`) з ранжуванням за релевантністю. Зрозуміти, що
OpenSearch — **окреме сховище**, і пояснити, **коли достатньо Postgres FTS, а коли потрібен
OpenSearch**. Лише backend.

## Бали

Заняття **3/1 (ГЗ)** — максимум **4 бали**.

Бали виставляються за результатами **усного опитування викладача** — **4 питання по 1 балу**
за кожне. Питання стосуються **пройденого на занятті матеріалу та цієї самостійної роботи**,
наприклад: що таке індекс, документ та інвертований індекс в OpenSearch; що робить аналізатор
(токенізація, нормалізація) і навіщо; як влаштовано запит `match`/`multi_match` і за чим рушій
ранжує результати; чому OpenSearch — окреме сховище й що означає потреба синхронізації з БД;
коли достатньо Postgres FTS, а коли варто взяти OpenSearch.

## Цільовий результат

![Класи для пошуку OpenSearch (книгарня)](./media-student/class-diagram.svg)

## Що здати

1. OpenSearch піднято у Docker (сервіс у вашому `docker-compose.yml`).
2. Підключено офіційний клієнт `opensearch-java`; є біна `OpenSearchClient`.
3. Ваша сутність індексується (при старті + при create/update).
4. Ендпоінт пошуку `/search?q=...` повертає знайдені записи у порядку релевантності.
5. У `README` вашого проєкту — таблиця **«Postgres FTS vs OpenSearch: коли що»**.

## Критерії

- Пошук знаходить **за словом** із тексту (назва/опис), а не лише за точним підрядком.
- OpenSearch — **окремий** сервіс; записи треба заіндексувати, перш ніж вони знаходяться.
- Збережено інверсію залежностей: сервіс залежить від **інтерфейса** пошукового індексу,
  реалізація — окремий адаптер поверх клієнта.
- Предметна область **власна** (поля документа відрізняються від еталона).

---

## Покрокові завдання

### Крок 1. Підняти OpenSearch у Docker

ПІДКАЗКА: додайте сервіс у ваш `docker-compose.yml` (для навчання — один вузол, безпеку вимкнено):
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
Перевірка: `curl http://localhost:9200/_cluster/health`.

### Крок 2. Підключити клієнт і створити біну

ПІДКАЗКА: у `pom.xml` додайте `org.opensearch.client:opensearch-java` (версія 2.x, напр.
`2.25.0`). Оскільки клас `HttpHost` потрібен у коді, додайте також `org.apache.httpcomponents.core5:httpcore5`
(opensearch-java тягне його лише як runtime). У `@Configuration` створіть біну:
```java
HttpHost host = new HttpHost("http", "localhost", 9200);
OpenSearchTransport transport = ApacheHttpClient5TransportBuilder.builder(host).build();
return new OpenSearchClient(transport);
```
Адресу винесіть у `application.yaml` (host/port/scheme), щоб не «зашивати» в код.

### Крок 3. Порт + документ (інверсія залежностей)

ПІДКАЗКА: заведіть **інтерфейс** пошукового індексу (напр. `BookSearchIndex`) з методами
`index(Book)` і `search(String q): List<Long>`. Окремо — **документ** (`BookDocument`): лише
поля, потрібні для пошуку/картки (id, назва, автор, опис). Сервіс залежить від ІНТЕРФЕЙСА —
не від OpenSearch напряму.

### Крок 4. Адаптер поверх OpenSearch-клієнта

ПІДКАЗКА: реалізація інтерфейса (`OpenSearchBookIndex`) делегує клієнту:
- створити індекс, якщо його немає: `client.indices().exists(...)` → `client.indices().create(...)`;
- заіндексувати документ: `client.index(i -> i.index("books").id(id).document(doc).refresh(Refresh.True))`;
- пошук `multi_match` по кількох полях:
  ```java
  client.search(s -> s.index("books")
          .query(q -> q.multiMatch(m -> m.query(query).fields("title", "description"))),
      BookDocument.class);
  ```
  з відповіді візьміть `response.hits().hits()` → `hit.source()` → id (у порядку релевантності).

### Крок 5. Заповнити індекс і зв'язати із сервісом

ПІДКАЗКА:
- при старті застосунку заіндексуйте всі наявні записи (`ApplicationRunner`, що бере
  `repository.findAll()` і викликає `index(...)` для кожного);
- у сервісі в `create`/`update` додайте виклик `searchIndex.index(saved)`;
- додайте метод `searchExternal(q)`: узяти id з `searchIndex.search(q)`, за ними дістати записи
  з вашої БД і повернути у ТОМУ Ж порядку (порядок релевантності рушія).

### Крок 6. Ендпоінт пошуку

ПІДКАЗКА: додайте `GET /api/books/search?q=...` (сталий сегмент — ПЕРЕД `/{id}`). За бажанням —
режим, як в еталоні (`?mode=opensearch`). Перевірте `curl`-ом, що пошук знаходить за словом із
назви й з опису.

### Крок 7. Порівняння в README

Додайте у ваш `README` таблицю **«Postgres FTS vs OpenSearch: коли що»** (де живе пошук,
релевантність/масштаб, підсвітка/агрегації, узгодженість даних, складність інфраструктури) і
2–3 речення: для вашої предметної області чого наразі достатньо — Postgres FTS чи OpenSearch.

---

## Самоперевірка (curl)

```bash
curl http://localhost:9200/_cluster/health              # рушій живий
curl "http://localhost:9200/books/_count"               # є документи в індексі
curl "http://localhost:8080/api/books/search?q=<слово>" # пошук знаходить за словом
```

## Джерела

1. OpenSearch Documentation. *Getting started (index, document, search engine).* https://docs.opensearch.org/latest/getting-started/intro/
2. OpenSearch Documentation. *OpenSearch Java client (opensearch-java).* https://docs.opensearch.org/latest/clients/java/
