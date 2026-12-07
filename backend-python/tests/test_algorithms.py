"""Модульные тесты алгоритмов (без базы данных)."""
from datetime import date, timedelta
from decimal import Decimal as D

import pytest

from furniture import catalog, delivery, orders, pricing, reports, stock
from furniture.auth import decode_token, hash_password, make_token, verify_password


# ====================================================================== каталог

def product(pid, name, price, cat=1, w=100, d=50, h=80, material="ЛДСП", color="Белый", available=1, sold=0):
    return {"id": pid, "sku": f"X-{pid:03d}", "name": name, "category_id": cat, "price": D(price),
            "width_cm": w, "depth_cm": d, "height_cm": h, "material": material, "color": color,
            "available": available, "sold": sold}


CATALOG = [
    product(1, "Диван «Осло»", 64990, cat=1, w=230, material="Букле", sold=5),
    product(2, "Диван малый «Скай»", 38990, cat=1, w=160, available=0, sold=1),
    product(3, "Шкаф «Модерн»", 12990, cat=2, w=45, h=200, sold=9),
    product(4, "Стул «Эймс»", 4990, cat=3, w=47, color="Чёрный", sold=9),
]


def test_search_by_name_ignores_case():
    found = catalog.filter_products(CATALOG, {"q": "ДИВАН"})
    assert [p["id"] for p in found] == [1, 2]


def test_search_by_sku():
    assert [p["id"] for p in catalog.filter_products(CATALOG, {"q": "x-003"})] == [3]


def test_price_range_inclusive():
    found = catalog.filter_products(CATALOG, {"price_min": D(4990), "price_max": D(38990)})
    assert {p["id"] for p in found} == {2, 3, 4}


def test_fits_by_dimensions():
    # диван шириной 230 не помещается в нишу 200 см
    found = catalog.filter_products(CATALOG, {"category_id": 1, "max_width": 200})
    assert [p["id"] for p in found] == [2]


def test_in_stock_only():
    assert 2 not in {p["id"] for p in catalog.filter_products(CATALOG, {"in_stock": True})}


def test_material_and_color():
    assert [p["id"] for p in catalog.filter_products(CATALOG, {"material": "Букле"})] == [1]
    assert [p["id"] for p in catalog.filter_products(CATALOG, {"color": "Чёрный"})] == [4]


def test_no_filters_returns_all():
    assert len(catalog.filter_products(CATALOG, {})) == 4


@pytest.mark.parametrize("mode, expected", [
    ("price_asc", [4, 3, 2, 1]),
    ("price_desc", [1, 2, 3, 4]),
    ("popular", [4, 3, 1, 2]),            # при равных продажах — по названию
    ("unknown", [1, 2, 4, 3]),            # неизвестный режим — по названию
])
def test_sorting(mode, expected):
    assert [p["id"] for p in catalog.sort_products(CATALOG, mode)] == expected


def test_paginate():
    items = list(range(45))
    page, total = catalog.paginate(items, 3, 20)
    assert page == list(range(40, 45)) and total == 45


def test_paginate_limits():
    page, _ = catalog.paginate(list(range(500)), 0, 1000)
    assert len(page) == catalog.MAX_PAGE_SIZE and page[0] == 0


def test_search_catalog_pipeline():
    result = catalog.search_catalog(CATALOG, {"q": "диван"}, "price_asc", 1, 1)
    assert result["total"] == 2 and result["items"][0]["id"] == 2


def test_filter_values():
    values = catalog.filter_values(CATALOG)
    assert values["price_range"] == {"min": D(4990), "max": D(64990)}
    assert values["colors"] == ["Белый", "Чёрный"]


def test_filter_values_empty():
    assert catalog.filter_values([])["price_range"] == {"min": 0, "max": 0}


# ====================================================================== наличие

SHOWROOM = {"warehouse_id": 1, "type": "showroom", "free": 1}
WAREHOUSE = {"warehouse_id": 2, "type": "warehouse", "free": 3}


def test_merge_items():
    merged = stock.merge_items([{"product_id": 1, "quantity": 1}, {"product_id": 2, "quantity": 1},
                                {"product_id": 1, "quantity": 2}])
    assert merged == [{"product_id": 1, "quantity": 3}, {"product_id": 2, "quantity": 1}]


