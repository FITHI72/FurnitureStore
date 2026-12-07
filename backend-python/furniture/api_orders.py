"""Маршруты кассы: наличие, расчёт стоимости, заказы и оплаты."""
from datetime import date, timedelta

from flask import Blueprint, g

from . import orders as rules
from .auth import STAFF, roles_required
from .data import (build_lines, load_customer, load_levels, load_order_row, load_products_by_ids,
                   load_promotions, load_stock_places, load_zone, order_detail, paid_total)
from .db import commit, execute, fetch_all, fetch_one
from .pricing import quote
from .stock import check_availability, merge_items
from .web import (arg_date, bad_request, conflict, json_body, not_found, parse_items, request, require_int,
                  require_str, respond)

bp = Blueprint("orders", __name__, url_prefix="/api")


# ------------------------------------------------------------------ наличие и расчёт

def availability_with_suppliers(items, products, places):
    """Результат алгоритма наличия + срок поставки по недостающим позициям."""
    result = check_availability(items, places)
    today = date.today()
    for row in result["items"]:
        if row["missing"] > 0:
            p = products[row["product_id"]]
            row["supplier"] = p["supplier"]
            row["lead_time_days"] = p["lead_time_days"]
            row["expected_date"] = today + timedelta(days=p["lead_time_days"])
    return result


@bp.post("/availability")
@roles_required(*STAFF)
def availability():
    items = merge_items(parse_items(json_body()))
    ids = [i["product_id"] for i in items]
    products = load_products_by_ids(ids)
    return respond(availability_with_suppliers(items, products, load_stock_places(ids)))


def parse_delivery(data, with_address):
    """Параметры доставки из тела запроса (или None — самовывоз)."""
    raw = data.get("delivery")
    if raw is None:
        return None
    if not isinstance(raw, dict):
        bad_request("Поле «delivery» должно быть объектом")
    floor = raw.get("floor", 1)
    if isinstance(floor, bool) or not isinstance(floor, int) or floor < 1:
        bad_request("Этаж должен быть целым числом от 1")
    result = {
        "zone_id": require_int(raw, "zone_id", 1),
        "floor": floor,
        "has_elevator": bool(raw.get("has_elevator", True)),
        "need_assembly": bool(raw.get("need_assembly", False)),
    }
    if with_address:
        result["address"] = require_str(raw, "address", 250)
    return result


def calculate(items, customer_id, delivery, with_assembly):
    """Общий расчёт для POST /pricing/quote и POST /orders."""
    products = load_products_by_ids([i["product_id"] for i in items])
    lines = build_lines(items, products)
    spent = load_customer(customer_id)["total_spent"] if customer_id else 0
    zone = load_zone(delivery["zone_id"]) if delivery else None
    result = quote(lines, spent, load_levels(), load_promotions(), date.today(), zone=zone,
                   floor=delivery["floor"] if delivery else 1,
                   has_elevator=delivery["has_elevator"] if delivery else True,
                   with_assembly=with_assembly)
    return result, products


@bp.post("/pricing/quote")
@roles_required(*STAFF)
def pricing_quote():
    data = json_body()
    items = merge_items(parse_items(data))
    customer_id = data.get("customer_id")
    if customer_id is not None:
        customer_id = require_int(data, "customer_id", 1)
    delivery = parse_delivery(data, with_address=False)
    result, _ = calculate(items, customer_id, delivery, bool(data.get("assembly")))
    return respond(result)


# ------------------------------------------------------------------ оформление заказа

