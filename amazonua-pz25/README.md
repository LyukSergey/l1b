# Практичне заняття 2.5 — Складні запити, пагінація і пошук власної моделі

**Дисципліна:** Розробка застосунків на Spring Boot
**Модуль 2:** Робота з базами даних
**Тип заняття:** практичне (2 год)

## Мета

Довести **власний каталог** (сутність, яку ви ведете з Модуля 1 і перенесли в PostgreSQL на
практичному 2.3) до повного вигляду: **пагінація + сортування**, **повнотекстовий пошук**
(за патерном заняття 2.4) і **фільтр за полем**. Покрити шар репозиторію **тестами на рівні
бази даних** — зріз `@DataJpaTest` проти реального PostgreSQL через Testcontainers. Лише
backend, у **власному репозиторії**.

## Бали

Заняття **2/5 (ПЗ)** — максимум **7 балів**.

Бали виставляються за результатами **усного опитування викладача** — **7 питань по 1 балу**
за кожне. Питання стосуються **пройденого на занятті матеріалу та виконаної практичної роботи**,
наприклад: що таке `Pageable`/`Page<T>` і як параметри `?page=&size=&sort=` перетворюються на
`Pageable`; чим повнотекстовий пошук (`tsvector`/`tsquery`, `@@`, `ts_rank`, GIN-індекс) кращий
за `LIKE`; навіщо нативний запит для FTS; як працюють похідні методи (derived queries) і `@Query`
для фільтра; що робить `@DataJpaTest` і навіщо `@AutoConfigureTestDatabase(replace = NONE)`; чому
тести репозиторію автономні; у чому полягає проблема N+1 і як її прибрати (`fetch join`/`@EntityGraph`).

## Передумови

- Виконано практичне 2.3: ваша сутність уже працює на **PostgreSQL** (БД у Docker), схема й
  стартові дані — через Liquibase, є пагінований ендпоінт `/page`.
- Переглянуто заняття 2.4 (повнотекстовий пошук PostgreSQL: `tsvector`, `tsquery`, `@@`,
  `ts_rank`, GIN-індекс, тригер) — цей практикум застосовує той самий підхід до **вашої**
  предметної області.
- Маєте запущений Docker (для Testcontainers) і JDK 21.

## Що здати

1. Пагінований і сортований перелік вашої сутності (`/page`, `?page=&size=&sort=`), що повертає
   сторінку карток із метаданими (`PageDto` поверх `Page<T>`).
2. **Повнотекстовий пошук** `/search?q=...`: міграція зі стовпцем `tsvector` + GIN-індекс +
   тригер; нативний запит із `@@` і сортуванням за `ts_rank`.
3. **Фільтр** за полем (похідний метод або `@Query` з опційним параметром).
4. **Тести репозиторію** на `@DataJpaTest` + Testcontainers — зелені й **автономні**.
5. У `requests.md` показано: дві різні сторінки переліку (`page=0` і `page=1`), пошук за словом,
   фільтр.

## Критерії

- Перелік віддає `Page<T>` з метаданими; сортування працює (`?sort=поле,desc`).
- Пошук знаходить **за словом** (а не підрядком) і ранжує за релевантністю; кілька слів у
  запиті звужують результат.
- Схема повністю під Liquibase; `ddl-auto: validate`; на чистій базі все створюється само.
- Тести репозиторію йдуть проти **реального** PostgreSQL (не вбудованої БД), автономні
  (чистять стан, кожен готує свої дані) і зелені.
- Предметна область **власна** (поля відрізняються від еталона).

## Цільовий результат

![Цільова структура (книгарня)](./media/target-structure.svg)

---

## Покрокові завдання