def test_warehouse_first_then_showroom():
    allocation, missing = stock.allocate(4, [SHOWROOM, WAREHOUSE])
    assert allocation == [{"warehouse_id": 2, "quantity": 3}, {"warehouse_id": 1, "quantity": 1}]
    assert missing == 0


def test_showroom_untouched_when_warehouse_enough():
    allocation, _ = stock.allocate(2, [SHOWROOM, WAREHOUSE])
    assert allocation == [{"warehouse_id": 2, "quantity": 2}]


def test_missing_quantity():
    allocation, missing = stock.allocate(6, [SHOWROOM, WAREHOUSE])
    assert sum(a["quantity"] for a in allocation) == 4 and missing == 2


def test_negative_free_is_ignored():
    allocation, missing = stock.allocate(1, [{"warehouse_id": 2, "type": "warehouse", "free": -1}])
    assert allocation == [] and missing == 1


@pytest.mark.parametrize("requested, missing, status", [(3, 0, "in_stock"), (3, 1, "partial"), (3, 3, "absent")])
def test_status(requested, missing, status):
    assert stock.availability_status(requested, missing) == status


def test_check_availability():
    result = stock.check_availability(
        [{"product_id": 1, "quantity": 2}, {"product_id": 2, "quantity": 1}],
        {1: [WAREHOUSE], 2: []})
    assert result["all_available"] is False
    assert [r["status"] for r in result["items"]] == ["in_stock", "absent"]
    assert result["items"][0]["available"] == 3


# ====================================================================== расчёт стоимости

LEVELS = [
    {"name": "Базовый", "min_total": D(0), "discount_percent": D(0)},
    {"name": "Серебряный", "min_total": D(100000), "discount_percent": D(3)},
    {"name": "Золотой", "min_total": D(300000), "discount_percent": D(5)},
]
DAY = date(2026, 12, 10)
PROMOS = [
    {"name": "Неделя диванов", "type": "category", "category_id": 1, "min_items": 1,
     "discount_percent": D(10), "starts_at": date(2026, 12, 1), "ends_at": date(2026, 12, 31)},
    {"name": "Комплект", "type": "set", "category_id": None, "min_items": 3,
     "discount_percent": D(5), "starts_at": date(2026, 11, 1), "ends_at": date(2027, 1, 31)},
    {"name": "Прошедшая", "type": "category", "category_id": 2, "min_items": 1,
     "discount_percent": D(50), "starts_at": date(2026, 10, 1), "ends_at": date(2026, 10, 31)},
]
SOFA = {"product_id": 2, "price": D(54990), "quantity": 1, "category_id": 1, "needs_assembly": False}
DRESSER = {"product_id": 25, "price": D(14990), "quantity": 1, "category_id": 6, "needs_assembly": True}
CHAIR = {"product_id": 33, "price": D(4990), "quantity": 4, "category_id": 8, "needs_assembly": True}
ZONE = {"base_cost": D(2500), "floor_cost": D(300)}


def test_money_rounds_half_up():
    assert pricing.money(D("10.005")) == D("10.01")


def test_loyalty_levels():
    current, following = pricing.loyalty_levels_for(D(150000), LEVELS)
    assert current["name"] == "Серебряный" and following["name"] == "Золотой"
    current, following = pricing.loyalty_levels_for(D(500000), LEVELS)
    assert current["name"] == "Золотой" and following is None


def test_category_promo_applies_only_to_category():
    cands = pricing.discount_candidates([SOFA, DRESSER], D(0), LEVELS, PROMOS, DAY)
    assert cands == [{"source": "Акция «Неделя диванов»", "amount": D("5499.00")}]


def test_expired_promo_ignored():
    cands = pricing.discount_candidates([dict(DRESSER, category_id=2)], D(0), LEVELS, PROMOS, DAY)
    assert cands == []


def test_set_promo_needs_min_items():
    cands = pricing.discount_candidates([DRESSER, CHAIR], D(0), LEVELS, PROMOS, DAY)   # 5 предметов
    assert {"source": "Акция «Комплект»", "amount": D("1747.50")} in cands


def test_best_discount_is_max_not_sum():
    cands = pricing.discount_candidates([SOFA, DRESSER, CHAIR], D(400000), LEVELS, PROMOS, DAY)
    assert len(cands) == 3
    assert pricing.best_discount(cands)["amount"] == max(c["amount"] for c in cands)


