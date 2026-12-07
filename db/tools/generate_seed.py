"""Генератор тестовых данных db/02_seed.sql.

Запуск из корня репозитория:  python db/tools/generate_seed.py
Генерация детерминированная (фиксированный seed), поэтому файл
при повторном запуске получается тем же самым.

Бизнес-правила, по которым считаются суммы исторических заказов,
совпадают с правилами, которые будут реализованы в бэкендах:
  * скидки не суммируются — выбирается наибольшая из: карта лояльности,
    акция на категорию (на товары категории), акция «комплект» (на весь заказ);
  * доставка = базовый тариф зоны + подъём (этаж - 1) * тариф, если нет лифта;
  * сборка = 10 % стоимости товаров, требующих сборки, но не меньше 1000 руб.;
  * предоплата = 50 % суммы заказа.
"""
import hashlib
import random
from datetime import date, datetime, timedelta
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path

random.seed(2026)
OUT = Path(__file__).resolve().parents[1] / "02_seed.sql"
TODAY = date(2026, 12, 8)


def money(x):
    return Decimal(x).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)


def q(s):
    """SQL-литерал."""
    if s is None:
        return "NULL"
    if isinstance(s, bool):
        return "TRUE" if s else "FALSE"
    if isinstance(s, (int, Decimal, float)):
        return str(s)
    if isinstance(s, (date, datetime)):
        return f"'{s.isoformat(sep=' ') if isinstance(s, datetime) else s.isoformat()}'"
    return "'" + str(s).replace("'", "''") + "'"


def insert(table, cols, rows):
    out = [f"INSERT INTO {table} ({', '.join(cols)}) VALUES"]
    out.append(",\n".join("    (" + ", ".join(q(v) for v in r) + ")" for r in rows) + ";")
    return "\n".join(out) + "\n"


def password_hash(password, salt):
    it = 100_000
    h = hashlib.pbkdf2_hmac("sha256", password.encode(), salt.encode(), it).hex()
    return f"pbkdf2_sha256${it}${salt}${h}"


# --------------------------------------------------------------------- справочники
categories = ["Диваны", "Кресла и пуфы", "Кровати", "Матрасы", "Шкафы",
              "Комоды", "Столы", "Стулья", "Тумбы и стеллажи"]
cat_id = {n: i + 1 for i, n in enumerate(categories)}

suppliers = [  # name, phone, email, lead_time_days
    ("Фабрика мягкой мебели «Комфорт»", "+7 495 100-20-30", "order@komfort-mebel.example", 14),
    ("Мебельный комбинат «Северный лес»", "+7 812 200-30-40", "sales@sever-les.example", 21),
    ("Фабрика корпусной мебели «Линия»", "+7 495 300-40-50", "zakaz@liniya.example", 10),
    ("Фабрика «Сон и отдых»", "+7 499 400-50-60", "opt@son-otdyh.example", 7),
]

