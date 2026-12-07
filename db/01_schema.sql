-- =====================================================================
--  FRT — информационная система мебельного салона в торговом центре
--  Физическая модель данных (PostgreSQL 16)
--  Таблицы приведены к третьей нормальной форме (3НФ).
-- =====================================================================

SET client_encoding = 'UTF8';

-- ---------------------------------------------------------------------
--  Справочники ассортимента
-- ---------------------------------------------------------------------

CREATE TABLE category (
    id          SERIAL PRIMARY KEY,
    name        VARCHAR(100) NOT NULL UNIQUE
);
COMMENT ON TABLE category IS 'Категории товаров (диваны, шкафы, ...)';

CREATE TABLE supplier (
    id              SERIAL PRIMARY KEY,
    name            VARCHAR(150) NOT NULL UNIQUE,
    phone           VARCHAR(20),
    email           VARCHAR(100),
    lead_time_days  INTEGER NOT NULL CHECK (lead_time_days > 0)
);
COMMENT ON TABLE supplier IS 'Поставщики (фабрики)';
COMMENT ON COLUMN supplier.lead_time_days IS 'Срок поставки товара на склад, дней';

CREATE TABLE product (
    id              SERIAL PRIMARY KEY,
    sku             VARCHAR(20)  NOT NULL UNIQUE,
    name            VARCHAR(200) NOT NULL,
    category_id     INTEGER NOT NULL REFERENCES category (id),
    supplier_id     INTEGER NOT NULL REFERENCES supplier (id),
    price           NUMERIC(10, 2) NOT NULL CHECK (price > 0),
    width_cm        INTEGER NOT NULL CHECK (width_cm > 0),
    depth_cm        INTEGER NOT NULL CHECK (depth_cm > 0),
    height_cm       INTEGER NOT NULL CHECK (height_cm > 0),
    weight_kg       NUMERIC(6, 1) NOT NULL CHECK (weight_kg > 0),
    material        VARCHAR(100),
    color           VARCHAR(50),
    description     TEXT,
    image_url       VARCHAR(300),
    needs_assembly  BOOLEAN NOT NULL DEFAULT FALSE,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE
);
COMMENT ON TABLE product IS 'Товары (каталог)';
COMMENT ON COLUMN product.sku IS 'Артикул';
COMMENT ON COLUMN product.needs_assembly IS 'Требуется сборка у покупателя';
CREATE INDEX idx_product_category ON product (category_id);
CREATE INDEX idx_product_supplier ON product (supplier_id);

-- ---------------------------------------------------------------------
--  Склады и остатки
-- ---------------------------------------------------------------------

CREATE TABLE warehouse (
    id          SERIAL PRIMARY KEY,
    name        VARCHAR(100) NOT NULL UNIQUE,
    type        VARCHAR(20)  NOT NULL CHECK (type IN ('showroom', 'warehouse')),
    address     VARCHAR(200) NOT NULL
);
COMMENT ON TABLE warehouse IS 'Места хранения: торговый зал (showroom) и склады (warehouse)';

CREATE TABLE stock (
    product_id      INTEGER NOT NULL REFERENCES product (id),
    warehouse_id    INTEGER NOT NULL REFERENCES warehouse (id),
    quantity        INTEGER NOT NULL DEFAULT 0 CHECK (quantity >= 0),
    reserved        INTEGER NOT NULL DEFAULT 0 CHECK (reserved >= 0),
    PRIMARY KEY (product_id, warehouse_id),
    CHECK (reserved <= quantity)
);
COMMENT ON TABLE stock IS 'Остатки товара по местам хранения';
COMMENT ON COLUMN stock.reserved IS 'Зарезервировано под оформленные, но не отгруженные заказы';

-- ---------------------------------------------------------------------
--  Покупатели, сотрудники, программа лояльности, акции
-- ---------------------------------------------------------------------

CREATE TABLE loyalty_level (
    id                  SERIAL PRIMARY KEY,
    name                VARCHAR(50) NOT NULL UNIQUE,
    min_total           NUMERIC(12, 2) NOT NULL UNIQUE CHECK (min_total >= 0),
    discount_percent    NUMERIC(4, 1)  NOT NULL CHECK (discount_percent BETWEEN 0 AND 100)
);
COMMENT ON TABLE loyalty_level IS 'Уровни карты лояльности; уровень покупателя определяется по customer.total_spent';

