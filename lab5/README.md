# Лабораторна робота №5

**Дисципліна:** Технології розробки на платформі Java\
**Тема:** Двосторонній бінарний та синтаксичний інтероп між Java 25 LTS та Kotlin\
**Автор:** Ренат Левченко, група ІП-44\
**Варіант:** 2 (Оптимізатор динамічного каталогу та цінових стратегій)

## Мета

Навчитися проєктувати бінарно сумісний ABI між Java 25 та Kotlin, моделювати дані через Java records,
керувати null-safety на межі мов за допомогою JSpecify, запускати корутини на віртуальних потоках
та налаштовувати мультимовну збірку в Gradle.

## Розрахунок варіанта

```
V = N mod 3 = 11 mod 3 = 2
```

## Постановка задачі

Двошаровий модуль:

- **Java** (`ua.kpi.comsys.polyglot.java`): records `ProductBatchQuery`, `PricingSummary` та
  репозиторій `JavaProductRepository`, чий метод `findBasePrice` може повернути `null`.
- **Kotlin** (`ua.kpi.comsys.polyglot.kotlin`): extension-функція `storeHeader()` та сервіс
  `ProductCatalogOptimizer`, що паралельно завантажує ціни на корутинах поверх віртуальних потоків
  і надає Java-клієнтам фасад з `CompletableFuture`.
- **Java-клієнт** `ua.kpi.comsys.java.HybridApp`, що демонструє виклики в обидва боки.

## Виконана робота

### Java-шар та контракт null-safety

- `package-info.java` позначає пакет анотацією JSpecify `@NullMarked`: усі типи в ньому за
  замовчуванням не-null.
- `findBasePrice` повертає `@Nullable BigDecimal`. Для Kotlin це тип `BigDecimal?`, тому обробка
  `null` є обов'язковою на етапі компіляції.
- Репозиторій створює каталог з 5 товарів (id 1-5) і імітує запит до бази затримкою 150-250 мс.
  Для невідомого id повертається `null`.
- Records валідуються в компактних конструкторах і зберігають незмінні копії списків
  (`List.copyOf`). `ProductBatchQuery` додатково відхиляє порожній `categoryFilter`.

### Kotlin-шар

```kotlin
private val loomDispatcher = Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()

val prices: List<BigDecimal> = query.productIds()
    .map { id -> async(loomDispatcher) { repository.findBasePrice(id, defaultPrice) } }
    .awaitAll()
```

```kotlin
@JvmName("findBasePriceOrDefault")
fun JavaProductRepository.findBasePrice(productId: Long, defaultPrice: BigDecimal): BigDecimal =
    findBasePrice(productId) ?: defaultPrice
```

- `calculateBatchValue` запускає окремий `async` на кожен товар у межах `coroutineScope`, тому всі
  запити до репозиторію виконуються паралельно на віртуальних потоках. Помилка одного запиту
  скасовує решту.
- `null` від репозиторію замінюється на `defaultPrice` оператором Елвіса в extension-функції
  `findBasePrice(productId, defaultPrice)`. Вона повертає не-null `BigDecimal`, тому без цієї обробки
  код не скомпілюється:

  ```
  e: Return type mismatch: expected 'BigDecimal', actual 'BigDecimal?'.
  ```

  Явний тип `List<BigDecimal>` у сервісі дає ту саму гарантію, якщо значення з репозиторію
  використовувати напряму. Без нього помилки не було б: значення `BigDecimal?` потрапили б у
  `BigDecimal::add`, а це метод JDK без анотацій nullability, тому `null` пройшов би компіляцію
  і впав з NPE лише під час виконання.
- `ProductCatalogOptimizer` реалізує `AutoCloseable`: `close()` скасовує фонові корутини та закриває
  диспатчер разом з executor віртуальних потоків.

### Java-friendly ABI

| Елемент | Анотація | Як виглядає з Java |
|---|---|---|
| `calculateBatchValueAsync(productIds, defaultPrice = TEN, categoryFilter = "ALL")` | `@JvmOverloads` | три перевантаження: з 1, 2 та 3 аргументами |
| той самий метод | `@Throws(IllegalArgumentException::class)` | `throws IllegalArgumentException` у сигнатурі |
| `companion object { fun create(repository = JavaProductRepository()) }` | `@JvmStatic`, `@JvmOverloads` | `ProductCatalogOptimizer.create(repo)` та `create()` без `.Companion` |
| `fun JavaProductRepository.storeHeader()` у файлі `RepositoryExtensions.kt` | | `RepositoryExtensionsKt.storeHeader(repo)` |
| `fun JavaProductRepository.findBasePrice(productId, defaultPrice)` | `@JvmName("findBasePriceOrDefault")` | `RepositoryExtensionsKt.findBasePriceOrDefault(repo, id, price)` |

У Kotlin extension-функція `findBasePrice(id, defaultPrice)` читається як звичайний виклик
репозиторію. Без `@JvmName` з Java вона мала б вигляд статичного `findBasePrice(repo, id, price)`,
який легко сплутати з методом самого репозиторію, тому для Java задано окрему назву.