# sku, name, category, supplier, price, w, d, h, kg, material, color, needs_assembly
P = [
    ("D-001", "Диван угловой «Лофт»", "Диваны", 1, 89990, 280, 170, 85, 95, "Велюр", "Графит", False),
    ("D-002", "Диван-кровать «Модена»", "Диваны", 1, 54990, 220, 100, 90, 70, "Рогожка", "Бежевый", False),
    ("D-003", "Диван прямой «Осло»", "Диваны", 1, 64990, 230, 95, 80, 68, "Букле", "Молочный", False),
    ("D-004", "Диван-кровать «Ричмонд»", "Диваны", 1, 72990, 245, 105, 92, 82, "Велюр", "Изумрудный", False),
    ("D-005", "Диван малый «Скай»", "Диваны", 1, 38990, 160, 85, 82, 42, "Микровелюр", "Серый", False),
    ("K-001", "Кресло «Бергамо»", "Кресла и пуфы", 1, 24990, 80, 85, 95, 22, "Велюр", "Горчичный", False),
    ("K-002", "Кресло-реклайнер «Релакс»", "Кресла и пуфы", 1, 46990, 90, 95, 105, 38, "Экокожа", "Коричневый", False),
    ("K-003", "Кресло «Сканди»", "Кресла и пуфы", 2, 18990, 70, 75, 85, 14, "Рогожка, бук", "Светло-серый", True),
    ("K-004", "Кресло-качалка «Вена»", "Кресла и пуфы", 2, 21990, 65, 100, 100, 16, "Ротанг, берёза", "Натуральный", True),
    ("K-005", "Пуф-банкетка «Прованс»", "Кресла и пуфы", 1, 7990, 90, 40, 45, 8, "Велюр", "Пудровый", False),
    ("B-001", "Кровать «Аврора» 160×200", "Кровати", 4, 49990, 175, 215, 110, 65, "Велюр, ЛДСП", "Серый", True),
    ("B-002", "Кровать «Нордик» 140×200", "Кровати", 2, 36990, 150, 210, 95, 55, "Массив сосны", "Натуральный", True),
    ("B-003", "Кровать с подъёмным механизмом «Милан» 180×200", "Кровати", 4, 69990, 195, 220, 120, 90, "Экокожа", "Белый", True),
    ("B-004", "Кровать детская «Соня» 90×190", "Кровати", 3, 19990, 98, 200, 85, 30, "ЛДСП", "Белый, мята", True),
    ("B-005", "Кровать двухъярусная «Капитан»", "Кровати", 3, 39990, 100, 205, 170, 75, "ЛДСП", "Белый, синий", True),
    ("M-001", "Матрас «Ортопед Плюс» 160×200", "Матрасы", 4, 27990, 160, 200, 24, 32, "Независимые пружины", "Белый", False),
    ("M-002", "Матрас «Комфорт Эко» 140×200", "Матрасы", 4, 18990, 140, 200, 20, 24, "Беспружинный, кокос", "Белый", False),
    ("M-003", "Матрас «Премиум Мемори» 180×200", "Матрасы", 4, 42990, 180, 200, 28, 40, "Пена с памятью", "Серый", False),
    ("M-004", "Матрас детский «Малыш» 90×190", "Матрасы", 4, 8990, 90, 190, 14, 9, "Беспружинный", "Белый", False),
    ("W-001", "Шкаф-купе «Стандарт» 3-дверный", "Шкафы", 3, 45990, 180, 60, 240, 140, "ЛДСП", "Дуб сонома", True),
    ("W-002", "Шкаф распашной «Классика» 2-дверный", "Шкафы", 3, 27990, 90, 55, 210, 75, "ЛДСП", "Белый", True),
    ("W-003", "Шкаф-купе зеркальный «Люкс»", "Шкафы", 3, 68990, 240, 65, 240, 190, "ЛДСП, зеркало", "Венге", True),
    ("W-004", "Шкаф-пенал «Модерн»", "Шкафы", 3, 12990, 45, 40, 200, 38, "ЛДСП", "Белый глянец", True),
    ("W-005", "Гардеробная система «Элемент»", "Шкафы", 3, 39990, 200, 50, 220, 110, "Металл, ЛДСП", "Графит", True),
    ("C-001", "Комод «Мальмё» 4 ящика", "Комоды", 3, 14990, 80, 45, 95, 35, "ЛДСП", "Белый", True),
    ("C-002", "Комод «Прованс» 5 ящиков", "Комоды", 2, 24990, 90, 48, 110, 48, "Массив берёзы", "Слоновая кость", True),
    ("C-003", "Комод «Лайн» 3 ящика", "Комоды", 3, 9990, 70, 40, 75, 25, "ЛДСП", "Дуб", True),
    ("T-001", "Стол обеденный раздвижной «Турин»", "Столы", 3, 29990, 140, 80, 75, 32, "МДФ, металл", "Белый мрамор", True),
    ("T-002", "Стол обеденный «Ларвик»", "Столы", 2, 54990, 180, 90, 76, 60, "Массив дуба", "Натуральный", True),
    ("T-003", "Стол журнальный «Орбита»", "Столы", 3, 8990, 90, 50, 45, 12, "Стекло, металл", "Чёрный", True),
    ("T-004", "Стол письменный «Студент»", "Столы", 3, 11990, 120, 60, 75, 28, "ЛДСП", "Белый, дуб", True),
    ("T-005", "Стол компьютерный угловой «Офис»", "Столы", 3, 15990, 140, 120, 75, 40, "ЛДСП", "Венге", True),
    ("S-001", "Стул «Эймс»", "Стулья", 3, 4990, 47, 53, 82, 5, "Пластик, бук", "Белый", True),
    ("S-002", "Стул мягкий «Верона»", "Стулья", 1, 7990, 48, 58, 95, 7, "Велюр, металл", "Серый", True),
    ("S-003", "Стул барный «Лофт»", "Стулья", 3, 6490, 40, 40, 105, 6, "Металл, экокожа", "Чёрный", True),
    ("S-004", "Стул «Венский»", "Стулья", 2, 5990, 43, 50, 88, 5, "Массив бука", "Орех", True),
    ("R-001", "Тумба ТВ «Линея»", "Тумбы и стеллажи", 3, 16990, 180, 40, 50, 40, "ЛДСП", "Дуб, графит", True),
    ("R-002", "Стеллаж «Каскад»", "Тумбы и стеллажи", 3, 9990, 80, 35, 180, 30, "ЛДСП", "Белый", True),
    ("R-003", "Тумба прикроватная «Нико»", "Тумбы и стеллажи", 3, 4990, 45, 40, 50, 11, "ЛДСП", "Белый", True),
    ("R-004", "Стеллаж «Лофт» металлический", "Тумбы и стеллажи", 3, 12990, 90, 40, 180, 28, "Металл, дерево", "Чёрный", True),
]
products = []
for i, p in enumerate(P, start=1):
    sku, name, cat, sup, price, w, d, h, kg, mat, color, asm = p
    desc = f"{name}. Материал: {mat.lower()}, цвет: {color.lower()}. Габариты {w}×{d}×{h} см."
    products.append(dict(id=i, sku=sku, name=name, cat=cat_id[cat], cat_name=cat, sup=sup,
                         price=money(price), w=w, d=d, h=h, kg=Decimal(kg), mat=mat,
                         color=color, desc=desc, asm=asm))

