"""Сервер мебельного салона — процедурная реализация на Python (Flask)."""
from flask import Flask

from .api_catalog import bp as catalog_bp
from .api_logistics import bp as logistics_bp
from .api_orders import bp as orders_bp
from .api_people import bp as people_bp
from .config import settings
from .db import close_db
from .web import error_response


def add_cors_headers(response):
    """Разрешаем запросы фронтенда с другого порта (Vite dev-сервер)."""
    response.headers["Access-Control-Allow-Origin"] = "*"
    response.headers["Access-Control-Allow-Headers"] = "Authorization, Content-Type"
    response.headers["Access-Control-Allow-Methods"] = "GET, POST, PUT, OPTIONS"
    return response


def create_app(overrides=None):
    app = Flask(__name__)
    app.json.ensure_ascii = False
    app.config["SETTINGS"] = {**settings(), **(overrides or {})}

    for blueprint in (catalog_bp, people_bp, orders_bp, logistics_bp):
        app.register_blueprint(blueprint)

    app.teardown_appcontext(close_db)
    app.after_request(add_cors_headers)
    app.register_error_handler(404, lambda e: error_response(404, "NOT_FOUND", "Метод API не найден"))
    app.register_error_handler(405, lambda e: error_response(405, "METHOD_NOT_ALLOWED", "Метод не поддерживается"))
    app.register_error_handler(500, lambda e: error_response(500, "INTERNAL_ERROR", "Внутренняя ошибка сервера"))

    @app.get("/api/health")
    def health():
        return {"status": "ok", "implementation": "python"}

    return app
