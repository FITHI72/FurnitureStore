"""Интеграционные тесты API: реальные HTTP-запросы к приложению и тестовой БД.

Тестовые сценарии повторяют бизнес-процесс из BPMN-модели:
подборка на планшете → касса → оплата → доставка → отгрузка → выполнение.
"""
from datetime import date, timedelta


def product_stock(client, headers, product_id):
    stock = client.get(f"/api/products/{product_id}", headers=headers).json["stock"]
    return {s["type"]: (s["quantity"], s["reserved"]) for s in stock}


def new_customer(client, headers, phone):
    resp = client.post("/api/customers", headers=headers, json={"full_name": "Тестовый Покупатель", "phone": phone})
    assert resp.status_code == 201, resp.json
    return resp.json["id"]


# ====================================================================== доступ

def test_login_wrong_password(client):
    resp = client.post("/api/auth/login", json={"login": "cashier1", "password": "0000"})
    assert resp.status_code == 401 and resp.json["error"]["code"] == "UNAUTHORIZED"


def test_requests_without_token_are_rejected(client):
    assert client.get("/api/products").status_code == 401


def test_consultant_cannot_open_cashier_methods(client, auth):
    resp = client.get("/api/orders", headers=auth("consultant1"))
    assert resp.status_code == 403 and resp.json["error"]["code"] == "FORBIDDEN"


def test_me(client, auth):
    assert client.get("/api/auth/me", headers=auth("admin")).json["role"] == "admin"


def test_unknown_route_returns_json_error(client, auth):
    assert client.get("/api/nothing", headers=auth("admin")).json["error"]["code"] == "NOT_FOUND"


# ====================================================================== каталог

def test_catalog_filter_and_sort(client, auth):
    resp = client.get("/api/products?category_id=1&max_width=230&sort=price_asc", headers=auth("consultant1"))
    prices = [p["price"] for p in resp.json["items"]]
    assert resp.json["total"] == len(prices) > 0
    assert prices == sorted(prices)
    assert all(p["width_cm"] <= 230 for p in resp.json["items"])


def test_catalog_pagination(client, auth):
    resp = client.get("/api/products?page=2&page_size=15", headers=auth("consultant1"))
    assert resp.json["total"] == 40 and len(resp.json["items"]) == 15


def test_catalog_bad_parameter(client, auth):
    resp = client.get("/api/products?price_min=abc", headers=auth("consultant1"))
    assert resp.status_code == 400


def test_product_card_and_404(client, auth):
    headers = auth("consultant1")
    card = client.get("/api/products/1", headers=headers).json
    assert card["sku"] == "D-001" and card["stock"]
    assert client.get("/api/products/9999", headers=headers).status_code == 404


def test_categories_filters_promotions(client, auth):
    headers = auth("consultant1")
    assert sum(c["product_count"] for c in client.get("/api/categories", headers=headers).json) == 40
    assert client.get("/api/filters", headers=headers).json["materials"]
    assert len(client.get("/api/promotions", headers=headers).json) == 4


# ====================================================================== основной сценарий

