# Контракт REST API

Единый контракт для обеих реализаций сервера (`backend-python` и `backend-java`).
Фронтенд работает с любой из них без изменений — достаточно поменять адрес сервера.

* Базовый путь: `/api`. Python-сервер слушает порт **8000**, Java-сервер — **8080**.
* Формат: JSON, кодировка UTF-8. Денежные суммы — числа с двумя знаками после запятой (`45990.00`).
* Даты — `YYYY-MM-DD`, дата и время — `YYYY-MM-DDTHH:MM:SS` (время Москвы).
* Авторизация: заголовок `Authorization: Bearer <token>` для всех методов, кроме `POST /api/auth/login`.

## Ошибки

Любая ошибка возвращается в одном формате:

```json
{ "error": { "code": "NOT_ENOUGH_STOCK", "message": "Недостаточно товара D-001 на складе" } }
```

| HTTP | Когда |
|---|---|
| 400 | Неверные параметры запроса (`VALIDATION_ERROR`) |
| 401 | Нет токена или он недействителен (`UNAUTHORIZED`) |
| 403 | У роли нет доступа к методу (`FORBIDDEN`) |
| 404 | Объект не найден (`NOT_FOUND`) |
| 409 | Действие недопустимо в текущем состоянии (`INVALID_STATUS`, `NOT_ENOUGH_STOCK`, `CREW_UNAVAILABLE`) |

## Роли

| Роль | Доступ |
|---|---|
| `consultant` | каталог, подборки |
| `cashier` | всё, кроме управления сотрудниками |
| `admin` | всё |

В таблицах ниже: **К** — консультант, **Кс** — кассир, **А** — администратор.

---

## 1. Авторизация

| Метод | Путь | Роли | Описание |
|---|---|---|---|
| POST | `/auth/login` | — | Вход по логину и паролю |
| GET | `/auth/me` | все | Текущий сотрудник |

`POST /api/auth/login`

```json
// запрос
{ "login": "cashier1", "password": "1234" }
// ответ 200
{ "token": "eyJhbGciOi...", "employee": { "id": 3, "full_name": "Смирнова Елена Викторовна", "role": "cashier" } }
```

Токен — JWT (HS256), срок действия 12 часов. Секрет задаётся переменной окружения `JWT_SECRET`
(одинаковой для обоих серверов). Пароли проверяются по `employee.password_hash`
(`pbkdf2_sha256$<итерации>$<соль>$<хеш>`, PBKDF2-HMAC-SHA256, длина ключа 32 байта).

---

## 2. Каталог (планшет консультанта)

| Метод | Путь | Роли | Описание |
|---|---|---|---|
| GET | `/categories` | все | Категории с количеством товаров |
| GET | `/filters` | все | Значения для фильтров: материалы, цвета, диапазон цен |
| GET | `/products` | все | Поиск, фильтрация, сортировка, постраничный вывод |
| GET | `/products/{id}` | все | Карточка товара с остатками |
| GET | `/promotions?active=true` | все | Действующие акции |

`GET /api/products` — параметры (все необязательные):

| Параметр | Пример | Смысл |
|---|---|---|
| `q` | `диван` | поиск по названию и артикулу (без учёта регистра) |
| `category_id` | `1` | категория |
| `price_min`, `price_max` | `20000`, `60000` | диапазон цены |
| `max_width`, `max_depth`, `max_height` | `220` | товар должен поместиться: габарит не больше, см |
| `material`, `color` | `Велюр` | точное совпадение |
| `in_stock` | `true` | только товары, которые есть в наличии (зал или склад) |
| `sort` | `price_asc` | `price_asc`, `price_desc`, `name`, `popular` (по числу продаж) |
| `page`, `page_size` | `1`, `20` | страница (с 1) и её размер (по умолчанию 20, максимум 100) |

