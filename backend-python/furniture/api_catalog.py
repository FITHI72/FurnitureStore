"""Маршруты: авторизация, каталог, акции."""
from datetime import date

from flask import Blueprint, current_app, g

from . import catalog
from .auth import ALL_ROLES, make_token, roles_required, verify_password
from .data import load_catalog
from .db import fetch_all, fetch_one
from .web import arg_bool, arg_decimal, arg_int, fail, json_body, not_found, request, require_str, respond

bp = Blueprint("catalog", __name__, url_prefix="/api")


# ------------------------------------------------------------------ авторизация

@bp.post("/auth/login")
def login():
    data = json_body()
    login_name = require_str(data, "login", 50)
    password = require_str(data, "password", 100)
    employee = fetch_one("""
        SELECT id, full_name, role, password_hash FROM employee WHERE login = %s AND is_active
    """, (login_name,))
    if employee is None or not verify_password(password, employee["password_hash"]):
        fail(401, "UNAUTHORIZED", "Неверный логин или пароль")
    cfg = current_app.config["SETTINGS"]
    token = make_token(employee, cfg["JWT_SECRET"], cfg["TOKEN_HOURS"])
    return respond({"token": token,
                    "employee": {k: employee[k] for k in ("id", "full_name", "role")}})


@bp.get("/auth/me")
@roles_required()
def me():
    return respond(g.user)


# ------------------------------------------------------------------ каталог

@bp.get("/categories")
@roles_required(*ALL_ROLES)
def categories():
    return respond(fetch_all("""
        SELECT c.id, c.name, COUNT(p.id) FILTER (WHERE p.is_active) AS product_count
        FROM category c LEFT JOIN product p ON p.category_id = c.id
        GROUP BY c.id ORDER BY c.name
    """))


@bp.get("/filters")
@roles_required(*ALL_ROLES)
def filters():
    return respond(catalog.filter_values(load_catalog()))


@bp.get("/products")
@roles_required(*ALL_ROLES)
def products():
    params = {
        "q": request.args.get("q", "").strip() or None,
        "category_id": arg_int("category_id"),
        "price_min": arg_decimal("price_min"),
        "price_max": arg_decimal("price_max"),
        "max_width": arg_int("max_width"),
        "max_depth": arg_int("max_depth"),
        "max_height": arg_int("max_height"),
        "material": request.args.get("material") or None,
        "color": request.args.get("color") or None,
        "in_stock": arg_bool("in_stock"),
    }
    page = arg_int("page", 1, minimum=1)
    page_size = arg_int("page_size", catalog.DEFAULT_PAGE_SIZE, minimum=1)
    result = catalog.search_catalog(load_catalog(), params, request.args.get("sort", "name"), page, page_size)
    for item in result["items"]:
        item.pop("sold", None)                 # служебное поле для сортировки
    return respond(result)


@bp.get("/products/<int:product_id>")
@roles_required(*ALL_ROLES)
def product_detail(product_id):
    product = fetch_one("""
        SELECT p.*, c.name AS category, s.name AS supplier, s.lead_time_days
        FROM product p JOIN category c ON c.id = p.category_id JOIN supplier s ON s.id = p.supplier_id
        WHERE p.id = %s
    """, (product_id,))
    if product is None:
        not_found("Товар не найден")
    product["stock"] = fetch_all("""
        SELECT w.id AS warehouse_id, w.name AS warehouse, w.type, s.quantity, s.reserved
        FROM stock s JOIN warehouse w ON w.id = s.warehouse_id
        WHERE s.product_id = %s ORDER BY w.id
    """, (product_id,))
    product["available"] = sum(s["quantity"] - s["reserved"] for s in product["stock"])
    return respond(product)


@bp.get("/promotions")
@roles_required(*ALL_ROLES)
def promotions():
    rows = fetch_all("""
        SELECT pr.id, pr.name, pr.type, pr.category_id, c.name AS category, pr.min_items,
               pr.discount_percent, pr.starts_at, pr.ends_at
        FROM promotion pr LEFT JOIN category c ON c.id = pr.category_id ORDER BY pr.starts_at
    """)
    if arg_bool("active"):
        today = date.today()
        rows = [r for r in rows if r["starts_at"] <= today <= r["ends_at"]]
    return respond(rows)
