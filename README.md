# Лабораторна робота №4 — Virtual Threads та Performance Benchmarking у Java

**Дисципліна:** Технології розробки на платформі Java (КПІ ім. Ігоря Сікорського)  
**Виконав:** Антон Зайцев ІО-46  
**Пакет:** `ua.kpi.comsys.vthreads`

---

## 1. Опис проєкту

Проєкт реалізує високонавантажений сервіс агрегації тарифів авіаперельотів та готелів (`FlightHotelAggregator`) у трьох конкурентних моделях виконання на **Java 25 LTS** для порівняльного аналізу пропускної здатності, затримок (p50, p95, p99), споживання пам'яті Heap та кількості створених платформних потоків ОС:

1. **`ThreadPoolFlightHotelAggregator`** — класична модель на базі фіксованого пулу платформних потоків (`ThreadPoolExecutor`).
2. **`CompletableFutureFlightHotelAggregator`** — асинхронна модель на базі `CompletableFuture.supplyAsync(...)` та `CompletableFuture.allOf(...)` із обробкою помилок через `.exceptionally(...)`.
3. **`VirtualThreadFlightHotelAggregator`** — сучасна модель на легковагових віртуальних потоках (`Executors.newVirtualThreadPerTaskExecutor()`), ізольована в конструкції `try-with-resources` без витоків ресурсів.

### Бізнес-логіка та обробка I/O
* Валідація вхідного запиту `SearchQuery(origin, destination, date)` (`SearchQueryValidator`): перевірка 3-літерних IATA-кодів у верхньому регістрі (`origin != destination`) та діапазону дати `[LocalDate.now(), LocalDate.now().plusYears(1)]`.
* Паралельне опитування трьох провайдерів (`SkyScanner`, `Booking`, `Expedia`) з імітацією блокуючого мережевого I/O (`Thread.sleep` 200–800 мс) та 15% імовірністю збою `RuntimeException("Provider timeout")`.
* Стійка агрегація результатів успішних провайдерів у `AggregatedResult` із трасувальним ідентифікатором `TRACE-FLIGHT-<UUID>`.

---

## 2. Розрахунок варіанта

Згідно з методичними вказівками, варіант визначається остачею від ділення номера залікової книжки на 3:

$$V = N \bmod 3$$

де $N = 4602$ — номер залікової книжки студента групи ІО-46:

$$V = 4602 \bmod 3 = 0$$

**Обраний варіант:** **V = 0 — Агрегатор тарифів авіаперельотів та готелів**.

---

## 3. Структура проєкту

```text
├── build.gradle.kts
├── settings.gradle.kts
├── README.md
├── gradle
│   ├── libs.versions.toml
│   └── wrapper
│       └── gradle-wrapper.properties
└── src
    ├── main/java/ua/kpi/comsys/vthreads
    │   ├── SearchQuery.java
    │   ├── TravelOffer.java
    │   ├── AggregatedResult.java
    │   ├── FlightHotelAggregator.java
    │   ├── SearchQueryValidator.java
    │   ├── TravelProvider.java
    │   ├── SimulatedTravelProvider.java
    │   ├── ThreadPoolFlightHotelAggregator.java
    │   ├── CompletableFutureFlightHotelAggregator.java
    │   ├── VirtualThreadFlightHotelAggregator.java
    │   └── PerformanceBenchmarkMain.java
    └── test/java/ua/kpi/comsys/vthreads
        ├── SearchQueryValidationTest.java
        └── FlightHotelAggregatorTest.java
```

---

## 4. Інструкція із запуску тестів та бенчмарку

### Вимоги
* **JDK 25 LTS**
* **Gradle 9.9+** (або Gradle Wrapper `./gradlew`)

### Ініціалізація Gradle Wrapper

```bash
gradle wrapper
```

### Запуск юніт-тестів (JUnit 5)

```bash
./gradlew test
```

### Запуск навантажувального бенчмаркінгу (1 000 warm-up + 10 000 запитів)

```bash
./gradlew run
```
![Benchmark](Benchmark.png)

Також підтримується передача кастомних параметрів `<warmupRequests> <executionRequests> <platformPoolSize>`:

```bash
./gradlew run --args="1000 10000 100"
```
