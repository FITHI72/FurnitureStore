"""Планирование доставки: подбор ближайшей даты и бригады.

Бригада подходит на дату, если после добавления заказа у неё не превышено
ни число заказов за день, ни суммарный объём груза.
"""
from datetime import timedelta
from decimal import Decimal, ROUND_HALF_UP

MIN_LEAD_DAYS = 2      # доставка не раньше чем через 2 дня после оформления
MAX_SEARCH_DAYS = 60   # дальше двух месяцев не ищем


def order_volume(lines):
    """Объём груза в м³: сумма габаритов (Д × Ш × В) позиций с учётом количества."""
    cm3 = sum(line["width_cm"] * line["depth_cm"] * line["height_cm"] * line["quantity"] for line in lines)
    return (Decimal(cm3) / Decimal(1_000_000)).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)


def crew_fits(crew, used_orders, used_volume, volume):
    return used_orders + 1 <= crew["max_orders_per_day"] and used_volume + volume <= crew["max_volume_m3"]


def find_slots(volume, start, crews, load, count=3, max_days=MAX_SEARCH_DAYS):
    """Ближайшие count свободных пар «дата — бригада».

    load — {(дата, crew_id): (заказов, объём)} — уже назначенные доставки.
    Перебор дней по возрастанию и бригад по номеру: O(d · c),
    d — просмотренных дней, c — бригад.
    """
    ordered_crews = sorted(crews, key=lambda c: c["id"])
    slots = []
    for offset in range(max_days):
        day = start + timedelta(days=offset)
        for crew in ordered_crews:
            used_orders, used_volume = load.get((day, crew["id"]), (0, Decimal(0)))
            if crew_fits(crew, used_orders, used_volume, volume):
                slots.append({
                    "date": day,
                    "crew_id": crew["id"],
                    "crew": crew["name"],
                    "orders_left": crew["max_orders_per_day"] - used_orders,
                    "volume_left": crew["max_volume_m3"] - used_volume,
                })
                if len(slots) == count:
                    return slots
    return slots


def crew_for_date(volume, day, crews, load):
    """Первая бригада, свободная в указанный день, или None."""
    slots = find_slots(volume, day, crews, load, count=1, max_days=1)
    return slots[0] if slots else None