```json
// ответ 200
{
  "items": [
    { "id": 2, "sku": "D-002", "name": "Диван-кровать «Модена»", "category_id": 1, "category": "Диваны",
      "price": 54990.00, "width_cm": 220, "depth_cm": 100, "height_cm": 90,
      "material": "Рогожка", "color": "Бежевый", "image_url": null, "available": 7 }
  ],
  "total": 5, "page": 1, "page_size": 20
}
```

`available` — сколько можно продать сейчас: сумма по всем местам хранения `quantity − reserved`.

`GET /api/products/{id}` — все поля товара, плюс:

```json
{ "...": "...", "supplier": "Фабрика мягкой мебели «Комфорт»", "lead_time_days": 14,
  "needs_assembly": false, "description": "...",
  "stock": [ { "warehouse_id": 1, "warehouse": "Торговый зал", "quantity": 1, "reserved": 0 },
             { "warehouse_id": 2, "warehouse": "Центральный склад", "quantity": 6, "reserved": 0 } ] }
```

---

## 3. Подборки

| Метод | Путь | Роли | Описание |
|---|---|---|---|
| POST | `/selections` | К, А | Создать подборку → получить номер `П-XXXX` |
| GET | `/selections?status=open` | все | Список подборок (кассир видит открытые) |
| GET | `/selections/{code}` | все | Подборка по номеру (`П-0047`) |
| PUT | `/selections/{code}/items` | все | Заменить позиции (пока подборка открыта) |
| POST | `/selections/{code}/cancel` | все | Отменить подборку |

```json
// POST /api/selections — запрос
{ "items": [ { "product_id": 2, "quantity": 1 }, { "product_id": 10, "quantity": 1 } ] }
// ответ 201
{ "id": 50, "code": "П-0050", "status": "open", "consultant": "Иванова Анна Сергеевна",
  "created_at": "2026-12-08T12:15:00",
  "items": [ { "product_id": 2, "sku": "D-002", "name": "Диван-кровать «Модена»", "price": 54990.00,
               "quantity": 1, "sum": 54990.00 } ],
  "subtotal": 62980.00 }
```

---

## 4. Покупатели

| Метод | Путь | Роли | Описание |
|---|---|---|---|
| GET | `/customers?phone=...` | Кс, А | Поиск по телефону (по части номера) или `?q=` по ФИО |
| POST | `/customers` | Кс, А | Новый покупатель |
| GET | `/customers/{id}` | Кс, А | Карточка с уровнем лояльности и историей заказов |

```json
// GET /api/customers/7 — ответ
{ "id": 7, "full_name": "Егоров Александр", "phone": "+7 912 345-67-89", "email": null,
  "total_spent": 391521.20,
  "loyalty": { "level": "Золотой", "discount_percent": 5.0,
               "next_level": "Платиновый", "to_next_level": 308478.80 },
  "orders": [ { "id": 12, "number": "З-00012", "created_at": "...", "status": "completed", "total": 90819.50 } ] }
```

---

## 5. Касса: наличие и расчёт стоимости

| Метод | Путь | Роли | Описание |
|---|---|---|---|
| POST | `/availability` | Кс, А | Проверка наличия позиций (алгоритм выбора места хранения) |
| POST | `/pricing/quote` | Кс, А | Расчёт стоимости заказа без его создания |

`POST /api/availability`

```json
// запрос
{ "items": [ { "product_id": 21, "quantity": 1 }, { "product_id": 9, "quantity": 2 } ] }
// ответ 200
{
  "all_available": false,
  "items": [
    { "product_id": 21, "requested": 1, "available": 4, "status": "in_stock",
      "allocation": [ { "warehouse_id": 2, "quantity": 1 } ], "missing": 0 },
    { "product_id": 9, "requested": 2, "available": 0, "status": "absent",
      "allocation": [], "missing": 2, "supplier": "Мебельный комбинат «Северный лес»",
      "lead_time_days": 21, "expected_date": "2026-12-29" }
  ]
}
```

