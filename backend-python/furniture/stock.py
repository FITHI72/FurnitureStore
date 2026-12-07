"""Проверка наличия и выбор места хранения (резервирование).

Правило: товар берётся сначала с центрального склада, затем из торгового
зала — выставочный образец продаётся в последнюю очередь.
"""

# Порядок обхода мест хранения: меньшее число — раньше
PLACE_PRIORITY = {"warehouse": 0, "showroom": 1}


def merge_items(items):
    """Объединяет повторяющиеся товары в одной позиции, сохраняя порядок.

    [{"product_id": 1, "quantity": 1}, {"product_id": 1, "quantity": 2}]
    → [{"product_id": 1, "quantity": 3}]
    """
    merged = {}
    for item in items:
        pid = item["product_id"]
        merged[pid] = merged.get(pid, 0) + item["quantity"]
    return [{"product_id": pid, "quantity": qty} for pid, qty in merged.items()]


def allocate(requested, places):
    """Жадно распределяет нужное количество по местам хранения.

    places — список словарей {warehouse_id, type, free}, где free = quantity − reserved.
    Возвращает (распределение [{warehouse_id, quantity}], недостающее количество).
    Сложность O(w log w), w — число мест хранения (на практике w = 2).
    """
    ordered = sorted(places, key=lambda pl: (PLACE_PRIORITY.get(pl["type"], 9), pl["warehouse_id"]))
    allocation = []
    left = requested
    for place in ordered:
        if left == 0:
            break
        take = min(left, max(place["free"], 0))
        if take > 0:
            allocation.append({"warehouse_id": place["warehouse_id"], "quantity": take})
            left -= take
    return allocation, left


def availability_status(requested, missing):
    """in_stock — хватает, partial — частично, absent — нет совсем."""
    if missing == 0:
        return "in_stock"
    if missing < requested:
        return "partial"
    return "absent"


def check_availability(items, stock_by_product):
    """Проверка наличия всех позиций заказа — O(k · w).

    items — [{product_id, quantity}], stock_by_product — {product_id: [места хранения]}.
    """
    result = []
    for item in merge_items(items):
        places = stock_by_product.get(item["product_id"], [])
        allocation, missing = allocate(item["quantity"], places)
        result.append({
            "product_id": item["product_id"],
            "requested": item["quantity"],
            "available": sum(max(pl["free"], 0) for pl in places),
            "status": availability_status(item["quantity"], missing),
            "allocation": allocation,
            "missing": missing,
        })
    return {"all_available": all(r["missing"] == 0 for r in result), "items": result}