warehouses = [
    (1, "Торговый зал", "showroom", "г. Москва, ТЦ «Мебельный квартал», 2 этаж, павильон 214"),
    (2, "Центральный склад", "warehouse", "Московская обл., г. Химки, ул. Складская, д. 5"),
]

loyalty = [("Базовый", 0, 0), ("Серебряный", 100000, 3), ("Золотой", 300000, 5), ("Платиновый", 700000, 7)]

employees = [
    (1, "Иванова Анна Сергеевна", "consultant", "consultant1"),
    (2, "Петров Дмитрий Олегович", "consultant", "consultant2"),
    (3, "Смирнова Елена Викторовна", "cashier", "cashier1"),
    (4, "Кузнецов Алексей Игоревич", "cashier", "cashier2"),
    (5, "Соколова Мария Андреевна", "admin", "admin"),
]

promotions = [  # name, type, category, min_items, %, from, to
    ("Осенняя распродажа кресел", "category", "Кресла и пуфы", 1, 15, date(2026, 10, 1), date(2026, 10, 31)),
    ("Неделя диванов", "category", "Диваны", 1, 10, date(2026, 12, 1), date(2026, 12, 31)),
    ("Комплект от 3 предметов", "set", None, 3, 5, date(2026, 11, 1), date(2027, 1, 31)),
    ("Новогодняя скидка на шкафы", "category", "Шкафы", 1, 7, date(2026, 12, 15), date(2027, 1, 15)),
]

zones = [  # name, base, floor
    ("Москва (в пределах МКАД)", 1500, 300),
    ("До 10 км от МКАД", 2500, 300),
    ("От 10 до 30 км от МКАД", 4000, 350),
    ("От 30 до 50 км от МКАД", 6000, 400),
]
crews = [("Бригада №1", 4, 18), ("Бригада №2", 3, 12), ("Бригада №3", 5, 20)]

first = ["Александр", "Мария", "Сергей", "Ольга", "Андрей", "Наталья", "Михаил", "Екатерина",
         "Павел", "Татьяна", "Игорь", "Юлия", "Владимир", "Светлана", "Николай", "Ирина"]
last_m = ["Волков", "Козлов", "Новиков", "Морозов", "Лебедев", "Егоров", "Павлов", "Фёдоров"]
last_f = ["Волкова", "Козлова", "Новикова", "Морозова", "Лебедева", "Егорова", "Павлова", "Фёдорова"]
customers = []
for i in range(1, 19):
    fn = first[(i - 1) % len(first)]
    female = fn.endswith("а") or fn.endswith("я")
    ln = random.choice(last_f if female else last_m)
    customers.append(dict(id=i, name=f"{ln} {fn}", phone=f"+7 9{random.randint(10, 99)} "
                          f"{random.randint(100, 999)}-{random.randint(10, 99)}-{random.randint(10, 99)}",
                          email=f"client{i}@mail.example" if i % 3 else None, spent=Decimal(0),
                          created=datetime(2026, random.randint(1, 9), random.randint(1, 28), 12, 0)))

