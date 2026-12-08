"""Маршруты: доставка, поставки и остатки, отчёты."""
from datetime import date, timedelta

from flask import Blueprint

from . import delivery as planner
from . import orders as rules
from . import reports
from .auth import ALL_ROLES, STAFF, roles_required
from .data import load_crews, load_delivery_load, load_order_row, order_detail, order_lines, paid_total
from .db import commit, execute, fetch_all, fetch_one
from .web import (arg_bool, arg_date, arg_int, bad_request, conflict, json_body, not_found, parse_date, request,
                  respond)

bp = Blueprint("logistics", __name__, url_prefix="/api")


# ------------------------------------------------------------------ доставка

@bp.get("/delivery/zones")
@roles_required(*ALL_ROLES)
def zones():
    return respond(fetch_all("SELECT id, name, base_cost, floor_cost FROM delivery_zone ORDER BY base_cost"))


@bp.get("/delivery/crews")
@roles_required(*STAFF)
def crews():
    return respond(load_crews())


def earliest_delivery_date():
    return date.today() + timedelta(days=planner.MIN_LEAD_DAYS)


def earliest_for_order(order_id):
    """Не раньше чем через 2 дня и не раньше следующего дня после ожидаемой поставки недостающего товара."""
    earliest = earliest_delivery_date()
    supply = fetch_one("""
        SELECT MAX(expected_date) AS expected FROM supply_request
        WHERE order_id = %s AND status IN ('created', 'sent')
    """, (order_id,))["expected"]
    if supply is not None:
        earliest = max(earliest, supply + timedelta(days=1))
    return earliest


def delivery_order(order_id):
    """Заказ с доставкой, которую ещё можно планировать."""
    order = load_order_row(order_id)
    if order["status"] in ("cancelled", "completed"):
        conflict("INVALID_STATUS", "Заказ отменён или уже выполнен")
    if fetch_one("SELECT id FROM delivery WHERE order_id = %s", (order_id,)) is None:
        conflict("INVALID_STATUS", "Заказ оформлен как самовывоз")
    return order


@bp.get("/delivery/slots")
@roles_required(*STAFF)
def slots():
    order_id = arg_int("order_id", minimum=1)
    if order_id is None:
        bad_request("Укажите order_id")
    delivery_order(order_id)
    earliest = earliest_for_order(order_id)
    start = max(arg_date("from", earliest), earliest)
    volume = planner.order_volume(order_lines(order_id))
    load = load_delivery_load(start, start + timedelta(days=planner.MAX_SEARCH_DAYS), exclude_order_id=order_id)
    return respond({"volume_m3": volume, "slots": planner.find_slots(volume, start, load_crews(), load)})


@bp.post("/orders/<int:order_id>/delivery/schedule")
@roles_required(*STAFF)
def schedule(order_id):
    delivery_order(order_id)
    data = json_body() if request.data else {}
    volume = planner.order_volume(order_lines(order_id))
    earliest = earliest_for_order(order_id)
    if data.get("date"):
        day = parse_date(data["date"], "date")
        if day < earliest:
            bad_request(f"Доставка возможна не раньше {earliest.isoformat()}")
        slot = planner.crew_for_date(volume, day, load_crews(),
                                     load_delivery_load(day, day, exclude_order_id=order_id))
    else:
        start = earliest
        load = load_delivery_load(start, start + timedelta(days=planner.MAX_SEARCH_DAYS), exclude_order_id=order_id)
        found = planner.find_slots(volume, start, load_crews(), load, count=1)
        slot = found[0] if found else None
    if slot is None:
        conflict("CREW_UNAVAILABLE", "Нет свободной бригады на эту дату")
    execute("UPDATE delivery SET scheduled_date = %s, crew_id = %s WHERE order_id = %s",
            (slot["date"], slot["crew_id"], order_id))
    commit()
    return respond(order_detail(order_id)["delivery"])


@bp.get("/deliveries")
@roles_required(*STAFF)
def deliveries():
    day = arg_date("date", date.today())
    rows = fetch_all("""
        SELECT d.crew_id, cr.name AS crew, o.id AS order_id, o.number, c.full_name AS customer, c.phone,
               d.address, d.floor, d.has_elevator, d.need_assembly, d.status
        FROM delivery d JOIN orders o ON o.id = d.order_id JOIN customer c ON c.id = o.customer_id
        JOIN crew cr ON cr.id = d.crew_id
        WHERE d.scheduled_date = %s AND d.status <> 'cancelled'
        ORDER BY d.crew_id, o.number
    """, (day,))
    groups = {}
    for r in rows:
        crew = groups.setdefault(r["crew_id"], {"crew_id": r["crew_id"], "crew": r["crew"], "orders": []})
        crew["orders"].append({k: v for k, v in r.items() if k not in ("crew_id", "crew")})
    return respond({"date": day, "crews": list(groups.values())})


# ------------------------------------------------------------------ поставки и остатки

@bp.get("/supply-requests")
@roles_required(*STAFF)
def supply_requests():
    return respond(fetch_all("""
        SELECT sr.id, sr.order_id, o.number AS order_number, sr.product_id, p.sku, p.name, sr.quantity,
               s.name AS supplier, sr.created_at, sr.expected_date, sr.status
        FROM supply_request sr JOIN product p ON p.id = sr.product_id JOIN supplier s ON s.id = sr.supplier_id
        LEFT JOIN orders o ON o.id = sr.order_id
        WHERE (%(status)s::text IS NULL OR sr.status = %(status)s)
        ORDER BY sr.expected_date
    """, {"status": request.args.get("status") or None}))