def test_best_discount_tie_keeps_first():
    cands = [{"source": "a", "amount": D(5)}, {"source": "b", "amount": D(5)}]
    assert pricing.best_discount(cands)["source"] == "a"
    assert pricing.best_discount([]) is None


@pytest.mark.parametrize("floor, elevator, cost", [(5, False, "3700.00"), (5, True, "2500.00"),
                                                   (1, False, "2500.00")])
def test_delivery_cost(floor, elevator, cost):
    assert pricing.delivery_cost(ZONE, floor, elevator) == D(cost)


def test_assembly_cost_percent_and_minimum():
    assert pricing.assembly_cost([DRESSER]) == D("1499.00")
    assert pricing.assembly_cost([dict(DRESSER, price=D(3000))]) == D("1000.00")
    assert pricing.assembly_cost([SOFA]) == D("0.00")


def test_quote_matches_api_example():
    """Пример из docs/api.md."""
    result = pricing.quote([SOFA, DRESSER], D(0), LEVELS, PROMOS, DAY, zone=ZONE, floor=5,
                           has_elevator=False, with_assembly=True)
    assert result["subtotal"] == D("69980.00")
    assert result["total"] == D("69680.00")
    assert result["prepayment"] == D("34840.00")


def test_quote_total_formula():
    r = pricing.quote([SOFA, CHAIR], D(120000), LEVELS, PROMOS, DAY)
    assert r["total"] == r["subtotal"] - r["discount"]["amount"] + r["delivery_cost"] + r["assembly_cost"]
    assert r["delivery_cost"] == 0 and r["assembly_cost"] == 0


# ====================================================================== доставка

CREWS = [{"id": 1, "name": "Бригада №1", "max_orders_per_day": 2, "max_volume_m3": D(10)},
         {"id": 2, "name": "Бригада №2", "max_orders_per_day": 1, "max_volume_m3": D(20)}]
START = date(2026, 12, 10)


def test_order_volume():
    lines = [{"width_cm": 200, "depth_cm": 100, "height_cm": 50, "quantity": 2}]
    assert delivery.order_volume(lines) == D("2.00")


def test_first_slots_on_start_day():
    slots = delivery.find_slots(D(1), START, CREWS, {})
    assert [(s["date"], s["crew_id"]) for s in slots] == [(START, 1), (START, 2), (START + timedelta(1), 1)]


def test_full_crew_is_skipped():
    load = {(START, 1): (2, D(1))}                         # у бригады 1 уже 2 заказа
    slot = delivery.find_slots(D(1), START, CREWS, load, count=1)[0]
    assert slot["crew_id"] == 2


def test_volume_limit():
    # 15 м³ не помещаются в бригаду 1 (10 м³), подходит только бригада 2
    slots = delivery.find_slots(D(15), START, CREWS, {}, count=2)
    assert all(s["crew_id"] == 2 for s in slots)
    assert slots[1]["date"] == START + timedelta(1)


def test_whole_day_busy_moves_to_next_day():
    load = {(START, 1): (2, D(0)), (START, 2): (1, D(0))}
    assert delivery.find_slots(D(1), START, CREWS, load, count=1)[0]["date"] == START + timedelta(1)


def test_too_big_order_has_no_slots():
    assert delivery.find_slots(D(50), START, CREWS, {}, max_days=5) == []


def test_crew_for_date():
    assert delivery.crew_for_date(D(1), START, CREWS, {})["crew_id"] == 1
    busy = {(START, 1): (2, D(0)), (START, 2): (1, D(0))}
    assert delivery.crew_for_date(D(1), START, CREWS, busy) is None


# ====================================================================== отчёты

LINES = [
    {"product_id": 1, "sku": "A", "name": "a", "category": "Диваны", "quantity": 1, "revenue": D(800)},
    {"product_id": 2, "sku": "B", "name": "b", "category": "Шкафы", "quantity": 3, "revenue": D(150)},
    {"product_id": 1, "sku": "A", "name": "a", "category": "Диваны", "quantity": 1, "revenue": D(0)},
    {"product_id": 3, "sku": "C", "name": "c", "category": "Стулья", "quantity": 4, "revenue": D(50)},
]


def test_sales_by_day():
    rows = reports.sales_by_day([{"created_at": date(2026, 12, 2), "total": D(10)},
                                 {"created_at": date(2026, 12, 1), "total": D(5)},
                                 {"created_at": date(2026, 12, 2), "total": D(7)}])
    assert rows == [{"date": date(2026, 12, 1), "orders": 1, "revenue": D(5)},
                    {"date": date(2026, 12, 2), "orders": 2, "revenue": D(17)}]


