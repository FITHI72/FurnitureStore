"""Каталог: поиск, фильтрация, сортировка и постраничный вывод товаров.

Все функции чистые — работают со списком словарей, загруженным из БД,
и не обращаются к базе сами. Товар — словарь с ключами:
id, sku, name, category_id, price, width_cm, depth_cm, height_cm,
material, color, available (свободный остаток), sold (продано штук).
"""

DEFAULT_PAGE_SIZE = 20
MAX_PAGE_SIZE = 100

# Ключ сортировки и признак «по убыванию» для каждого режима из API
SORT_MODES = {
    "price_asc": (lambda p: (p["price"], p["name"]), False),
    "price_desc": (lambda p: (p["price"], p["name"]), True),
    "name": (lambda p: p["name"].lower(), False),
    "popular": (lambda p: (-p["sold"], p["name"].lower()), False),
}


def matches_filters(product, filters):
    """Проверяет один товар на соответствие всем заданным фильтрам — O(1)."""
    query = filters.get("q")
    if query:
        query = query.lower()
        # ищем подстроку в названии или артикуле без учёта регистра
        if query not in product["name"].lower() and query not in product["sku"].lower():
            return False
    if filters.get("category_id") is not None and product["category_id"] != filters["category_id"]:
        return False
    if filters.get("price_min") is not None and product["price"] < filters["price_min"]:
        return False
    if filters.get("price_max") is not None and product["price"] > filters["price_max"]:
        return False
    # «впишется ли»: каждый габарит не больше заданного ограничения
    for dim in ("width", "depth", "height"):
        limit = filters.get(f"max_{dim}")
        if limit is not None and product[f"{dim}_cm"] > limit:
            return False
    if filters.get("material") and product["material"] != filters["material"]:
        return False
    if filters.get("color") and product["color"] != filters["color"]:
        return False
    if filters.get("in_stock") and product["available"] <= 0:
        return False
    return True


def filter_products(products, filters):
    """Линейный проход по каталогу — O(n)."""
    return [p for p in products if matches_filters(p, filters)]


def sort_products(products, mode):
    """Сортировка (Timsort) — O(n log n). Неизвестный режим — сортировка по названию."""
    key, reverse = SORT_MODES.get(mode, SORT_MODES["name"])
    return sorted(products, key=key, reverse=reverse)


def paginate(items, page, page_size):
    """Возвращает (элементы страницы, всего элементов). Страницы нумеруются с 1."""
    page = max(1, page)
    page_size = min(max(1, page_size), MAX_PAGE_SIZE)
    start = (page - 1) * page_size
    return items[start:start + page_size], len(items)


def search_catalog(products, filters, sort_mode="name", page=1, page_size=DEFAULT_PAGE_SIZE):
    """Полный конвейер каталога: фильтр → сортировка → страница.

    Итоговая сложность O(n log n), где n — число товаров в каталоге.
    """
    found = filter_products(products, filters)
    ordered = sort_products(found, sort_mode)
    page_items, total = paginate(ordered, page, page_size)
    return {"items": page_items, "total": total, "page": max(1, page),
            "page_size": min(max(1, page_size), MAX_PAGE_SIZE)}


def filter_values(products):
    """Значения для выпадающих списков фильтров на планшете."""
    materials = sorted({p["material"] for p in products if p["material"]})
    colors = sorted({p["color"] for p in products if p["color"]})
    prices = [p["price"] for p in products]
    return {
        "materials": materials,
        "colors": colors,
        "price_range": {"min": min(prices) if prices else 0, "max": max(prices) if prices else 0},
    }