> Наскрізний приклад тут — **книгарня** (сутність `Book` із полем-зв'язком `author`). Ви робите
> те саме для **своєї** сутності. Код рішення не наводиться — лише орієнтири, анотації та
> скелети сигнатур.

### Крок 1. Пагінація і сортування (якщо ще не повного вигляду)

Якщо після 2.3 пагінація вже є — переконайтесь, що вона повна; якщо ні — додайте. Факти
(звірено з документацією Spring Data [1]):

- метод репозиторію приймає `Pageable` і повертає `Page<T>`; `Page` знає загальну кількість
  елементів і сторінок (робить додатковий count-запит), на відміну від `Slice`;
- контролер приймає `Pageable` параметром; Spring збирає його з параметрів запиту [2]:
  `page` (номер, з 0), `size`, `sort=поле,asc|desc` (кілька `sort` — для кількох полів).

Скелет (БЕЗ тіла — реалізуєте самі):
```java
// контролер — окремий ендпоінт /page
@GetMapping("/page")
PageDto<BookCardDto> page(Pageable pageable) { /* делегувати в сервіс, змапити вміст */ }
```

Назовні віддавайте власний вузький `PageDto` (`content`, `page`, `size`, `totalElements`,
`totalPages`), а не Spring-тип `Page` цілком — той самий принцип відокремлення контракту API,
що й зі звичайними DTO.

### Крок 2. Міграція повнотекстового пошуку (`tsvector` + GIN + тригер)

![Повнотекстовий пошук: що студент має отримати](./media/fts-flow.svg)

Додайте **новим** changeSet'ом Liquibase (не правкою вже застосованого — зламаєте checksum):

1. стовпець `search_vector` типу `tsvector`;
2. початкове заповнення з потрібних полів (напр. назва + опис/автор):
   ```sql
   UPDATE books SET search_vector =
     to_tsvector('simple', coalesce(title,'') || ' ' || coalesce(description,''));
   ```
3. **GIN-індекс** по стовпцю: `CREATE INDEX ... ON books USING GIN (search_vector);`
4. **тригер** `BEFORE INSERT OR UPDATE`, що перераховує `search_vector` з полів рядка (`NEW`),
   щоб вектор завжди відповідав поточному тексту.

ПІДКАЗКА щодо конфігурації: `'simple'` розбиває текст на слова без мовного стемінгу — найбезпечніше
для української (вбудованої мовної конфігурації для неї немає). Стовпець `search_vector` **не
мапте в `@Entity`** — це суто БД-колонка, інакше `ddl-auto: validate` її вимагатиме в сутності.

### Крок 3. Ендпоінт пошуку `/search` (нативний запит)

FTS виконують **нативним SQL** (`nativeQuery = true`) — у JPQL немає операторів повнотекстового
пошуку. Факти (звірено з документацією PostgreSQL [3]):

- `plainto_tsquery('simple', :q)` перетворює сирий текст користувача на `tsquery` (нормалізує
  слова й ставить між ними логічне «І»);
- оператор `@@` повертає `true`, якщо `tsvector` (документ) відповідає `tsquery` (запит);
- `ts_rank(...)` дає оцінку релевантності — за нею сортують результати.

Скелет (БЕЗ тіла):
```java
@Query(value = """
    SELECT * FROM books
    WHERE search_vector @@ plainto_tsquery('simple', :q)
    ORDER BY ts_rank(search_vector, plainto_tsquery('simple', :q)) DESC, id
    """, nativeQuery = true)
List<Book> searchFullText(@Param("q") String q);
```

Ендпоінт `/search` оголосіть **перед** `/{id}` у контролері (сталий сегмент — раніше за змінний).
Пройдіть тим самим ланцюгом: інтерфейс репозиторію → адаптер → сервіс → контролер.

### Крок 4. Фільтр за полем

Додайте фільтр (напр. за автором/категорією) одним зі способів:
- **похідний метод** (derived query): `Page<Book> findByAuthorNameContainingIgnoreCase(String a, Pageable p);`
- або **`@Query`** (JPQL) з умовою `(:param IS NULL OR ...)`, щоб параметр був опційним.

> УВАГА (граблі з 2.1): не обгортайте nullable-параметр у `LOWER/CONCAT` у JPQL на Postgres —
> будуйте wildcard-патерн (`"%"+q.toLowerCase()+"%"`) в адаптері, а в JPQL використовуйте
> `LIKE CAST(:pattern AS string)`.

### Крок 5. Тести репозиторію: `@DataJpaTest` + Testcontainers

Це головна тестова тема заняття — перевірити **запити** на рівні БД, не піднімаючи весь застосунок.

Факти (звірено з документацією Spring Boot [4]):
- **`@DataJpaTest`** призначений для тестування JPA: обмежує сканування бінами репозиторіїв і
  пов'язаними JPA-компонентами, **за замовчуванням конфігурує вбудовану БД у пам'яті**;
- за замовчуванням такі тести **транзакційні й відкочуються наприкінці кожного тесту** (ізоляція);
- щоб тестувати проти **реальної** БД (нашого PostgreSQL у контейнері), вбудовану БД треба
  вимкнути: **`@AutoConfigureTestDatabase(replace = Replace.NONE)`**;
- для роботи з сутностями в тесті є `TestEntityManager` (persist/flush/find) [4].

Скелет (БЕЗ тіла — реалізуєте самі):
```java
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // реальний Postgres
@Testcontainers
class BookRepositoryDataJpaTest {

    @Container @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired BookJpaRepository repository;

    @Test
    void search_findsByWord_notSubstring() { /* зберегти книги, шукати словом, перевірити */ }

    @Test
    void page_returnsRequestedSize() { /* зберегти 25, size=10 → 10 у вмісті, totalElements=25 */ }
}
```

Тести **автономні**: `@DataJpaTest` сам відкочує транзакцію після кожного тесту, тож кожен тест
**сам готує свої дані** (через `TestEntityManager`/репозиторій) і перевіряє **лише те, що створив**
— не покладається на стартовий сід і не припускає `id`. Додайте тест пагінації (розмір сторінки)
і тест пошуку (знаходить за словом, а не підрядком).

> Образ беріть `postgres:16-alpine` (не `postgres:16`): Debian-образ відхиляє стару назву поясу
> `Europe/Kiev`. Ryuk на Rancher вимикайте на рівні проєкту (`TESTCONTAINERS_RYUK_DISABLED=true`
> у surefire-плагіні) — див. нотатку в «Запуску».

---

## 🏠 Самостійна робота

### 1. Показати N+1 у логах SQL і прибрати

![Проблема N+1 і як її прибрати](./media/n-plus-one.svg)

Якщо ваша сутність має зв'язок (напр. `Book → Author`, `@ManyToOne`), перелік із лінивим
завантаженням породжує **N+1 запитів**: один на список + по одному на зв'язок кожного рядка.

#### Що таке «перший запит» (той самий «+1») і навіщо він

У формулі **«1 + N»** перша одиниця — це **початковий запит, що дістає сам список сутностей**
(без зв'язків). Коли сервіс просить перелік книг, Hibernate виконує один `SELECT` по таблиці
`books` і будує з рядків N об'єктів `Book`:

```sql
-- ПЕРШИЙ запит (той самий «+1»): лише таблиця books, БЕЗ авторів
SELECT b.id, b.title, b.author_id, b.price
FROM books b
ORDER BY b.id
LIMIT 20;          -- напр. сторінка з 20 книг
```

**Навіщо він потрібен:** це основна дія — «дай перелік книг». Без нього немає що показувати.
Проблема не в ньому самому, а в тому, **чого він НЕ робить**: він тягне лише стовпці таблиці
`books` (зокрема `author_id` — просто число), але **не** дані автора з таблиці `authors`. Поле
`author` у кожному `Book` — **лінивий (LAZY) проксі**: справжній рядок автора ще не завантажено.

Доки код не торкається автора — усе гаразд, запит один. Але щойно перелік починає **читати**
автора кожної книги (напр. маппер кладе `book.getAuthor().getName()` у картку), Hibernate для
**кожного** з N проксі довантажує автора **окремим** запитом:

```sql
-- далі — по ОДНОМУ такому на кожну з N книг (це і є «N»):
SELECT * FROM authors WHERE id = ?;   -- для книги 1
SELECT * FROM authors WHERE id = ?;   -- для книги 2
-- ... ще N−2 разів
```

Разом: **1** (список) **+ N** (автор кожного рядка) запитів. На сторінці з 20 книг це 21 звернення
до БД замість одного — кожне з мережевою затримкою, тож перелік помітно гальмує. Що більша
сторінка — то гірше. Саме цю картину (один `SELECT` по `books`, а слідом пачка однакових
`SELECT ... FROM authors WHERE id = ?`) ви й маєте **побачити в логах SQL**.

- Увімкніть лог SQL (`spring.jpa.show-sql: true` або логер Hibernate) і **продемонструйте**
  в логах, що на перелік із N записів іде 1 + N запитів (один по `books`, далі N по `authors`).
- Приберіть N+1: завантажте зв'язок **разом** зі списком. Факти (звірено з документацією
  Spring Data [5]): анотація **`@EntityGraph`** на методі репозиторію задає, які атрибути/зв'язки
  підвантажити — через `@NamedEntityGraph` або ad-hoc через `attributePaths`:
  ```java
  @EntityGraph(attributePaths = { "author" })
  Page<Book> findAll(Pageable pageable);
  ```

#### Що таке `attributePaths = { "author" }` і що воно робить

`attributePaths` — це **перелік полів сутності, які треба завантажити ОДРАЗОМ** із самим
записом (а не ліниво, окремими запитами потім). Рядки в ньому — це **назви полів у вашому
класі-сутності**, а не назви стовпців/таблиць у БД.

- `"author"` вказує на **поле** `private Author author;` у класі `Book` (той самий зв'язок
  `@ManyToOne`, що й породжував N+1). Тобто ви кажете Hibernate: «коли дістаєш книги —
  **підтягни заразом і автора кожної**».
- Hibernate перетворює це на **один** запит із `JOIN`: замість `SELECT ... FROM books`, а потім
  N окремих `SELECT ... FROM authors`, виходить одне звернення, що бере і книгу, і автора разом:
  ```sql
  SELECT b.*, a.*
  FROM books b
  LEFT JOIN authors a ON a.id = b.author_id
  ORDER BY b.id
  LIMIT 20;
  ```
  Тепер поле `author` кожної книги вже **заповнене** (не лінивий проксі), тож маппер читає
  `book.getAuthor().getName()` **без** додаткових запитів. N+1 зникає — лишається 1 запит.

Кілька полів перелічують через кому: `attributePaths = { "author", "tags" }` — підвантажить і
автора, і колекцію тегів разом зі списком. Вкладені шляхи задають через крапку:
`"author.country"` — підтягне ще й країну автора. **Беріть лише те, що справді треба показати**:
кожен шлях додає `JOIN`, а зайві `JOIN` роблять запит важчим.

> Назви в `attributePaths` мають **точно збігатися** з іменами полів Java-сутності (з урахуванням
> регістру). Помилка в назві поля — помилка конфігурації при старті, а не тихе ігнорування.

  (альтернатива — `JOIN FETCH` у `@Query`, що робить те саме явним SQL.) Переконайтесь у логах,
  що тепер на весь перелік іде **один** запит.

### 2. Тест релевантності пошуку

Додайте тест, що перевіряє **порядок** результатів пошуку: запис, у якому шукане слово зустрічається
в головному полі/частіше, має бути **вище** за менш релевантний. Тобто перевіряйте не лише факт
знаходження, а й що `ts_rank` справді піднімає релевантніший запис на першу позицію.

### 3. requests.md

Покажіть: дві сторінки переліку (різні `page`), пошук за словом із кількох слів, фільтр за полем.

---

## Запуск і перевірка

### Вимоги до середовища

**Spring Boot 3.4.x**, **Java 21**, запущений **Docker** (для Testcontainers). Тести Mockito та
Testcontainers запускайте **під JDK 21** — під новішою JDK Mockito падає:
```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)    # macOS
cd <ваш-проєкт> && ./mvnw test
```

### Нотатка про Testcontainers на Rancher Desktop

Ryuk (прибиральник контейнерів) не монтує docker-сокет Rancher. Вимкніть його на рівні проєкту
(surefire-плагін у `pom.xml`):
```xml
<environmentVariables>
  <TESTCONTAINERS_RYUK_DISABLED>true</TESTCONTAINERS_RYUK_DISABLED>
</environmentVariables>
```
Мінус: без Ryuk контейнери прибираються лише при нормальному завершенні JVM; при `kill -9`
лишаться висіти — чистити вручну (`docker ps` → `docker rm -f`).

### Порт 8080 уже зайнято

macOS/Linux: `lsof -i :8080` і `kill $(lsof -t -i :8080)`.
Windows: `netstat -ano | findstr :8080` → `taskkill /PID <PID> /F`.
Або інший порт: `./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8081`.

---

## Джерела

1. Spring Data JPA Documentation. *Defining Query Methods — Paging, Sorting (Pageable, Page, Slice, Sort).* https://docs.spring.io/spring-data/jpa/reference/repositories/query-methods-details.html
2. Spring Data JPA Documentation. *Web support — Pageable/Sort request parameters.* https://docs.spring.io/spring-data/jpa/reference/repositories/core-extensions.html
3. PostgreSQL Documentation. *Full Text Search — Introduction (tsvector, tsquery, plainto_tsquery, @@, ts_rank).* https://www.postgresql.org/docs/current/textsearch-intro.html
4. Spring Boot Documentation. *Testing — Auto-configured Data JPA Tests (@DataJpaTest, @AutoConfigureTestDatabase, TestEntityManager).* https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html
5. Spring Data JPA Documentation. *Query Methods — Configuring Fetch- and LoadGraphs (@EntityGraph, attributePaths).* https://docs.spring.io/spring-data/jpa/reference/jpa/query-methods.html