Фасад перевіряє аргументи до запуску корутини, тому некоректний виклик одразу кидає
`IllegalArgumentException`, а не повертає future з помилкою. Обчислення виконується в
`CoroutineScope` на тому самому `loomDispatcher` через `future { }` з `kotlinx-coroutines-jdk8`.

Сигнатура з фасаду в специфікації приймає лише `productIds`, а `ProductBatchQuery` потребує
непорожній `categoryFilter`. Тому до фасаду додано третій параметр `categoryFilter` зі значенням
за замовчуванням `"ALL"`. Виклики з одним і двома аргументами залишились такими, як у специфікації.

Згенеровані сигнатури (`javap`):

```
public final CompletableFuture<PricingSummary> calculateBatchValueAsync(List<Long>) throws IllegalArgumentException;
public final CompletableFuture<PricingSummary> calculateBatchValueAsync(List<Long>, BigDecimal) throws IllegalArgumentException;
public final CompletableFuture<PricingSummary> calculateBatchValueAsync(List<Long>, BigDecimal, String) throws IllegalArgumentException;
public static final ProductCatalogOptimizer create(JavaProductRepository);
public static final ProductCatalogOptimizer create();
public static final BigDecimal findBasePriceOrDefault(JavaProductRepository, long, BigDecimal);
```

### HybridApp

```
=== Java 25 - Kotlin Polyglot Interop Application ===
Extension Result: << STORE: KPI-COMSYS-MAIN >>
Processed result; PricingSummary[processedCount=4, totalCatalogValue=1509.49, categories=[ALL]]
```

Товари 1, 2, 3 мають ціни 199.99, 49.50 та 1250.00. Товар 42 відсутній у каталозі, тому для нього
використано ціну за замовчуванням 10: 199.99 + 49.50 + 1250.00 + 10 = 1509.49.

## Gradle

- Плагіни `java`, `application` та `kotlin("jvm")` (через `alias(libs.plugins.kotlin.jvm)`).
- `jvmToolchain(25)` та `jvmTarget = JvmTarget.JVM_25`: Java і Kotlin компілюються в байткод Java 25.
- `-Xjspecify-annotations=strict`: порушення контрактів JSpecify є помилками компіляції.
- Залежності з `gradle/libs.versions.toml`: `jspecify`, `kotlinx-coroutines-core`,
  `kotlinx-coroutines-jdk8`, JUnit 5.
- `mainClass = "ua.kpi.comsys.java.HybridApp"`.

| Бібліотека | Версія |
|---|---|
| Kotlin | 2.3.21 |
| kotlinx-coroutines | 1.10.2 |
| JSpecify | 1.0.0 |

Перевірка версії байткоду:

```bash
./gradlew :lab5:build
javap -v lab5/build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/*.class | grep "major version"
```

Результат для всіх 6 Kotlin-класів: `major version: 69` (Java 25).

## Структура модуля

```
lab5/
├── build.gradle.kts
└── src/
    ├── main/
    │   ├── java/ua/kpi/comsys/
    │   │   ├── java/HybridApp.java
    │   │   └── polyglot/java/
    │   │       ├── package-info.java
    │   │       ├── ProductBatchQuery.java
    │   │       ├── PricingSummary.java
    │   │       └── JavaProductRepository.java
    │   └── kotlin/ua/kpi/comsys/polyglot/kotlin/
    │       ├── RepositoryExtensions.kt
    │       └── ProductCatalogOptimizer.kt
    └── test/
        ├── java/ua/kpi/comsys/
        │   ├── java/JavaInteropTest.java
        │   └── polyglot/java/
        │       ├── ProductRecordsTest.java
        │       └── JavaProductRepositoryTest.java
        └── kotlin/ua/kpi/comsys/polyglot/kotlin/
            └── ProductCatalogOptimizerTest.kt
```

## Тестування

Тести написано на JUnit 5 мовою Java та Kotlin.

- `ProductRecordsTest` : валідація та незмінність records.
- `JavaProductRepositoryTest` : відома ціна, `null` для невідомого товару, затримка, переривання.
- `ProductCatalogOptimizerTest` (Kotlin) : сума з ціною за замовчуванням, порожній запит,
  паралельність (через `CyclicBarrier`), виконання на віртуальних потоках, передача помилок
  репозиторію, валідація, поведінка після `close()`.
- `JavaInteropTest` (Java) : виклик Kotlin-коду так, як його бачить Java-клієнт: extension-функції
  через `RepositoryExtensionsKt`, зокрема під назвою з `@JvmName`, усі три перевантаження фасаду, `@JvmStatic create()`, синхронний
  `IllegalArgumentException`, запуск `HybridApp`.

## Запуск

Тести:

```bash
./gradlew :lab5:test
```

Java-клієнт:

```bash
./gradlew :lab5:run
```

Звіт тестів: `lab5/build/reports/tests/test/index.html`.

## Висновки

Реалізовано мультимовний модуль, у якому Java-шар описує дані та контракти nullability, а Kotlin-шар
виконує паралельну обробку на корутинах поверх віртуальних потоків. Анотації JSpecify перетворюють
можливий `null` з Java на nullable-тип Kotlin, тому пропущена обробка виявляється під час компіляції.
Анотації `@JvmOverloads`, `@JvmStatic`, `@JvmName` та `@Throws` роблять Kotlin API зручним для виклику з Java.
