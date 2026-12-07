# База данных

PostgreSQL 16. Схема — [`db/01_schema.sql`](../db/01_schema.sql), тестовые данные — [`db/02_seed.sql`](../db/02_seed.sql)
(генерируются скриптом [`db/tools/generate_seed.py`](../db/tools/generate_seed.py)).

## Таблицы

| Таблица | Назначение |
|---|---|
| `category` | Категории товаров |
| `supplier` | Поставщики (фабрики), срок поставки |
| `product` | Каталог товаров: артикул, цена, габариты, материал, нужна ли сборка |
| `warehouse` | Места хранения: торговый зал (`showroom`) и склад (`warehouse`) |
| `stock` | Остатки товара по местам хранения и резерв под заказы |
| `loyalty_level` | Уровни карты лояльности (по сумме покупок) |
| `customer` | Покупатели |
| `employee` | Сотрудники: консультант, кассир, администратор |
| `promotion` | Акции: на категорию или на комплект от N предметов |
| `selection`, `selection_item` | Подборка консультанта с планшета и её позиции |
| `orders`, `order_item` | Заказы и позиции (цена фиксируется на момент покупки) |
| `payment` | Платежи: полная оплата, предоплата, остаток |
| `delivery_zone` | Зоны доставки и тарифы |
| `crew` | Бригады доставки и сборки, их дневная вместимость |
| `delivery` | Доставка заказа: адрес, этаж, лифт, дата, бригада |
| `supply_request` | Заявки поставщику на отсутствующий товар |

## Статусы заказа

```
new → reserved → partially_paid / paid → (awaiting_supply) → shipped → completed
                     до отгрузки возможен переход в cancelled
```

## Бизнес-правила расчёта заказа

* Скидки **не суммируются** — выбирается наибольшая из: карта лояльности, акция на категорию
  (только на товары этой категории), акция «комплект» (на весь заказ при количестве предметов ≥ N).
* Доставка = базовый тариф зоны + (этаж − 1) × тариф подъёма, если в доме нет лифта.
* Сборка = 10 % стоимости товаров, требующих сборки, но не меньше 1000 ₽.
* Предоплата = 50 % суммы заказа.
* `orders.total = subtotal − discount_amount + delivery_cost + assembly_cost` (проверяется ограничением CHECK).

## ER-диаграмма

```mermaid
erDiagram
    orders ||--o| delivery : "order_id"
    crew |o--o{ delivery : "crew_id"
    delivery_zone ||--o{ delivery : "zone_id"
    warehouse |o--o{ order_item : "warehouse_id"
    orders ||--o{ order_item : "order_id"
    product ||--o{ order_item : "product_id"
    employee ||--o{ orders : "cashier_id"
    selection |o--o{ orders : "selection_id"
    customer ||--o{ orders : "customer_id"
    orders ||--o{ payment : "order_id"
    category ||--o{ product : "category_id"
    supplier ||--o{ product : "supplier_id"
    category |o--o{ promotion : "category_id"
    employee ||--o{ selection : "consultant_id"
    product ||--o{ selection_item : "product_id"
    selection ||--o{ selection_item : "selection_id"
    warehouse ||--o{ stock : "warehouse_id"
    product ||--o{ stock : "product_id"
    orders |o--o{ supply_request : "order_id"
    supplier ||--o{ supply_request : "supplier_id"
    product ||--o{ supply_request : "product_id"
    category {
        int id PK
        varchar name
    }
    supplier {
        int id PK
        varchar name
        varchar phone
        varchar email
        int lead_time_days
    }
    product {
        int id PK
        varchar sku
        varchar name
        int category_id FK
        int supplier_id FK
        numeric price
        int width_cm
        int depth_cm
        int height_cm
        numeric weight_kg
        varchar material
        varchar color
        text description
        varchar image_url
        bool needs_assembly
        bool is_active
    }
    warehouse {
        int id PK
        varchar name
        varchar type
        varchar address
    }
    stock {
        int product_id PK,FK
        int warehouse_id PK,FK
        int quantity
        int reserved
    }
    loyalty_level {
        int id PK
        varchar name
        numeric min_total
        numeric discount_percent
    }
    customer {
        int id PK
        varchar full_name
        varchar phone
        varchar email
        numeric total_spent
        timestamp created_at
    }
    employee {
        int id PK
        varchar full_name
        varchar role
        varchar login
        varchar password_hash
        bool is_active
    }
    promotion {
        int id PK
        varchar name
        varchar type
        int category_id FK
        int min_items
        numeric discount_percent
        date starts_at
        date ends_at
    }
    selection {
        int id PK
        varchar code
        int consultant_id FK
        timestamp created_at
        varchar status
    }
    selection_item {
        int selection_id PK,FK
        int product_id PK,FK
        int quantity
    }
    orders {
        int id PK
        varchar number
        int customer_id FK
        int cashier_id FK
        int selection_id FK
        timestamp created_at
        varchar status
        numeric subtotal
        numeric discount_amount
        varchar discount_source
        numeric delivery_cost
        numeric assembly_cost
        numeric total
    }
    order_item {
        int id PK
        int order_id FK
        int product_id FK
        int warehouse_id FK
        int quantity
        numeric unit_price
    }
    payment {
        int id PK
        int order_id FK
        numeric amount
        varchar method
        varchar kind
        timestamp paid_at
    }
    delivery_zone {
        int id PK
        varchar name
        numeric base_cost
        numeric floor_cost
    }
    crew {
        int id PK
        varchar name
        int max_orders_per_day
        numeric max_volume_m3
    }
    delivery {
        int id PK
        int order_id FK
        varchar address
        int zone_id FK
        int floor
        bool has_elevator
        bool need_assembly
        date scheduled_date
        int crew_id FK
        varchar status
    }
    supply_request {
        int id PK
        int order_id FK
        int supplier_id FK
        int product_id FK
        int quantity
        timestamp created_at
        date expected_date
        varchar status
    }
```
