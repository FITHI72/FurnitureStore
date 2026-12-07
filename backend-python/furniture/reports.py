"""Отчёты: выручка по дням и категориям, топ товаров, ABC-анализ."""
from decimal import Decimal, ROUND_HALF_UP

ABC_LIMITS = (Decimal(80), Decimal(95))   # A — до 80 %, B — до 95 %, C — остальное


def _pct(part, whole):
    if whole == 0:
        return Decimal("0.00")
    return (Decimal(part) * 100 / Decimal(whole)).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)


def sales_by_day(orders):
    """orders — [{created_at (date), total}] → [{date, orders, revenue}] по возрастанию даты — O(n log n)."""
    groups = {}
    for order in orders:
        day = order["created_at"]
        count, revenue = groups.get(day, (0, Decimal(0)))
        groups[day] = (count + 1, revenue + order["total"])
    return [{"date": day, "orders": c, "revenue": r} for day, (c, r) in sorted(groups.items())]


def sales_by_category(lines):
    """lines — [{category, quantity, revenue}] → по убыванию выручки — O(n log n)."""
    groups = {}
    for line in lines:
        qty, revenue = groups.get(line["category"], (0, Decimal(0)))
        groups[line["category"]] = (qty + line["quantity"], revenue + line["revenue"])
    rows = [{"category": cat, "quantity": q, "revenue": r} for cat, (q, r) in groups.items()]
    return sorted(rows, key=lambda r: (-r["revenue"], r["category"]))


def aggregate_by_product(lines):
    """lines — [{product_id, sku, name, quantity, revenue}] → сумма по каждому товару (хеш-таблица) — O(n)."""
    totals = {}
    for line in lines:
        row = totals.setdefault(line["product_id"], {"product_id": line["product_id"], "sku": line["sku"],
                                                     "name": line["name"], "quantity": 0,
                                                     "revenue": Decimal(0)})
        row["quantity"] += line["quantity"]
        row["revenue"] += line["revenue"]
    return list(totals.values())


def top_products(lines, limit=10):
    rows = aggregate_by_product(lines)
    rows.sort(key=lambda r: (-r["quantity"], -r["revenue"], r["sku"]))
    return rows[:limit]


def abc_class(cumulative_before):
    """Класс определяется долей выручки, накопленной ДО товара:
    товар, «пересекающий» границу 80 %, ещё относится к классу A."""
    if cumulative_before < ABC_LIMITS[0]:
        return "A"
    if cumulative_before < ABC_LIMITS[1]:
        return "B"
    return "C"


def abc_analysis(products):
    """ABC-анализ ассортимента по выручке — O(n log n).

    products — [{product_id, sku, name, revenue}], включая товары с нулевой выручкой.
    """
    rows = sorted(products, key=lambda r: (-r["revenue"], r["sku"]))
    total = sum((r["revenue"] for r in rows), Decimal(0))
    cumulative = Decimal(0)
    items = []
    summary = {cls: {"count": 0, "revenue": Decimal(0)} for cls in "ABC"}
    for row in rows:
        share = _pct(row["revenue"], total)
        cls = abc_class(_pct(cumulative, total))
        cumulative += row["revenue"]
        items.append({**row, "share": share, "cumulative_share": _pct(cumulative, total), "class": cls})
        summary[cls]["count"] += 1
        summary[cls]["revenue"] += row["revenue"]
    return {
        "total_revenue": total,
        "items": items,
        "summary": {cls: {"count": s["count"], "share": _pct(s["revenue"], total)} for cls, s in summary.items()},
    }
