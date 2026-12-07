"""Жизненный цикл заказа: допустимые переходы статусов и расчёт оплат.

reserved → partially_paid / paid → (awaiting_supply) → shipped → completed;
до отгрузки возможен переход в cancelled.
"""
from .pricing import money, prepayment_amount

# В каком статусе разрешён каждый вид платежа
PAYMENT_ALLOWED_FROM = {
    "full": {"reserved"},
    "prepayment": {"reserved"},
    "balance": {"partially_paid", "awaiting_supply", "shipped"},
}
PAYMENT_METHODS = {"cash", "card", "installment"}
SHIP_ALLOWED_FROM = {"paid", "partially_paid"}
CANCEL_ALLOWED_FROM = {"new", "reserved", "partially_paid", "paid", "awaiting_supply"}
# Заказы, которые учитываются в выручке
REVENUE_STATUSES = ("partially_paid", "paid", "awaiting_supply", "shipped", "completed")


def payment_amount(kind, total, paid_total):
    """Сумма платежа считается сервером, а не вводится кассиром."""
    if kind == "full":
        return money(total)
    if kind == "prepayment":
        return prepayment_amount(total)
    return money(total - paid_total)            # balance — остаток


def payment_error(kind, method, status, total, paid_total):
    """Текст ошибки, если платёж принять нельзя, иначе None."""
    if kind not in PAYMENT_ALLOWED_FROM:
        return "Вид платежа должен быть full, prepayment или balance"
    if method not in PAYMENT_METHODS:
        return "Способ оплаты должен быть cash, card или installment"
    if method == "installment" and kind != "full":
        return "Рассрочка оформляется только на всю сумму"
    if status not in PAYMENT_ALLOWED_FROM[kind]:
        return f"Платёж «{kind}» недоступен для заказа в статусе «{status}»"
    if kind == "balance" and paid_total >= total:
        return "Заказ уже оплачен полностью"
    return None


def status_after_payment(status, total, paid_total, has_missing):
    """Новый статус после приёма оплаты."""
    if status == "shipped":
        return "shipped"                       # остаток оплачен при доставке
    if has_missing:
        return "awaiting_supply"               # часть товара ждёт поставку
    return "paid" if paid_total >= total else "partially_paid"


def status_after_supply(total, paid_total):
    """Статус, когда весь недостающий товар поступил на склад."""
    return "paid" if paid_total >= total else "partially_paid"


def can_ship(status):
    return status in SHIP_ALLOWED_FROM


def can_complete(status, total, paid_total):
    return status == "shipped" and paid_total >= total


def can_cancel(status):
    return status in CANCEL_ALLOWED_FROM
