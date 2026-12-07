"""Маршруты: подборки консультанта и покупатели."""
import re

from flask import Blueprint, g
from psycopg import errors

from .auth import ALL_ROLES, STAFF, roles_required
from .data import load_customer, load_levels, load_products_by_ids
from .db import commit, execute, fetch_all, fetch_one
from .pricing import loyalty_levels_for, money
from .stock import merge_items
from .web import bad_request, conflict, json_body, not_found, parse_items, request, require_str, respond

bp = Blueprint("people", __name__, url_prefix="/api")


# ------------------------------------------------------------------ подборки

def selection_detail(code):
    sel = fetch_one("""
        SELECT s.id, s.code, s.status, s.created_at, e.full_name AS consultant
        FROM selection s JOIN employee e ON e.id = s.consultant_id WHERE s.code = %s
    """, (code,))
    if sel is None:
        not_found("Подборка не найдена")
    sel["items"] = fetch_all("""
        SELECT si.product_id, p.sku, p.name, p.price, si.quantity, p.price * si.quantity AS sum
        FROM selection_item si JOIN product p ON p.id = si.product_id
        WHERE si.selection_id = %s ORDER BY p.name
    """, (sel["id"],))
    sel["subtotal"] = money(sum(i["sum"] for i in sel["items"]))
    return sel


def save_selection_items(selection_id, items):
    load_products_by_ids([i["product_id"] for i in items])     # проверка, что товары существуют
    execute("DELETE FROM selection_item WHERE selection_id = %s", (selection_id,))
    for item in items:
        execute("INSERT INTO selection_item (selection_id, product_id, quantity) VALUES (%s, %s, %s)",
                (selection_id, item["product_id"], item["quantity"]))


@bp.post("/selections")
@roles_required("consultant", "admin")
def create_selection():
    items = merge_items(parse_items(json_body()))
    new_id = fetch_one("SELECT nextval(pg_get_serial_sequence('selection', 'id')) AS id")["id"]
    code = f"П-{new_id:04d}"
    execute("INSERT INTO selection (id, code, consultant_id) VALUES (%s, %s, %s)", (new_id, code, g.user["id"]))
    save_selection_items(new_id, items)
    commit()
    return respond(selection_detail(code), 201)


@bp.get("/selections")
@roles_required(*ALL_ROLES)
def list_selections():
    status = request.args.get("status")
    return respond(fetch_all("""
        SELECT s.id, s.code, s.status, s.created_at, e.full_name AS consultant,
               COUNT(si.product_id) AS positions, COALESCE(SUM(p.price * si.quantity), 0) AS subtotal
        FROM selection s
        JOIN employee e ON e.id = s.consultant_id
        LEFT JOIN selection_item si ON si.selection_id = s.id
        LEFT JOIN product p ON p.id = si.product_id
        WHERE (%(status)s::text IS NULL OR s.status = %(status)s)
        GROUP BY s.id, e.full_name ORDER BY s.created_at DESC LIMIT 100
    """, {"status": status}))


@bp.get("/selections/<code>")
@roles_required(*ALL_ROLES)
def get_selection(code):
    return respond(selection_detail(code))


def open_selection_id(code):
    sel = fetch_one("SELECT id, status FROM selection WHERE code = %s FOR UPDATE", (code,))
    if sel is None:
        not_found("Подборка не найдена")
    if sel["status"] not in ("open", "transferred"):
        conflict("INVALID_STATUS", f"Подборка в статусе «{sel['status']}» не может быть изменена")
    return sel["id"]


@bp.put("/selections/<code>/items")
@roles_required(*ALL_ROLES)
def update_selection(code):
    items = merge_items(parse_items(json_body()))
    save_selection_items(open_selection_id(code), items)
    commit()
    return respond(selection_detail(code))


@bp.post("/selections/<code>/cancel")
@roles_required(*ALL_ROLES)
def cancel_selection(code):
    execute("UPDATE selection SET status = 'cancelled' WHERE id = %s", (open_selection_id(code),))
    commit()
    return respond(selection_detail(code))


# ------------------------------------------------------------------ покупатели

def only_digits(text):
    return re.sub(r"\D", "", text or "")


@bp.get("/customers")
@roles_required(*STAFF)
def find_customers():
    phone = only_digits(request.args.get("phone"))
    name = (request.args.get("q") or "").strip()
    return respond(fetch_all("""
        SELECT id, full_name, phone, email, total_spent FROM customer
        WHERE (%(phone)s = '' OR regexp_replace(phone, '\\D', '', 'g') LIKE '%%' || %(phone)s || '%%')
          AND (%(name)s = '' OR full_name ILIKE '%%' || %(name)s || '%%')
        ORDER BY full_name LIMIT 50
    """, {"phone": phone, "name": name}))


@bp.post("/customers")
@roles_required(*STAFF)
def create_customer():
    data = json_body()
    full_name = require_str(data, "full_name", 150)
    phone = require_str(data, "phone", 20)
    email = (data.get("email") or "").strip() or None
    if len(only_digits(phone)) < 10:
        bad_request("Телефон должен содержать не меньше 10 цифр")
    try:
        row = execute("""
            INSERT INTO customer (full_name, phone, email) VALUES (%s, %s, %s) RETURNING id
        """, (full_name, phone, email))
    except errors.UniqueViolation:
        conflict("CUSTOMER_EXISTS", "Покупатель с таким телефоном уже есть")
    commit()
    return respond(customer_card(row["id"]), 201)


def customer_card(customer_id):
    customer = load_customer(customer_id)
    current, following = loyalty_levels_for(customer["total_spent"], load_levels())
    customer["loyalty"] = {
        "level": current["name"] if current else None,
        "discount_percent": current["discount_percent"] if current else 0,
        "next_level": following["name"] if following else None,
        "to_next_level": money(following["min_total"] - customer["total_spent"]) if following else None,
    }
    customer["orders"] = fetch_all("""
        SELECT id, number, created_at, status, total FROM orders WHERE customer_id = %s ORDER BY created_at DESC
    """, (customer_id,))
    return customer


@bp.get("/customers/<int:customer_id>")
@roles_required(*STAFF)
def get_customer(customer_id):
    return respond(customer_card(customer_id))