Правило размещения: сначала **центральный склад**, затем **торговый зал** (выставочный образец продаётся
в последнюю очередь). `status`: `in_stock` — хватает, `partial` — хватает частично, `absent` — нет.

`POST /api/pricing/quote`

```json
// запрос
{ "customer_id": 7,
  "items": [ { "product_id": 2, "quantity": 1 }, { "product_id": 25, "quantity": 1 } ],
  "delivery": { "zone_id": 2, "floor": 5, "has_elevator": false },
  "assembly": true }
// ответ 200
{
  "subtotal": 69980.00,
  "discounts": [
    { "source": "Карта лояльности", "amount": 3499.00 },
    { "source": "Акция «Неделя диванов»", "amount": 5499.00 }
  ],
  "discount": { "source": "Акция «Неделя диванов»", "amount": 5499.00 },
  "delivery_cost": 3700.00,
  "assembly_cost": 1499.00,
  "total": 69680.00,
  "prepayment": 34840.00
}
```

Поля `delivery` и `assembly` необязательны. Правила расчёта — в [database.md](database.md#бизнес-правила-расчёта-заказа).

---

## 6. Заказы

| Метод | Путь | Роли | Описание |
|---|---|---|---|
| POST | `/orders` | Кс, А | Оформить заказ: расчёт, резерв товара, заявки поставщику |
| GET | `/orders` | Кс, А | Список: `?status=`, `?date_from=`, `?date_to=`, `?q=` (номер, ФИО, телефон) |
| GET | `/orders/{id}` | Кс, А | Заказ целиком: позиции, платежи, доставка, заявки поставщику |
| POST | `/orders/{id}/payments` | Кс, А | Принять оплату |
| POST | `/orders/{id}/ship` | Кс, А | Отгрузить со склада (списание остатков) |
| POST | `/orders/{id}/complete` | Кс, А | Заказ выдан / доставлен |
| POST | `/orders/{id}/cancel` | Кс, А | Отменить (до отгрузки), снять резерв |

`POST /api/orders`

```json
// запрос
{ "selection_code": "П-0050",
  "customer_id": 7,
  "items": [ { "product_id": 2, "quantity": 1 }, { "product_id": 10, "quantity": 1 } ],
  "delivery": { "address": "г. Москва, ул. Мира, д. 5, кв. 12", "zone_id": 1,
                "floor": 5, "has_elevator": true, "need_assembly": false } }
// ответ 201 — объект заказа (как в GET /orders/{id})
```

* `selection_code` необязателен; если указан, подборка переходит в статус `converted`.
* `delivery` необязателен: без него заказ оформляется как самовывоз.
* Позиции, которых нет в наличии, не резервируются (`warehouse_id = null`), по ним создаются заявки поставщику.

`POST /api/orders/{id}/payments`

```json
// запрос
{ "method": "card", "kind": "prepayment" }
// ответ 201
{ "payment": { "id": 45, "amount": 34840.00, "method": "card", "kind": "prepayment", "paid_at": "..." },
  "order_status": "partially_paid", "paid_total": 34840.00, "due": 34840.00 }
```

`kind`: `full` — вся сумма, `prepayment` — 50 %, `balance` — остаток. Сумму сервер считает сам.
`method`: `cash`, `card`, `installment` (рассрочка оформляется только как `full`).

### Жизненный цикл заказа

| Действие | Из статуса | В статус |
|---|---|---|
| Создание | — | `reserved` |
| Оплата `prepayment` | `reserved` | `partially_paid`, или `awaiting_supply`, если есть непоставленные позиции |
| Оплата `full` / `balance` | `reserved`, `partially_paid` | `paid`, или `awaiting_supply` |
| Поступление товара по всем заявкам | `awaiting_supply` | `paid` или `partially_paid` (по сумме оплат) |
| Отгрузка | `paid`, `partially_paid` | `shipped`; остатки и резерв списываются |
| Завершение | `shipped` (только при полной оплате) | `completed`; `customer.total_spent` увеличивается |
| Отмена | любой до `shipped` | `cancelled`; резерв снимается, заявки поставщику отменяются |

---

## 7. Доставка

| Метод | Путь | Роли | Описание |
|---|---|---|---|
| GET | `/delivery/zones` | все | Зоны и тарифы |
| GET | `/delivery/crews` | Кс, А | Бригады и их вместимость |
| GET | `/delivery/slots?order_id=&from=` | Кс, А | Ближайшие 3 возможные даты с бригадами |
| POST | `/orders/{id}/delivery/schedule` | Кс, А | Назначить дату и бригаду (`{ "date": "..." }` или пусто — ближайшая) |
| GET | `/deliveries?date=` | Кс, А | График доставок на дату по бригадам |

```json
// GET /api/delivery/slots?order_id=47 — ответ
{ "volume_m3": 3.42,
  "slots": [ { "date": "2026-12-10", "crew_id": 1, "crew": "Бригада №1", "orders_left": 3, "volume_left": 14.6 },
             { "date": "2026-12-10", "crew_id": 3, "crew": "Бригада №3", "orders_left": 5, "volume_left": 20.0 },
             { "date": "2026-12-11", "crew_id": 2, "crew": "Бригада №2", "orders_left": 3, "volume_left": 12.0 } ] }
```

Доставка возможна не раньше чем через 2 дня после оформления. Бригада подходит, если в этот день у неё
не превышено ни число заказов, ни суммарный объём.

---

## 8. Склад и поставки

| Метод | Путь | Роли | Описание |
|---|---|---|---|
| GET | `/supply-requests?status=` | Кс, А | Заявки поставщикам |
| POST | `/supply-requests/{id}/receive` | Кс, А | Товар поступил: остаток пополняется и резервируется под заказ |
| GET | `/stock?low=true` | Кс, А | Остатки; `low=true` — только товары, которых меньше 2 шт. |

---

## 9. Отчёты

| Метод | Путь | Роли | Описание |
|---|---|---|---|
| GET | `/reports/sales?date_from=&date_to=&group_by=day` | Кс, А | Выручка и число заказов по дням (`day`) или категориям (`category`) |
| GET | `/reports/top-products?date_from=&date_to=&limit=10` | Кс, А | Самые продаваемые товары |
| GET | `/reports/abc?date_from=&date_to=` | Кс, А | ABC-анализ ассортимента по выручке |

В отчётах учитываются заказы со статусами `paid`, `partially_paid`, `awaiting_supply`, `shipped`, `completed`.

```json
// GET /api/reports/abc — ответ
{ "total_revenue": 2533548.90,
  "items": [ { "product_id": 22, "sku": "W-003", "name": "Шкаф-купе зеркальный «Люкс»",
               "revenue": 275960.00, "share": 10.89, "cumulative_share": 10.89, "class": "A" } ],
  "summary": { "A": { "count": 14, "share": 79.6 }, "B": { "count": 9, "share": 15.1 }, "C": { "count": 17, "share": 5.3 } } }
```

Классы: **A** — товары, дающие первые 80 % выручки, **B** — следующие 15 %, **C** — оставшиеся 5 %.

---

## Алгоритмы и их место в API

| Алгоритм | Метод API | Сложность |
|---|---|---|
| Поиск и фильтрация каталога, сортировка | `GET /products` | O(n) фильтр + O(n log n) сортировка |
| Проверка наличия и выбор места хранения | `POST /availability`, `POST /orders` | O(k · w), k — позиций, w — мест хранения |
| Выбор наибольшей скидки | `POST /pricing/quote`, `POST /orders` | O(k · p), p — действующих акций |
| Подбор даты и бригады доставки | `GET /delivery/slots`, `POST .../schedule` | O(d · c), d — просмотренных дней, c — бригад |
| ABC-анализ | `GET /reports/abc` | O(n log n) |