CREATE TABLE customer (
    id          SERIAL PRIMARY KEY,
    full_name   VARCHAR(150) NOT NULL,
    phone       VARCHAR(20)  NOT NULL UNIQUE,
    email       VARCHAR(100),
    total_spent NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (total_spent >= 0),
    created_at  TIMESTAMP NOT NULL DEFAULT now()
);
COMMENT ON TABLE customer IS 'Покупатели';
COMMENT ON COLUMN customer.total_spent IS 'Сумма выполненных заказов (для карты лояльности)';

CREATE TABLE employee (
    id              SERIAL PRIMARY KEY,
    full_name       VARCHAR(150) NOT NULL,
    role            VARCHAR(20)  NOT NULL CHECK (role IN ('consultant', 'cashier', 'admin')),
    login           VARCHAR(50)  NOT NULL UNIQUE,
    password_hash   VARCHAR(200) NOT NULL,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE
);
COMMENT ON TABLE employee IS 'Сотрудники салона';
COMMENT ON COLUMN employee.password_hash IS 'Формат pbkdf2_sha256$<итерации>$<соль>$<хеш>';

CREATE TABLE promotion (
    id                  SERIAL PRIMARY KEY,
    name                VARCHAR(150) NOT NULL,
    type                VARCHAR(20)  NOT NULL CHECK (type IN ('category', 'set')),
    category_id         INTEGER REFERENCES category (id),
    min_items           INTEGER NOT NULL DEFAULT 1 CHECK (min_items >= 1),
    discount_percent    NUMERIC(4, 1) NOT NULL CHECK (discount_percent > 0 AND discount_percent <= 100),
    starts_at           DATE NOT NULL,
    ends_at             DATE NOT NULL,
    CHECK (ends_at >= starts_at),
    CHECK (type <> 'category' OR category_id IS NOT NULL)
);
COMMENT ON TABLE promotion IS 'Акции: на категорию (category) или на комплект от N предметов (set)';

-- ---------------------------------------------------------------------
--  Подборка консультанта (планшет)
-- ---------------------------------------------------------------------

CREATE TABLE selection (
    id              SERIAL PRIMARY KEY,
    code            VARCHAR(10) NOT NULL UNIQUE,
    consultant_id   INTEGER NOT NULL REFERENCES employee (id),
    created_at      TIMESTAMP NOT NULL DEFAULT now(),
    status          VARCHAR(20) NOT NULL DEFAULT 'open'
                    CHECK (status IN ('open', 'transferred', 'converted', 'cancelled'))
);
COMMENT ON TABLE selection IS 'Подборка товаров, сформированная консультантом на планшете';
COMMENT ON COLUMN selection.code IS 'Номер подборки, который покупатель называет на кассе (П-0001)';

CREATE TABLE selection_item (
    selection_id    INTEGER NOT NULL REFERENCES selection (id) ON DELETE CASCADE,
    product_id      INTEGER NOT NULL REFERENCES product (id),
    quantity        INTEGER NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (selection_id, product_id)
);

-- ---------------------------------------------------------------------
--  Заказы и платежи
-- ---------------------------------------------------------------------

CREATE TABLE orders (
    id              SERIAL PRIMARY KEY,
    number          VARCHAR(20) NOT NULL UNIQUE,
    customer_id     INTEGER NOT NULL REFERENCES customer (id),
    cashier_id      INTEGER NOT NULL REFERENCES employee (id),
    selection_id    INTEGER REFERENCES selection (id),
    created_at      TIMESTAMP NOT NULL DEFAULT now(),
    status          VARCHAR(20) NOT NULL DEFAULT 'new'
                    CHECK (status IN ('new', 'reserved', 'partially_paid', 'paid',
                                      'awaiting_supply', 'shipped', 'completed', 'cancelled')),
    subtotal        NUMERIC(12, 2) NOT NULL CHECK (subtotal >= 0),
    discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    discount_source VARCHAR(100),
    delivery_cost   NUMERIC(10, 2) NOT NULL DEFAULT 0 CHECK (delivery_cost >= 0),
    assembly_cost   NUMERIC(10, 2) NOT NULL DEFAULT 0 CHECK (assembly_cost >= 0),
    total           NUMERIC(12, 2) NOT NULL CHECK (total >= 0),
    CHECK (discount_amount <= subtotal),
    CHECK (total = subtotal - discount_amount + delivery_cost + assembly_cost)
);
COMMENT ON TABLE orders IS 'Заказы покупателей';
COMMENT ON COLUMN orders.discount_source IS 'Какая скидка применена (скидки не суммируются, выбирается наибольшая)';
CREATE INDEX idx_orders_customer ON orders (customer_id);
CREATE INDEX idx_orders_created ON orders (created_at);
CREATE INDEX idx_orders_status ON orders (status);