def test_full_sale_with_delivery(client, auth):
    consultant, cashier = auth("consultant1"), auth("cashier1")

    # 1. консультант формирует подборку на планшете
    sel = client.post("/api/selections", headers=consultant,
                      json={"items": [{"product_id": 2, "quantity": 1}, {"product_id": 25, "quantity": 1}]})
    assert sel.status_code == 201 and sel.json["code"].startswith("П-")
    code = sel.json["code"]

    # 2. кассир открывает подборку по номеру
    assert client.get(f"/api/selections/{code}", headers=cashier).json["subtotal"] == 54990 + 14990

    # 3. новый покупатель, расчёт стоимости
    customer_id = new_customer(client, cashier, "+7 900 111-22-33")
    delivery = {"address": "г. Москва, ул. Тестовая, д. 1", "zone_id": 2, "floor": 5,
                "has_elevator": False, "need_assembly": True}
    quote = client.post("/api/pricing/quote", headers=cashier,
                        json={"customer_id": customer_id, "items": sel.json["items"], "delivery": delivery,
                              "assembly": True}).json
    assert quote["delivery_cost"] == 3700 and quote["assembly_cost"] == 1499

    # 4. оформление заказа — товар резервируется
    before = product_stock(client, cashier, 2)
    order = client.post("/api/orders", headers=cashier,
                        json={"selection_code": code, "customer_id": customer_id,
                              "items": [{"product_id": 2, "quantity": 1}, {"product_id": 25, "quantity": 1}],
                              "delivery": delivery})
    assert order.status_code == 201, order.json
    order_id, total = order.json["id"], order.json["total"]
    assert order.json["status"] == "reserved" and total == quote["total"]
    assert product_stock(client, cashier, 2)["warehouse"][1] == before["warehouse"][1] + 1
    assert client.get(f"/api/selections/{code}", headers=cashier).json["status"] == "converted"

    # 5. предоплата 50 %
    pay = client.post(f"/api/orders/{order_id}/payments", headers=cashier,
                      json={"kind": "prepayment", "method": "card"})
    assert pay.status_code == 201 and pay.json["order_status"] == "partially_paid"
    assert pay.json["paid_total"] + pay.json["due"] == total

    # 6. планирование доставки: не раньше чем через 2 дня
    slots = client.get(f"/api/delivery/slots?order_id={order_id}", headers=cashier).json
    assert slots["volume_m3"] > 0 and len(slots["slots"]) == 3
    assert date.fromisoformat(slots["slots"][0]["date"]) >= date.today() + timedelta(days=2)
    planned = client.post(f"/api/orders/{order_id}/delivery/schedule", headers=cashier)
    assert planned.status_code == 200 and planned.json["crew_id"] is not None
    day = planned.json["scheduled_date"]
    schedule = client.get(f"/api/deliveries?date={day}", headers=cashier).json
    assert any(o["order_id"] == order_id for crew in schedule["crews"] for o in crew["orders"])

    # 7. отгрузка: остаток и резерв уменьшаются
    assert client.post(f"/api/orders/{order_id}/ship", headers=cashier).json["status"] == "shipped"
    after = product_stock(client, cashier, 2)["warehouse"]
    assert after == (before["warehouse"][0] - 1, before["warehouse"][1])

    # 8. закрыть заказ нельзя, пока не оплачен остаток
    assert client.post(f"/api/orders/{order_id}/complete", headers=cashier).status_code == 409
    balance = client.post(f"/api/orders/{order_id}/payments", headers=cashier,
                          json={"kind": "balance", "method": "cash"})
    assert balance.json["due"] == 0 and balance.json["order_status"] == "shipped"

    # 9. заказ выполнен, сумма покупок клиента выросла
    done = client.post(f"/api/orders/{order_id}/complete", headers=cashier).json
    assert done["status"] == "completed" and done["delivery"]["status"] == "delivered"
    card = client.get(f"/api/customers/{customer_id}", headers=cashier).json
    assert card["total_spent"] == total and card["orders"][0]["id"] == order_id


def test_cancel_releases_reserve(client, auth):
    cashier = auth("cashier2")
    customer_id = new_customer(client, cashier, "+7 900 222-33-44")
    before = product_stock(client, cashier, 3)
    order = client.post("/api/orders", headers=cashier,
                        json={"customer_id": customer_id, "items": [{"product_id": 3, "quantity": 1}]}).json
    assert order["delivery"] is None                           # самовывоз
    client.post(f"/api/orders/{order['id']}/payments", headers=cashier, json={"kind": "full", "method": "card"})
    cancelled = client.post(f"/api/orders/{order['id']}/cancel", headers=cashier).json
    assert cancelled["status"] == "cancelled"
    assert product_stock(client, cashier, 3) == before
    assert client.post(f"/api/orders/{order['id']}/cancel", headers=cashier).status_code == 409


def test_order_waits_for_supply(client, auth):
    cashier = auth("cashier1")
    low = [s for s in client.get("/api/stock?low=true", headers=cashier).json if s["available"] == 0]
    product_id = low[0]["product_id"]                           # товара нет нигде
    customer_id = new_customer(client, cashier, "+7 900 333-44-55")

    check = client.post("/api/availability", headers=cashier,
                        json={"items": [{"product_id": product_id, "quantity": 2}]}).json
    assert check["all_available"] is False and check["items"][0]["status"] == "absent"

    order = client.post("/api/orders", headers=cashier,
                        json={"customer_id": customer_id, "items": [{"product_id": product_id, "quantity": 2}]}).json
    assert order["supply_requests"][0]["status"] == "sent"
    paid = client.post(f"/api/orders/{order['id']}/payments", headers=cashier, json={"kind": "full", "method": "card"})
    assert paid.json["order_status"] == "awaiting_supply"
    assert client.post(f"/api/orders/{order['id']}/ship", headers=cashier).status_code == 409

    received = client.post(f"/api/supply-requests/{order['supply_requests'][0]['id']}/receive", headers=cashier)
    assert received.json["status"] == "received"
    detail = client.get(f"/api/orders/{order['id']}", headers=cashier).json
    assert detail["status"] == "paid" and all(i["warehouse_id"] for i in detail["items"])
    assert client.post(f"/api/orders/{order['id']}/ship", headers=cashier).json["status"] == "shipped"