@bp.post("/orders")
@roles_required(*STAFF)
def create_order():
    data = json_body()
    items = merge_items(parse_items(data))
    customer_id = require_int(data, "customer_id", 1)
    delivery = parse_delivery(data, with_address=True)
    with_assembly = bool(delivery and delivery["need_assembly"])

    selection_id = None
    if data.get("selection_code"):
        sel = fetch_one("SELECT id, status FROM selection WHERE code = %s FOR UPDATE", (data["selection_code"],))
        if sel is None:
            not_found("Подборка не найдена")
        if sel["status"] not in ("open", "transferred"):
            conflict("INVALID_STATUS", "Подборка уже оформлена или отменена")
        selection_id = sel["id"]

    totals, products = calculate(items, customer_id, delivery, with_assembly)
    # строки остатков блокируются, чтобы два кассира не зарезервировали один товар
    places = load_stock_places([i["product_id"] for i in items], for_update=True)
    stock = availability_with_suppliers(items, products, places)

    order_id = fetch_one("SELECT nextval(pg_get_serial_sequence('orders', 'id')) AS id")["id"]
    discount = totals["discount"]
    execute("""
        INSERT INTO orders (id, number, customer_id, cashier_id, selection_id, status, subtotal,
                            discount_amount, discount_source, delivery_cost, assembly_cost, total)
        VALUES (%s, %s, %s, %s, %s, 'reserved', %s, %s, %s, %s, %s, %s)
    """, (order_id, f"З-{order_id:05d}", customer_id, g.user["id"], selection_id, totals["subtotal"],
          discount["amount"] if discount else 0, discount["source"] if discount else None,
          totals["delivery_cost"], totals["assembly_cost"], totals["total"]))

    for row in stock["items"]:
        product = products[row["product_id"]]
        for part in row["allocation"]:                       # резерв на складе / в зале
            execute("""INSERT INTO order_item (order_id, product_id, warehouse_id, quantity, unit_price)
                       VALUES (%s, %s, %s, %s, %s)""",
                    (order_id, product["id"], part["warehouse_id"], part["quantity"], product["price"]))
            execute("""UPDATE stock SET reserved = reserved + %s WHERE product_id = %s AND warehouse_id = %s""",
                    (part["quantity"], product["id"], part["warehouse_id"]))
        if row["missing"] > 0:                               # недостающее — заявка поставщику
            execute("""INSERT INTO order_item (order_id, product_id, warehouse_id, quantity, unit_price)
                       VALUES (%s, %s, NULL, %s, %s)""", (order_id, product["id"], row["missing"], product["price"]))
            execute("""INSERT INTO supply_request (order_id, supplier_id, product_id, quantity, expected_date, status)
                       VALUES (%s, %s, %s, %s, %s, 'sent')""",
                    (order_id, product["supplier_id"], product["id"], row["missing"], row["expected_date"]))

    if delivery:
        execute("""INSERT INTO delivery (order_id, address, zone_id, floor, has_elevator, need_assembly)
                   VALUES (%s, %s, %s, %s, %s, %s)""",
                (order_id, delivery["address"], delivery["zone_id"], delivery["floor"],
                 delivery["has_elevator"], delivery["need_assembly"]))
    if selection_id:
        execute("UPDATE selection SET status = 'converted' WHERE id = %s", (selection_id,))
    commit()
    return respond(order_detail(order_id), 201)


@bp.get("/orders")
@roles_required(*STAFF)
def list_orders():
    query = (request.args.get("q") or "").strip()
    return respond(fetch_all("""
        SELECT o.id, o.number, o.status, o.created_at, o.total, c.full_name AS customer, c.phone,
               COALESCE((SELECT SUM(amount) FROM payment p WHERE p.order_id = o.id), 0) AS paid_total,
               d.scheduled_date AS delivery_date
        FROM orders o JOIN customer c ON c.id = o.customer_id LEFT JOIN delivery d ON d.order_id = o.id
        WHERE (%(status)s::text IS NULL OR o.status = %(status)s)
          AND (%(date_from)s::date IS NULL OR o.created_at::date >= %(date_from)s)
          AND (%(date_to)s::date IS NULL OR o.created_at::date <= %(date_to)s)
          AND (%(q)s = '' OR o.number ILIKE '%%' || %(q)s || '%%' OR c.full_name ILIKE '%%' || %(q)s || '%%'
               OR c.phone LIKE '%%' || %(q)s || '%%')
        ORDER BY o.created_at DESC LIMIT 200
    """, {"status": request.args.get("status") or None, "date_from": arg_date("date_from"),
          "date_to": arg_date("date_to"), "q": query}))


@bp.get("/orders/<int:order_id>")
@roles_required(*STAFF)
def get_order(order_id):
    return respond(order_detail(order_id))


# ------------------------------------------------------------------ оплата и статусы

