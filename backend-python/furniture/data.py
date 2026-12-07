"""SQL-запросы, которые используют несколько маршрутов.

Здесь только загрузка и сохранение данных; все расчёты — в модулях
catalog, stock, pricing, delivery, reports, orders.
"""
from collections import defaultdict
from decimal import Decimal

from .db import fetch_all, fetch_one
from .web import bad_request, not_found

ACTIVE_ORDER = "('cancelled')"


def load_catalog():
    """Активные товары с категорией, свободным остатком и числом продаж."""
    return fetch_all(f"""
        SELECT p.id, p.sku, p.name, p.category_id, c.name AS category, p.price,
               p.width_cm, p.depth_cm, p.height_cm, p.material, p.color, p.image_url,
               COALESCE((SELECT SUM(s.quantity - s.reserved) FROM stock s WHERE s.product_id = p.id), 0)::int
                   AS available,
               COALESCE((SELECT SUM(oi.quantity) FROM order_item oi JOIN orders o ON o.id = oi.order_id
                         WHERE oi.product_id = p.id AND o.status NOT IN {ACTIVE_ORDER}), 0)::int AS sold
        FROM product p JOIN category c ON c.id = p.category_id
        WHERE p.is_active
    """)


def load_products_by_ids(ids):
    """{id: товар} для расчётов; ошибка 400, если какого-то товара нет."""
    rows = fetch_all("""
        SELECT p.id, p.sku, p.name, p.price, p.category_id, p.needs_assembly, p.supplier_id,
               p.width_cm, p.depth_cm, p.height_cm, s.name AS supplier, s.lead_time_days
        FROM product p JOIN supplier s ON s.id = p.supplier_id
        WHERE p.id = ANY(%s) AND p.is_active
    """, (list(ids),))
    products = {r["id"]: r for r in rows}
    missing = [pid for pid in ids if pid not in products]
    if missing:
        bad_request(f"Товары не найдены: {', '.join(map(str, missing))}")
    return products


def build_lines(items, products):
    """Позиции заказа с ценой и характеристиками товара."""
    lines = []
    for item in items:
        p = products[item["product_id"]]
        lines.append({**p, "product_id": p["id"], "quantity": item["quantity"]})
    return lines


def load_stock_places(product_ids, for_update=False):
    """{product_id: [{warehouse_id, type, free}]}. for_update блокирует строки до конца транзакции."""
    lock = "FOR UPDATE OF s" if for_update else ""
    rows = fetch_all(f"""
        SELECT s.product_id, s.warehouse_id, w.type, s.quantity - s.reserved AS free
        FROM stock s JOIN warehouse w ON w.id = s.warehouse_id
        WHERE s.product_id = ANY(%s)
        ORDER BY s.product_id, s.warehouse_id {lock}
    """, (list(product_ids),))
    places = defaultdict(list)
    for r in rows:
        places[r["product_id"]].append({"warehouse_id": r["warehouse_id"], "type": r["type"], "free": r["free"]})
    return places


def load_levels():
    return fetch_all("SELECT id, name, min_total, discount_percent FROM loyalty_level ORDER BY min_total")


def load_promotions():
    return fetch_all("""
        SELECT id, name, type, category_id, min_items, discount_percent, starts_at, ends_at
        FROM promotion ORDER BY id
    """)


def load_customer(customer_id):
    row = fetch_one("SELECT id, full_name, phone, email, total_spent, created_at FROM customer WHERE id = %s",
                    (customer_id,))
    if row is None:
        not_found("Покупатель не найден")
    return row


def load_zone(zone_id):
    row = fetch_one("SELECT id, name, base_cost, floor_cost FROM delivery_zone WHERE id = %s", (zone_id,))
    if row is None:
        bad_request("Зона доставки не найдена")
    return row


def load_crews():
    return fetch_all("SELECT id, name, max_orders_per_day, max_volume_m3 FROM crew ORDER BY id")


