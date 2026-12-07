"""Расчёт стоимости заказа: скидки, доставка, подъём, сборка, предоплата.

Бизнес-правила (см. docs/database.md):
  * скидки не суммируются — выбирается наибольшая;
  * доставка = базовый тариф зоны + (этаж − 1) × тариф подъёма, если нет лифта;
  * сборка = 10 % стоимости товаров, требующих сборки, но не меньше 1000 руб.;
  * предоплата = 50 % суммы заказа.

Позиция заказа (line) — словарь: product_id, price, quantity, category_id, needs_assembly.
"""
from decimal import Decimal, ROUND_HALF_UP

CENT = Decimal("0.01")
ASSEMBLY_RATE = Decimal("0.10")
ASSEMBLY_MIN = Decimal("1000")
PREPAYMENT_RATE = Decimal("0.5")
LOYALTY_SOURCE = "Карта лояльности"


def money(value):
    """Округление до копеек по правилам бухгалтерии (половина — вверх)."""
    return Decimal(value).quantize(CENT, rounding=ROUND_HALF_UP)


def subtotal(lines):
    return money(sum(line["price"] * line["quantity"] for line in lines))


def loyalty_levels_for(total_spent, levels):
    """Текущий и следующий уровень карты лояльности по сумме покупок."""
    current, following = None, None
    for level in sorted(levels, key=lambda lv: lv["min_total"]):
        if total_spent >= level["min_total"]:
            current = level
        elif following is None:
            following = level
    return current, following


def discount_candidates(lines, total_spent, levels, promotions, day):
    """Все скидки, на которые заказ имеет право — O(k · p).

    k — позиций в заказе, p — акций. Возвращает [{source, amount}] только с amount > 0.
    """
    total = subtotal(lines)
    candidates = []

    level, _ = loyalty_levels_for(total_spent, levels)
    if level is not None and level["discount_percent"] > 0:
        candidates.append({"source": LOYALTY_SOURCE,
                           "amount": money(total * level["discount_percent"] / 100)})

    items_count = sum(line["quantity"] for line in lines)
    for promo in promotions:
        if not promo["starts_at"] <= day <= promo["ends_at"]:
            continue
        if promo["type"] == "category":
            # акция на категорию действует только на товары этой категории
            base = sum(line["price"] * line["quantity"] for line in lines
                       if line["category_id"] == promo["category_id"])
            amount = money(base * promo["discount_percent"] / 100)
        elif items_count >= promo["min_items"]:
            # акция «комплект» — на весь заказ
            amount = money(total * promo["discount_percent"] / 100)
        else:
            continue
        if amount > 0:
            candidates.append({"source": f"Акция «{promo['name']}»", "amount": amount})
    return [c for c in candidates if c["amount"] > 0]


def best_discount(candidates):
    """Наибольшая скидка (при равенстве — первая найденная) или None — O(m)."""
    best = None
    for cand in candidates:
        if best is None or cand["amount"] > best["amount"]:
            best = cand
    return best


def delivery_cost(zone, floor, has_elevator):
    """Стоимость доставки по тарифу зоны с учётом подъёма без лифта."""
    lift = 0 if has_elevator else max(floor - 1, 0) * zone["floor_cost"]
    return money(zone["base_cost"] + lift)


def assembly_cost(lines):
    """10 % стоимости товаров, требующих сборки, но не меньше 1000 руб."""
    base = sum(line["price"] * line["quantity"] for line in lines if line["needs_assembly"])
    if base == 0:
        return money(0)
    return money(max(ASSEMBLY_MIN, (base * ASSEMBLY_RATE).quantize(Decimal("1"), rounding=ROUND_HALF_UP)))


def prepayment_amount(total):
    return money(total * PREPAYMENT_RATE)


def quote(lines, total_spent, levels, promotions, day, zone=None, floor=1, has_elevator=True,
          with_assembly=False):
    """Полный расчёт стоимости заказа."""
    sub = subtotal(lines)
    candidates = discount_candidates(lines, total_spent, levels, promotions, day)
    chosen = best_discount(candidates)
    discount = chosen["amount"] if chosen else money(0)
    delivery = delivery_cost(zone, floor, has_elevator) if zone is not None else money(0)
    assembly = assembly_cost(lines) if with_assembly else money(0)
    total = money(sub - discount + delivery + assembly)
    return {
        "subtotal": sub,
        "discounts": candidates,
        "discount": chosen,
        "delivery_cost": delivery,
        "assembly_cost": assembly,
        "total": total,
        "prepayment": prepayment_amount(total),
    }