def has_missing_items(order_id):
    row = fetch_one("SELECT EXISTS(SELECT 1 FROM order_item WHERE order_id = %s AND warehouse_id IS NULL) AS x",
                    (order_id,))
    return row["x"]


@bp.post("/orders/<int:order_id>/payments")
@roles_required(*STAFF)
def add_payment(order_id):
    data = json_body()
    kind, method = data.get("kind"), data.get("method")
    if kind not in rules.PAYMENT_ALLOWED_FROM or method not in rules.PAYMENT_METHODS:
        bad_request("Нужны поля kind (full / prepayment / balance) и method (cash / card / installment)")
    if method == "installment" and kind != "full":
        bad_request("Рассрочка оформляется только на всю сумму")
    order = load_order_row(order_id, for_update=True)
    paid = paid_total(order_id)
    error = rules.payment_error(kind, method, order["status"], order["total"], paid)
    if error:
        conflict("INVALID_STATUS", error)

    amount = rules.payment_amount(kind, order["total"], paid)
    payment = execute("""INSERT INTO payment (order_id, amount, method, kind) VALUES (%s, %s, %s, %s)
                         RETURNING id, amount, method, kind, paid_at""", (order_id, amount, method, kind))
    paid += amount
    status = rules.status_after_payment(order["status"], order["total"], paid, has_missing_items(order_id))
    execute("UPDATE orders SET status = %s WHERE id = %s", (status, order_id))
    commit()
    return respond({"payment": payment, "order_status": status, "paid_total": paid,
                    "due": order["total"] - paid}, 201)


@bp.post("/orders/<int:order_id>/ship")
@roles_required(*STAFF)
def ship_order(order_id):
    order = load_order_row(order_id, for_update=True)
    if not rules.can_ship(order["status"]):
        conflict("INVALID_STATUS", f"Отгрузить можно только оплаченный заказ (сейчас «{order['status']}»)")
    # товар уходит со склада: уменьшаем и остаток, и резерв
    execute("""
        UPDATE stock s SET quantity = s.quantity - oi.quantity, reserved = s.reserved - oi.quantity
        FROM order_item oi
        WHERE oi.order_id = %s AND s.product_id = oi.product_id AND s.warehouse_id = oi.warehouse_id
    """, (order_id,))
    execute("UPDATE orders SET status = 'shipped' WHERE id = %s", (order_id,))
    execute("UPDATE delivery SET status = 'in_progress' WHERE order_id = %s", (order_id,))
    commit()
    return respond(order_detail(order_id))


@bp.post("/orders/<int:order_id>/complete")
@roles_required(*STAFF)
def complete_order(order_id):
    order = load_order_row(order_id, for_update=True)
    paid = paid_total(order_id)
    if not rules.can_complete(order["status"], order["total"], paid):
        reason = "Заказ ещё не отгружен" if order["status"] != "shipped" else "Остаток по заказу не оплачен"
        conflict("INVALID_STATUS", reason)
    execute("UPDATE orders SET status = 'completed' WHERE id = %s", (order_id,))
    execute("UPDATE delivery SET status = 'delivered' WHERE order_id = %s", (order_id,))
    execute("UPDATE customer SET total_spent = total_spent + %s WHERE id = %s", (order["total"], order["customer_id"]))
    commit()
    return respond(order_detail(order_id))


@bp.post("/orders/<int:order_id>/cancel")
@roles_required(*STAFF)
def cancel_order(order_id):
    order = load_order_row(order_id, for_update=True)
    if not rules.can_cancel(order["status"]):
        conflict("INVALID_STATUS", f"Заказ в статусе «{order['status']}» отменить нельзя")
    execute("""
        UPDATE stock s SET reserved = s.reserved - oi.quantity
        FROM order_item oi
        WHERE oi.order_id = %s AND s.product_id = oi.product_id AND s.warehouse_id = oi.warehouse_id
    """, (order_id,))
    execute("UPDATE supply_request SET status = 'cancelled' WHERE order_id = %s AND status IN ('created', 'sent')",
            (order_id,))
    execute("UPDATE delivery SET status = 'cancelled' WHERE order_id = %s", (order_id,))
    execute("UPDATE orders SET status = 'cancelled' WHERE id = %s", (order_id,))
    commit()
    return respond(order_detail(order_id))