def load_delivery_load(date_from, date_to, exclude_order_id=None):
    """Загрузка бригад: {(дата, crew_id): (заказов, объём м³)} за период."""
    rows = fetch_all("""
        SELECT d.scheduled_date, d.crew_id, d.order_id,
               SUM(p.width_cm * p.depth_cm * p.height_cm * oi.quantity) / 1000000.0 AS volume
        FROM delivery d
        JOIN order_item oi ON oi.order_id = d.order_id
        JOIN product p ON p.id = oi.product_id
        WHERE d.scheduled_date BETWEEN %s AND %s AND d.crew_id IS NOT NULL
          AND d.status <> 'cancelled' AND d.order_id IS DISTINCT FROM %s
        GROUP BY d.scheduled_date, d.crew_id, d.order_id
    """, (date_from, date_to, exclude_order_id))
    load = {}
    for r in rows:
        key = (r["scheduled_date"], r["crew_id"])
        orders, volume = load.get(key, (0, Decimal(0)))
        load[key] = (orders + 1, volume + Decimal(r["volume"]))
    return load


def order_lines(order_id):
    """Позиции заказа с габаритами — для расчёта объёма доставки."""
    return fetch_all("""
        SELECT oi.product_id, oi.quantity, p.width_cm, p.depth_cm, p.height_cm
        FROM order_item oi JOIN product p ON p.id = oi.product_id WHERE oi.order_id = %s
    """, (order_id,))


def paid_total(order_id):
    row = fetch_one("SELECT COALESCE(SUM(amount), 0) AS paid FROM payment WHERE order_id = %s", (order_id,))
    return row["paid"]


def load_order_row(order_id, for_update=False):
    lock = "FOR UPDATE" if for_update else ""
    row = fetch_one(f"SELECT * FROM orders WHERE id = %s {lock}", (order_id,))
    if row is None:
        not_found("Заказ не найден")
    return row


def order_detail(order_id):
    """Заказ целиком: покупатель, позиции, платежи, доставка, заявки поставщику."""
    order = fetch_one("""
        SELECT o.id, o.number, o.status, o.created_at, o.subtotal, o.discount_amount, o.discount_source,
               o.delivery_cost, o.assembly_cost, o.total,
               c.id AS customer_id, c.full_name AS customer, c.phone AS customer_phone,
               e.full_name AS cashier, s.code AS selection_code
        FROM orders o
        JOIN customer c ON c.id = o.customer_id
        JOIN employee e ON e.id = o.cashier_id
        LEFT JOIN selection s ON s.id = o.selection_id
        WHERE o.id = %s
    """, (order_id,))
    if order is None:
        not_found("Заказ не найден")
    order["items"] = fetch_all("""
        SELECT oi.id, oi.product_id, p.sku, p.name, oi.quantity, oi.unit_price,
               oi.quantity * oi.unit_price AS sum, oi.warehouse_id, w.name AS warehouse
        FROM order_item oi JOIN product p ON p.id = oi.product_id
        LEFT JOIN warehouse w ON w.id = oi.warehouse_id
        WHERE oi.order_id = %s ORDER BY oi.id
    """, (order_id,))
    order["payments"] = fetch_all("""
        SELECT id, amount, method, kind, paid_at FROM payment WHERE order_id = %s ORDER BY paid_at, id
    """, (order_id,))
    order["paid_total"] = sum((p["amount"] for p in order["payments"]), Decimal(0))
    order["due"] = order["total"] - order["paid_total"]
    order["delivery"] = fetch_one("""
        SELECT d.id, d.address, d.zone_id, z.name AS zone, d.floor, d.has_elevator, d.need_assembly,
               d.scheduled_date, d.crew_id, cr.name AS crew, d.status
        FROM delivery d JOIN delivery_zone z ON z.id = d.zone_id LEFT JOIN crew cr ON cr.id = d.crew_id
        WHERE d.order_id = %s
    """, (order_id,))
    order["supply_requests"] = fetch_all("""
        SELECT sr.id, sr.product_id, p.sku, sr.quantity, sr.expected_date, sr.status, s.name AS supplier
        FROM supply_request sr JOIN product p ON p.id = sr.product_id JOIN supplier s ON s.id = sr.supplier_id
        WHERE sr.order_id = %s ORDER BY sr.id
    """, (order_id,))
    return order
