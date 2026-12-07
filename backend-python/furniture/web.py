"""Общие функции HTTP-слоя: ответы, ошибки, разбор параметров."""
from datetime import date, datetime
from decimal import Decimal, InvalidOperation

from flask import abort, jsonify, make_response, request


def to_jsonable(value):
    """Decimal → число, даты → ISO-строка; рекурсивно для словарей и списков."""
    if isinstance(value, Decimal):
        return float(value)
    if isinstance(value, datetime):
        return value.replace(microsecond=0).isoformat()
    if isinstance(value, date):
        return value.isoformat()
    if isinstance(value, dict):
        return {k: to_jsonable(v) for k, v in value.items()}
    if isinstance(value, (list, tuple)):
        return [to_jsonable(v) for v in value]
    return value


def respond(data, status=200):
    return jsonify(to_jsonable(data)), status


def error_response(status, code, message):
    return make_response(jsonify({"error": {"code": code, "message": message}}), status)


def fail(status, code, message):
    """Прерывает обработку запроса и возвращает ошибку в формате API."""
    abort(error_response(status, code, message))


def bad_request(message):
    fail(400, "VALIDATION_ERROR", message)


def not_found(message="Объект не найден"):
    fail(404, "NOT_FOUND", message)


def conflict(code, message):
    fail(409, code, message)


# ---------------------------------------------------------------- тело запроса

def json_body():
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        bad_request("Ожидается JSON-объект в теле запроса")
    return data


def require_int(data, key, minimum=None):
    value = data.get(key)
    if isinstance(value, bool) or not isinstance(value, int):
        bad_request(f"Поле «{key}» должно быть целым числом")
    if minimum is not None and value < minimum:
        bad_request(f"Поле «{key}» должно быть не меньше {minimum}")
    return value


def require_str(data, key, max_len=250):
    value = data.get(key)
    if not isinstance(value, str) or not value.strip():
        bad_request(f"Поле «{key}» обязательно")
    if len(value) > max_len:
        bad_request(f"Поле «{key}» длиннее {max_len} символов")
    return value.strip()


def parse_items(data):
    """Позиции [{product_id, quantity}] из тела запроса."""
    items = data.get("items")
    if not isinstance(items, list) or not items:
        bad_request("Нужен непустой список позиций «items»")
    result = []
    for item in items:
        if not isinstance(item, dict):
            bad_request("Каждая позиция — объект {product_id, quantity}")
        result.append({"product_id": require_int(item, "product_id", 1),
                       "quantity": require_int(item, "quantity", 1)})
    return result


# ---------------------------------------------------------------- параметры URL

def arg_int(name, default=None, minimum=None):
    raw = request.args.get(name)
    if raw in (None, ""):
        return default
    try:
        value = int(raw)
    except ValueError:
        bad_request(f"Параметр «{name}» должен быть целым числом")
    if minimum is not None and value < minimum:
        bad_request(f"Параметр «{name}» должен быть не меньше {minimum}")
    return value


def arg_decimal(name):
    raw = request.args.get(name)
    if raw in (None, ""):
        return None
    try:
        return Decimal(raw)
    except InvalidOperation:
        bad_request(f"Параметр «{name}» должен быть числом")


def arg_bool(name):
    return request.args.get(name, "").lower() in ("1", "true", "yes")


def parse_date(raw, name):
    try:
        return date.fromisoformat(raw)
    except (TypeError, ValueError):
        bad_request(f"«{name}» должно быть датой в формате ГГГГ-ММ-ДД")


def arg_date(name, default=None):
    raw = request.args.get(name)
    if raw in (None, ""):
        return default
    return parse_date(raw, name)