@bp.post("/supply-requests/<int:request_id>/receive")
@roles_required(*STAFF)
def receive_supply(request_id):
    req = fetch_one("SELECT * FROM supply_request WHERE id = %s FOR UPDATE", (request_id,))
    if req is None:
        not_found("Заявка не найдена")
    if req["status"] not in ("created", "sent"):
        conflict("INVALID_STATUS", f"Заявка уже в статусе «{req['status']}»")
    central = fetch_one("SELECT id FROM warehouse WHERE type = 'warehouse' ORDER BY id LIMIT 1")["id"]
    order = load_order_row(req["order_id"], for_update=True) if req["order_id"] else None
    reserve = order is not None and order["status"] != "cancelled"

    execute("""
        INSERT INTO stock (product_id, warehouse_id, quantity, reserved) VALUES (%s, %s, %s, %s)
        ON CONFLICT (product_id, warehouse_id)
        DO UPDATE SET quantity = stock.quantity + EXCLUDED.quantity, reserved = stock.reserved + EXCLUDED.reserved
    """, (req["product_id"], central, req["quantity"], req["quantity"] if reserve else 0))
    execute("UPDATE supply_request SET status = 'received' WHERE id = %s", (request_id,))

    if reserve:
        # позиция заказа теперь обеспечена товаром с центрального склада
        execute("""UPDATE order_item SET warehouse_id = %s
                   WHERE order_id = %s AND product_id = %s AND warehouse_id IS NULL""",
                (central, order["id"], req["product_id"]))
        still_missing = fetch_one("""SELECT EXISTS(SELECT 1 FROM order_item
                                     WHERE order_id = %s AND warehouse_id IS NULL) AS x""", (order["id"],))["x"]
        if order["status"] == "awaiting_supply" and not still_missing:
            status = rules.status_after_supply(order["total"], paid_total(order["id"]))
            execute("UPDATE orders SET status = %s WHERE id = %s", (status, order["id"]))
    commit()
    return respond(fetch_one("SELECT * FROM supply_request WHERE id = %s", (request_id,)))


@bp.get("/stock")
@roles_required(*STAFF)
def stock():
    rows = fetch_all("""
        SELECT p.id AS product_id, p.sku, p.name,
               COALESCE(SUM(s.quantity) FILTER (WHERE w.type = 'showroom'), 0)::int AS showroom,
               COALESCE(SUM(s.quantity) FILTER (WHERE w.type = 'warehouse'), 0)::int AS warehouse,
               COALESCE(SUM(s.reserved), 0)::int AS reserved,
               COALESCE(SUM(s.quantity - s.reserved), 0)::int AS available
        FROM product p LEFT JOIN stock s ON s.product_id = p.id LEFT JOIN warehouse w ON w.id = s.warehouse_id
        WHERE p.is_active GROUP BY p.id ORDER BY p.sku
    """)
    if arg_bool("low"):
        rows = [r for r in rows if r["available"] < 2]
    return respond(rows)


# ------------------------------------------------------------------ отчёты

def report_period():
    date_to = arg_date("date_to", date.today())
    date_from = arg_date("date_from", date_to - timedelta(days=30))
    if date_from > date_to:
        bad_request("date_from позже date_to")
    return date_from, date_to


def sold_lines(date_from, date_to):
    """Проданные позиции за период (по цене на момент покупки)."""
    return fetch_all("""
        SELECT oi.product_id, p.sku, p.name, c.name AS category, oi.quantity,
               oi.quantity * oi.unit_price AS revenue
        FROM order_item oi JOIN orders o ON o.id = oi.order_id
        JOIN product p ON p.id = oi.product_id JOIN category c ON c.id = p.category_id
        WHERE o.status = ANY(%s) AND o.created_at::date BETWEEN %s AND %s
    """, (list(rules.REVENUE_STATUSES), date_from, date_to))


@bp.get("/reports/sales")
@roles_required(*STAFF)
def sales_report():
    date_from, date_to = report_period()
    group_by = request.args.get("group_by", "day")
    if group_by == "category":
        rows = reports.sales_by_category(sold_lines(date_from, date_to))
    elif group_by == "day":
        rows = reports.sales_by_day(fetch_all("""
            SELECT created_at::date AS created_at, total FROM orders
            WHERE status = ANY(%s) AND created_at::date BETWEEN %s AND %s
        """, (list(rules.REVENUE_STATUSES), date_from, date_to)))
    else:
        bad_request("group_by должен быть day или category")
    return respond({"date_from": date_from, "date_to": date_to, "group_by": group_by,
                    "total_revenue": sum(r["revenue"] for r in rows), "rows": rows})


@bp.get("/reports/top-products")
@roles_required(*STAFF)
def top_products_report():
    date_from, date_to = report_period()
    limit = arg_int("limit", 10, minimum=1)
    return respond({"date_from": date_from, "date_to": date_to,
                    "items": reports.top_products(sold_lines(date_from, date_to), limit)})


@bp.get("/reports/abc")
@roles_required(*STAFF)
def abc_report():
    date_from, date_to = report_period()
    sold = {r["product_id"]: r for r in reports.aggregate_by_product(sold_lines(date_from, date_to))}
    # в анализ входят все активные товары: непроданные получают выручку 0 и класс C
    products = [{"product_id": p["id"], "sku": p["sku"], "name": p["name"],
                 "revenue": sold[p["id"]]["revenue"] if p["id"] in sold else 0}
                for p in fetch_all("SELECT id, sku, name FROM product WHERE is_active")]
    result = reports.abc_analysis(products)
    return respond({"date_from": date_from, "date_to": date_to, **result})