streets = ["ул. Ленина", "Профсоюзная ул.", "ул. Строителей", "Ленинский пр-т", "ул. Гагарина",
           "Каширское ш.", "ул. Мира", "Варшавское ш.", "ул. Садовая", "Мичуринский пр-т"]

# --------------------------------------------------------------------- расчёты


def loyalty_percent(spent):
    pct = 0
    for _, mn, p in loyalty:
        if spent >= mn:
            pct = p
    return Decimal(pct)


def best_discount(items, spent, day):
    """items: [(product, qty)] -> (сумма скидки, источник)."""
    subtotal = sum(p["price"] * qty for p, qty in items)
    cands = [(money(subtotal * loyalty_percent(spent) / 100), "Карта лояльности")]
    n_items = sum(qty for _, qty in items)
    for name, typ, cat, min_items, pct, d1, d2 in promotions:
        if not (d1 <= day <= d2):
            continue
        if typ == "category":
            base = sum(p["price"] * qty for p, qty in items if p["cat_name"] == cat)
            cands.append((money(base * pct / 100), f"Акция «{name}»"))
        elif n_items >= min_items:
            cands.append((money(subtotal * pct / 100), f"Акция «{name}»"))
    amount, src = max(cands, key=lambda c: c[0])
    return (amount, src) if amount > 0 else (Decimal("0.00"), None)


def delivery_cost(zone, floor, elevator):
    _, base, fc = zones[zone - 1]
    lift = 0 if elevator else (floor - 1) * fc
    return money(base + lift)


def assembly_cost(items):
    base = sum(p["price"] * qty for p, qty in items if p["asm"])
    if base == 0:
        return Decimal("0.00")
    return money(max(Decimal(1000), (base * Decimal("0.10")).quantize(Decimal("1"))))


# --------------------------------------------------------------------- история заказов
stock_wh = {p["id"]: random.randint(2, 12) for p in products}
for pid in random.sample(range(1, len(products) + 1), 5):
    stock_wh[pid] = 0                       # товары, которых нет на складе
stock_show = {p["id"]: (1 if random.random() < 0.7 else 0) for p in products}
reserved = {}                               # (product, warehouse) -> qty

orders, items_rows, payments, deliveries, selections, sel_items, supply = [], [], [], [], [], [], []
crew_load = {}                              # (date, crew) -> [orders, volume]
order_id = item_id = pay_id = deliv_id = sup_id = 0
start = date(2026, 10, 1)