CREATE TABLE order_item (
    id              SERIAL PRIMARY KEY,
    order_id        INTEGER NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    product_id      INTEGER NOT NULL REFERENCES product (id),
    warehouse_id    INTEGER REFERENCES warehouse (id),
    quantity        INTEGER NOT NULL CHECK (quantity > 0),
    unit_price      NUMERIC(10, 2) NOT NULL CHECK (unit_price > 0)
);
COMMENT ON TABLE order_item IS 'Позиции заказа';
COMMENT ON COLUMN order_item.warehouse_id IS 'Откуда зарезервирован товар; NULL — ожидается поставка';
COMMENT ON COLUMN order_item.unit_price IS 'Цена на момент покупки';
CREATE INDEX idx_order_item_order ON order_item (order_id);
CREATE INDEX idx_order_item_product ON order_item (product_id);

CREATE TABLE payment (
    id          SERIAL PRIMARY KEY,
    order_id    INTEGER NOT NULL REFERENCES orders (id),
    amount      NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    method      VARCHAR(20) NOT NULL CHECK (method IN ('cash', 'card', 'installment')),
    kind        VARCHAR(20) NOT NULL CHECK (kind IN ('full', 'prepayment', 'balance')),
    paid_at     TIMESTAMP NOT NULL DEFAULT now()
);
COMMENT ON TABLE payment IS 'Платежи по заказу: полная оплата, предоплата, оплата остатка';
CREATE INDEX idx_payment_order ON payment (order_id);

-- ---------------------------------------------------------------------
--  Доставка и сборка
-- ---------------------------------------------------------------------

CREATE TABLE delivery_zone (
    id          SERIAL PRIMARY KEY,
    name        VARCHAR(100) NOT NULL UNIQUE,
    base_cost   NUMERIC(10, 2) NOT NULL CHECK (base_cost >= 0),
    floor_cost  NUMERIC(10, 2) NOT NULL CHECK (floor_cost >= 0)
);
COMMENT ON TABLE delivery_zone IS 'Зоны доставки и тарифы';
COMMENT ON COLUMN delivery_zone.floor_cost IS 'Подъём на один этаж без лифта';

CREATE TABLE crew (
    id                  SERIAL PRIMARY KEY,
    name                VARCHAR(100) NOT NULL UNIQUE,
    max_orders_per_day  INTEGER NOT NULL CHECK (max_orders_per_day > 0),
    max_volume_m3       NUMERIC(5, 1) NOT NULL CHECK (max_volume_m3 > 0)
);
COMMENT ON TABLE crew IS 'Бригады доставки и сборки';

CREATE TABLE delivery (
    id              SERIAL PRIMARY KEY,
    order_id        INTEGER NOT NULL UNIQUE REFERENCES orders (id),
    address         VARCHAR(250) NOT NULL,
    zone_id         INTEGER NOT NULL REFERENCES delivery_zone (id),
    floor           INTEGER NOT NULL DEFAULT 1 CHECK (floor >= 1),
    has_elevator    BOOLEAN NOT NULL DEFAULT TRUE,
    need_assembly   BOOLEAN NOT NULL DEFAULT FALSE,
    scheduled_date  DATE,
    crew_id         INTEGER REFERENCES crew (id),
    status          VARCHAR(20) NOT NULL DEFAULT 'planned'
                    CHECK (status IN ('planned', 'in_progress', 'delivered', 'cancelled'))
);
COMMENT ON TABLE delivery IS 'Доставки заказов';
CREATE INDEX idx_delivery_date_crew ON delivery (scheduled_date, crew_id);

-- ---------------------------------------------------------------------
--  Заявки поставщикам
-- ---------------------------------------------------------------------

CREATE TABLE supply_request (
    id              SERIAL PRIMARY KEY,
    order_id        INTEGER REFERENCES orders (id),
    supplier_id     INTEGER NOT NULL REFERENCES supplier (id),
    product_id      INTEGER NOT NULL REFERENCES product (id),
    quantity        INTEGER NOT NULL CHECK (quantity > 0),
    created_at      TIMESTAMP NOT NULL DEFAULT now(),
    expected_date   DATE NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'created'
                    CHECK (status IN ('created', 'sent', 'received', 'cancelled'))
);
COMMENT ON TABLE supply_request IS 'Заявки поставщикам на товар, которого нет в наличии';
CREATE INDEX idx_supply_request_status ON supply_request (status);