def test_delivery_waits_for_supply(client, auth):
    cashier = auth("cashier1")
    absent = [s["product_id"] for s in client.get("/api/stock?low=true", headers=cashier).json if s["available"] == 0]
    product_id = absent[-1]
    customer_id = new_customer(client, cashier, "+7 900 666-77-88")
    order = client.post("/api/orders", headers=cashier, json={
        "customer_id": customer_id, "items": [{"product_id": product_id, "quantity": 1}],
        "delivery": {"address": "г. Москва, ул. Тестовая, д. 2", "zone_id": 1}}).json
    expected = date.fromisoformat(order["supply_requests"][0]["expected_date"])
    slots = client.get(f"/api/delivery/slots?order_id={order['id']}", headers=cashier).json["slots"]
    assert date.fromisoformat(slots[0]["date"]) == expected + timedelta(days=1)
    too_early = client.post(f"/api/orders/{order['id']}/delivery/schedule", headers=cashier,
                            json={"date": (expected - timedelta(days=1)).isoformat()})
    assert too_early.status_code == 400


# ====================================================================== проверки ввода

def test_payment_validation(client, auth):
    cashier = auth("cashier1")
    customer_id = new_customer(client, cashier, "+7 900 444-55-66")
    order = client.post("/api/orders", headers=cashier,
                        json={"customer_id": customer_id, "items": [{"product_id": 33, "quantity": 2}]}).json
    url = f"/api/orders/{order['id']}/payments"
    assert client.post(url, headers=cashier, json={"kind": "gift", "method": "card"}).status_code == 400
    assert client.post(url, headers=cashier, json={"kind": "prepayment", "method": "installment"}).status_code == 400
    assert client.post(url, headers=cashier, json={"kind": "balance", "method": "card"}).status_code == 409
    assert client.post(url, headers=cashier, json={"kind": "full", "method": "installment"}).status_code == 201
    assert client.post(url, headers=cashier, json={"kind": "full", "method": "card"}).status_code == 409


def test_order_validation(client, auth):
    cashier = auth("cashier1")
    bad_product = client.post("/api/orders", headers=cashier,
                              json={"customer_id": 1, "items": [{"product_id": 999, "quantity": 1}]})
    assert bad_product.status_code == 400
    no_items = client.post("/api/orders", headers=cashier, json={"customer_id": 1, "items": []})
    assert no_items.status_code == 400
    no_customer = client.post("/api/orders", headers=cashier,
                              json={"customer_id": 999, "items": [{"product_id": 1, "quantity": 1}]})
    assert no_customer.status_code == 404
    pickup_slots = client.get("/api/delivery/slots?order_id=1", headers=cashier)
    assert pickup_slots.status_code in (200, 409)


def test_duplicate_customer_phone(client, auth):
    cashier = auth("cashier1")
    new_customer(client, cashier, "+7 900 555-66-77")
    again = client.post("/api/customers", headers=cashier, json={"full_name": "Дубль", "phone": "+7 900 555-66-77"})
    assert again.status_code == 409
    found = client.get("/api/customers?phone=5556677", headers=cashier).json
    assert len(found) == 1


def test_selection_lifecycle(client, auth):
    consultant = auth("consultant2")
    code = client.post("/api/selections", headers=consultant,
                       json={"items": [{"product_id": 5, "quantity": 1}]}).json["code"]
    updated = client.put(f"/api/selections/{code}/items", headers=consultant,
                         json={"items": [{"product_id": 5, "quantity": 2}, {"product_id": 10, "quantity": 1}]})
    assert len(updated.json["items"]) == 2
    open_codes = [s["code"] for s in client.get("/api/selections?status=open", headers=consultant).json]
    assert code in open_codes
    assert client.post(f"/api/selections/{code}/cancel", headers=consultant).json["status"] == "cancelled"
    assert client.put(f"/api/selections/{code}/items", headers=consultant,
                      json={"items": [{"product_id": 5, "quantity": 1}]}).status_code == 409


# ====================================================================== отчёты

def test_reports(client, auth):
    admin = auth("admin")
    period = "date_from=2026-10-01&date_to=2030-01-01"
    by_day = client.get(f"/api/reports/sales?{period}&group_by=day", headers=admin).json
    by_cat = client.get(f"/api/reports/sales?{period}&group_by=category", headers=admin).json
    assert by_day["rows"] and by_cat["rows"]
    top = client.get(f"/api/reports/top-products?{period}&limit=5", headers=admin).json["items"]
    assert len(top) == 5 and top[0]["quantity"] >= top[-1]["quantity"]
    abc = client.get(f"/api/reports/abc?{period}", headers=admin).json
    assert len(abc["items"]) == 40
    assert abs(sum(s["share"] for s in abc["summary"].values()) - 100) < 0.05
    assert client.get("/api/reports/sales?group_by=week", headers=admin).status_code == 400