for k in range(46):
    day = start + timedelta(days=int(k * (TODAY - start).days / 46))
    created = datetime(day.year, day.month, day.day, random.randint(10, 20), random.randint(0, 59))
    cust = random.choice(customers)
    n_pos = random.choice([1, 1, 2, 2, 3])
    chosen = random.sample(products, n_pos)
    items = [(p, 1 if p["cat_name"] not in ("Стулья",) else random.choice([2, 4, 6])) for p in chosen]

    age = (TODAY - day).days
    if age > 20:
        status = random.choice(["completed"] * 8 + ["cancelled"])
    elif age > 8:
        status = random.choice(["completed", "completed", "shipped", "paid"])
    else:
        status = random.choice(["reserved", "partially_paid", "paid", "paid", "awaiting_supply"])

    order_id += 1
    sel_code = f"П-{order_id:04d}"
    selections.append((order_id, sel_code, random.choice([1, 2]), created - timedelta(minutes=25), "converted"))
    for p, qty in items:
        sel_items.append((order_id, p["id"], qty))

    subtotal = money(sum(p["price"] * qty for p, qty in items))
    disc, src = best_discount(items, cust["spent"], day)
    need_delivery = random.random() < 0.75
    zone = random.randint(1, 4)
    floor = random.randint(1, 17)
    elevator = floor <= 2 or random.random() < 0.8
    need_asm = need_delivery and any(p["asm"] for p, _ in items) and random.random() < 0.8
    dcost = delivery_cost(zone, floor, elevator) if need_delivery else Decimal("0.00")
    acost = assembly_cost(items) if need_asm else Decimal("0.00")
    total = subtotal - disc + dcost + acost
    number = f"З-{order_id:05d}"
    orders.append((order_id, number, cust["id"], random.choice([3, 4]), order_id, created, status,
                   subtotal, disc, src, dcost, acost, total))

    # позиции и резерв
    for p, qty in items:
        item_id += 1
        wh = 2
        if status == "awaiting_supply" and stock_wh[p["id"]] < qty:
            wh = None
            sup_id += 1
            lead = suppliers[p["sup"] - 1][3]
            supply.append((sup_id, order_id, p["sup"], p["id"], qty, created, day + timedelta(days=lead), "sent"))
        elif status in ("reserved", "partially_paid", "paid", "awaiting_supply"):
            reserved[(p["id"], 2)] = reserved.get((p["id"], 2), 0) + qty
        items_rows.append((item_id, order_id, p["id"], wh, qty, p["price"]))
    if status == "awaiting_supply" and not any(s[1] == order_id for s in supply):
        status = "partially_paid"           # всё оказалось в наличии — ждать поставку не нужно
        orders[-1] = orders[-1][:6] + (status,) + orders[-1][7:]

    # платежи
    paid_at = created + timedelta(minutes=10)
    method = random.choice(["card", "card", "cash", "installment"])
    if status in ("completed", "shipped", "paid"):
        if method != "installment" and random.random() < 0.35 and status != "paid":
            pre = money(total / 2)
            pay_id += 1; payments.append((pay_id, order_id, pre, method, "prepayment", paid_at))
            pay_id += 1; payments.append((pay_id, order_id, total - pre, random.choice(["card", "cash"]),
                                          "balance", paid_at + timedelta(days=3)))
        else:
            pay_id += 1; payments.append((pay_id, order_id, total, method, "full", paid_at))
    elif status in ("partially_paid", "awaiting_supply"):
        pre = money(total / 2)
        pay_id += 1; payments.append((pay_id, order_id, pre, random.choice(["card", "cash"]), "prepayment", paid_at))

    # доставка: ближайший день, где бригада ещё не заполнена
    if need_delivery and status != "cancelled":
        vol = sum(Decimal(p["w"] * p["d"] * p["h"]) / 1_000_000 * qty for p, qty in items)
        d = day + timedelta(days=2)
        crew_id = None
        while crew_id is None:
            for ci, (_, max_o, max_v) in enumerate(crews, start=1):
                o, v = crew_load.get((d, ci), [0, Decimal(0)])
                if o + 1 <= max_o and v + vol <= max_v:
                    crew_id = ci
                    crew_load[(d, ci)] = [o + 1, v + vol]
                    break
            else:
                d += timedelta(days=1)
        if status == "awaiting_supply":
            d, crew_id = None, None
        dstatus = {"completed": "delivered", "shipped": "in_progress"}.get(status, "planned")
        deliv_id += 1
        addr = f"г. Москва, {random.choice(streets)}, д. {random.randint(1, 120)}, кв. {random.randint(1, 300)}"
        deliveries.append((deliv_id, order_id, addr, zone, floor, elevator, need_asm, d, crew_id, dstatus))

    if status == "completed":
        cust["spent"] += total

# несколько открытых подборок, чтобы на кассе было что открыть
sel_id = order_id
for code_n, cons, prods in [(1, 1, [("D-002", 1), ("K-005", 1)]),
                            (2, 2, [("W-001", 1), ("C-001", 1), ("R-003", 2)]),
                            (3, 1, [("T-001", 1), ("S-002", 4)])]:
    sel_id += 1
    selections.append((sel_id, f"П-{sel_id:04d}", cons, datetime(2026, 12, 8, 11, 10 * code_n), "open"))
    for sku, qty in prods:
        pid = next(p["id"] for p in products if p["sku"] == sku)
        sel_items.append((sel_id, pid, qty))

# остатки: склад не меньше резерва
stock_rows = []
for p in products:
    r = reserved.get((p["id"], 2), 0)
    qwh = max(stock_wh[p["id"]], r + (1 if stock_wh[p["id"]] else 0)) if r else stock_wh[p["id"]]
    stock_rows.append((p["id"], 2, qwh, r))
    if stock_show[p["id"]]:
        stock_rows.append((p["id"], 1, stock_show[p["id"]], 0))

