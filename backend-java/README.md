# backend-java — объектно-ориентированная реализация

Сервер API мебельного салона на Java 21 + Spring Boot 3.5. Реализует тот же контракт
[docs/api.md](../docs/api.md), что и Python-версия: фронтенд работает с любой из них без изменений,
а токен, выданный одним сервером, принимается другим.

**ООП-стиль:** предметная область описана классами с инкапсуляцией, наследованием и полиморфизмом;
алгоритмы вынесены в отдельные объекты-стратегии, доступ к данным — через интерфейсы репозиториев (JDBC).

## Иерархии классов и интерфейсов

```
Person (abstract)                       — человек в системе
├── Customer                            — покупатель
└── Employee                            — сотрудник (Role: CONSULTANT / CASHIER / ADMIN)

DiscountRule (interface)                — правило скидки, паттерн «Стратегия»
├── LoyaltyDiscountRule                 — карта лояльности (LoyaltyProgram)
└── PercentageDiscountRule (abstract)   — процент от базы, «шаблонный метод»
    └── PromotionDiscountRule (abstract)— акция с периодом действия
        ├── CategoryPromotionRule       — скидка на категорию
        └── SetPromotionRule            — скидка на комплект от N предметов

PaymentMethod (interface)               — способ оплаты
├── CashPayment
├── CardPayment
└── InstallmentPayment                  — переопределяет supports(): только полная оплата

AllocationStrategy (interface)          — выбор места хранения при резерве
└── WarehouseFirstStrategy              — сначала склад, потом торговый зал

Repository<T, I> (interface)
├── ProductRepository  ← JdbcProductRepository
├── CustomerRepository ← JdbcCustomerRepository
└── EmployeeRepository ← JdbcEmployeeRepository

ApiException (abstract)                 — ошибки API со своим HTTP-статусом
├── ValidationException (400)   ├── UnauthorizedException (401)   ├── ForbiddenException (403)
├── NotFoundException (404)     └── ConflictException (409)
```

Перечисления с поведением: `OrderStatus` (допустимые переходы заказа), `PaymentKind` (у каждого вида
платежа свой метод расчёта суммы), `ProductSort` (у каждого режима свой компаратор).

## Структура пакетов `ru.mirea.furniture`

| Пакет | Что внутри |
|---|---|
| `domain` | сущности: Person, Customer, Employee, Product, OrderStatus, DeliveryZone, Crew, LoyaltyProgram |
| `catalog` | поиск и фильтрация (ProductCriteria из предикатов), сортировка, страницы |
| `stock` | проверка наличия и стратегия резервирования |
| `pricing` | правила скидок, калькулятор стоимости, политика сборки |
| `payment` | виды и способы оплаты |
| `delivery` | подбор даты и бригады доставки |
| `reports` | агрегирование продаж и ABC-анализ |
| `repository` | интерфейсы хранилищ и их реализации на JDBC |
| `service` | бизнес-операции с транзакциями (`@Transactional`) |
| `security` | пароли PBKDF2, токены JWT, проверка ролей (`@RequireRoles` + перехватчик) |
| `web` | REST-контроллеры, проверка запросов, единый обработчик ошибок |

## Запуск

Сначала поднимите базу из корня репозитория: `docker compose up -d`. Нужен JDK 21, Maven ставить не нужно —
в проекте есть Maven Wrapper, он скачает Maven сам при первом запуске.

```powershell
cd backend-java
.\mvnw.cmd spring-boot:run          # Windows
./mvnw spring-boot:run              # macOS / Linux
```

Сервер: http://localhost:8080/api/health → `{"implementation": "java", "status": "ok"}`.

Проект также открывается в IntelliJ IDEA как Maven-проект (File → Open → `backend-java/pom.xml`),
запуск — класс `FurnitureApplication`.

## Тесты и качество кода

```powershell
.\mvnw.cmd verify                   # тесты + отчёт о покрытии + проверка стиля Checkstyle
```

* 79 тестов: 68 модульных (JUnit 5, без базы) и 11 интеграционных сценариев API (MockMvc) на базе
  `frt_test_java`, которая пересоздаётся из `db/*.sql` при каждом запуске. Если PostgreSQL не запущен,
  интеграционные тесты пропускаются.
* Покрытие кода (JaCoCo): 94,7 % строк, отчёт — `target/site/jacoco/index.html`.
* Стиль (Checkstyle, правила — `checkstyle.xml`): 0 замечаний.
