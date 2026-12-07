"""Авторизация сотрудников: проверка пароля (PBKDF2) и токены JWT."""
import hashlib
import hmac
import secrets
from datetime import datetime, timedelta, timezone
from functools import wraps

import jwt
from flask import current_app, g, request

from .web import fail

ITERATIONS = 100_000


def hash_password(password, salt=None, iterations=ITERATIONS):
    """Формат хранения: pbkdf2_sha256$<итерации>$<соль>$<хеш в hex>."""
    salt = salt or secrets.token_hex(8)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode(), salt.encode(), iterations).hex()
    return f"pbkdf2_sha256${iterations}${salt}${digest}"


def verify_password(password, stored):
    try:
        algorithm, iterations, salt, expected = stored.split("$")
    except ValueError:
        return False
    if algorithm != "pbkdf2_sha256":
        return False
    digest = hashlib.pbkdf2_hmac("sha256", password.encode(), salt.encode(), int(iterations)).hex()
    return hmac.compare_digest(digest, expected)   # сравнение без утечки по времени


def make_token(employee, secret, hours):
    payload = {
        "sub": str(employee["id"]),
        "role": employee["role"],
        "name": employee["full_name"],
        "exp": datetime.now(timezone.utc) + timedelta(hours=hours),
    }
    return jwt.encode(payload, secret, algorithm="HS256")


def decode_token(token, secret):
    """Данные сотрудника из токена или None, если токен неверный или просрочен."""
    try:
        payload = jwt.decode(token, secret, algorithms=["HS256"])
    except jwt.PyJWTError:
        return None
    return {"id": int(payload["sub"]), "role": payload["role"], "full_name": payload["name"]}


def current_user_from_request():
    header = request.headers.get("Authorization", "")
    if not header.startswith("Bearer "):
        return None
    return decode_token(header[7:], current_app.config["SETTINGS"]["JWT_SECRET"])


def roles_required(*roles):
    """Декоратор маршрута: пускает только авторизованных сотрудников указанных ролей.
    Без аргументов — любого авторизованного сотрудника."""
    def decorator(view):
        @wraps(view)
        def wrapper(*args, **kwargs):
            user = current_user_from_request()
            if user is None:
                fail(401, "UNAUTHORIZED", "Требуется вход в систему")
            if roles and user["role"] not in roles:
                fail(403, "FORBIDDEN", "Недостаточно прав для этого действия")
            g.user = user
            return view(*args, **kwargs)
        return wrapper
    return decorator


STAFF = ("cashier", "admin")              # касса и администратор
ALL_ROLES = ("consultant", "cashier", "admin")