def test_sales_by_category_sorted_by_revenue():
    rows = reports.sales_by_category(LINES)
    assert [r["category"] for r in rows] == ["Диваны", "Шкафы", "Стулья"]
    assert rows[0]["quantity"] == 2


def test_top_products_by_quantity():
    assert [r["sku"] for r in reports.top_products(LINES, 2)] == ["C", "B"]


def test_abc_classes():
    products = [{"product_id": 1, "sku": "A", "name": "a", "revenue": D(800)},
                {"product_id": 2, "sku": "B", "name": "b", "revenue": D(150)},
                {"product_id": 3, "sku": "C", "name": "c", "revenue": D(50)},
                {"product_id": 4, "sku": "D", "name": "d", "revenue": D(0)}]
    result = reports.abc_analysis(products)
    assert [i["class"] for i in result["items"]] == ["A", "B", "C", "C"]
    assert result["items"][-1]["cumulative_share"] == D("100.00")
    assert result["summary"]["A"] == {"count": 1, "share": D("80.00")}


def test_abc_empty():
    result = reports.abc_analysis([])
    assert result["total_revenue"] == 0 and result["items"] == []


# ====================================================================== статусы заказа

def test_payment_amounts():
    assert orders.payment_amount("full", D(1000), D(0)) == D("1000.00")
    assert orders.payment_amount("prepayment", D("1001"), D(0)) == D("500.50")
    assert orders.payment_amount("balance", D(1000), D(400)) == D("600.00")


@pytest.mark.parametrize("kind, method, status, paid, ok", [
    ("full", "card", "reserved", 0, True),
    ("prepayment", "cash", "reserved", 0, True),
    ("prepayment", "installment", "reserved", 0, False),   # рассрочка только на всю сумму
    ("full", "card", "paid", 1000, False),
    ("balance", "card", "partially_paid", 500, True),
    ("balance", "card", "shipped", 500, True),             # остаток при доставке
    ("balance", "card", "shipped", 1000, False),           # уже оплачено
    ("refund", "card", "reserved", 0, False),
    ("full", "bitcoin", "reserved", 0, False),
])
def test_payment_error(kind, method, status, paid, ok):
    assert (orders.payment_error(kind, method, status, D(1000), D(paid)) is None) == ok


@pytest.mark.parametrize("status, paid, missing, expected", [
    ("reserved", 1000, False, "paid"),
    ("reserved", 500, False, "partially_paid"),
    ("reserved", 500, True, "awaiting_supply"),
    ("shipped", 1000, False, "shipped"),
])
def test_status_after_payment(status, paid, missing, expected):
    assert orders.status_after_payment(status, D(1000), D(paid), missing) == expected


def test_transitions():
    assert orders.status_after_supply(D(10), D(10)) == "paid"
    assert orders.status_after_supply(D(10), D(5)) == "partially_paid"
    assert orders.can_ship("paid") and not orders.can_ship("awaiting_supply")
    assert orders.can_complete("shipped", D(10), D(10)) and not orders.can_complete("shipped", D(10), D(5))
    assert orders.can_cancel("reserved") and not orders.can_cancel("shipped")


# ====================================================================== авторизация

def test_password_roundtrip():
    stored = hash_password("1234", salt="abc", iterations=1000)
    assert verify_password("1234", stored) and not verify_password("4321", stored)


def test_seed_hash_format():
    """Хеш из db/02_seed.sql для пароля 1234."""
    stored = hash_password("1234", salt="frt-salt-cashier1")
    assert stored.startswith("pbkdf2_sha256$100000$frt-salt-cashier1$")


@pytest.mark.parametrize("stored", ["", "garbage", "md5$1$a$b"])
def test_bad_hash(stored):
    assert verify_password("1234", stored) is False


def test_token():
    secret = "x" * 32
    token = make_token({"id": 3, "role": "cashier", "full_name": "Кассир"}, secret, 1)
    assert decode_token(token, secret) == {"id": 3, "role": "cashier", "full_name": "Кассир"}
    assert decode_token(token, "y" * 32) is None
    assert decode_token(make_token({"id": 3, "role": "cashier", "full_name": "К"}, secret, -1), secret) is None