# --------------------------------------------------------------------- вывод SQL
sql = ["-- Тестовые данные. Файл сгенерирован скриптом db/tools/generate_seed.py — не править вручную.",
       "-- Пароль всех тестовых сотрудников: 1234", "SET client_encoding = 'UTF8';", "BEGIN;", ""]
sql.append(insert("category", ["id", "name"], [(i + 1, n) for i, n in enumerate(categories)]))
sql.append(insert("supplier", ["id", "name", "phone", "email", "lead_time_days"],
                  [(i + 1, *s) for i, s in enumerate(suppliers)]))
sql.append(insert("product", ["id", "sku", "name", "category_id", "supplier_id", "price", "width_cm", "depth_cm",
                              "height_cm", "weight_kg", "material", "color", "description", "image_url",
                              "needs_assembly", "is_active"],
                  [(p["id"], p["sku"], p["name"], p["cat"], p["sup"], p["price"], p["w"], p["d"], p["h"],
                    p["kg"], p["mat"], p["color"], p["desc"], None, p["asm"], True) for p in products]))
sql.append(insert("warehouse", ["id", "name", "type", "address"], warehouses))
sql.append(insert("stock", ["product_id", "warehouse_id", "quantity", "reserved"], stock_rows))
sql.append(insert("loyalty_level", ["id", "name", "min_total", "discount_percent"],
                  [(i + 1, n, money(m), Decimal(p)) for i, (n, m, p) in enumerate(loyalty)]))
sql.append(insert("customer", ["id", "full_name", "phone", "email", "total_spent", "created_at"],
                  [(c["id"], c["name"], c["phone"], c["email"], money(c["spent"]), c["created"]) for c in customers]))
sql.append(insert("employee", ["id", "full_name", "role", "login", "password_hash"],
                  [(i, n, r, lg, password_hash("1234", f"frt-salt-{lg}")) for i, n, r, lg in employees]))
sql.append(insert("promotion", ["id", "name", "type", "category_id", "min_items", "discount_percent",
                                "starts_at", "ends_at"],
                  [(i + 1, n, t, cat_id[c] if c else None, mi, Decimal(p), d1, d2)
                   for i, (n, t, c, mi, p, d1, d2) in enumerate(promotions)]))
sql.append(insert("delivery_zone", ["id", "name", "base_cost", "floor_cost"],
                  [(i + 1, n, money(b), money(f)) for i, (n, b, f) in enumerate(zones)]))
sql.append(insert("crew", ["id", "name", "max_orders_per_day", "max_volume_m3"],
                  [(i + 1, n, o, Decimal(v)) for i, (n, o, v) in enumerate(crews)]))
sql.append(insert("selection", ["id", "code", "consultant_id", "created_at", "status"], selections))
sql.append(insert("selection_item", ["selection_id", "product_id", "quantity"], sel_items))
sql.append(insert("orders", ["id", "number", "customer_id", "cashier_id", "selection_id", "created_at", "status",
                             "subtotal", "discount_amount", "discount_source", "delivery_cost", "assembly_cost",
                             "total"], orders))
sql.append(insert("order_item", ["id", "order_id", "product_id", "warehouse_id", "quantity", "unit_price"],
                  items_rows))
sql.append(insert("payment", ["id", "order_id", "amount", "method", "kind", "paid_at"], payments))
sql.append(insert("delivery", ["id", "order_id", "address", "zone_id", "floor", "has_elevator", "need_assembly",
                               "scheduled_date", "crew_id", "status"], deliveries))
if supply:
    sql.append(insert("supply_request", ["id", "order_id", "supplier_id", "product_id", "quantity", "created_at",
                                         "expected_date", "status"], supply))
sql.append("-- синхронизация счётчиков SERIAL после вставки с явными id")
for t in ["category", "supplier", "product", "warehouse", "loyalty_level", "customer", "employee", "promotion",
          "selection", "orders", "order_item", "payment", "delivery_zone", "crew", "delivery", "supply_request"]:
    sql.append(f"SELECT setval(pg_get_serial_sequence('{t}', 'id'), COALESCE((SELECT MAX(id) FROM {t}), 1));")
sql.append("\nCOMMIT;\n")
OUT.write_text("\n".join(sql), encoding="utf-8")
print(f"{OUT}: заказов {len(orders)}, позиций {len(items_rows)}, платежей {len(payments)}, "
      f"доставок {len(deliveries)}, заявок поставщикам {len(supply)}")
