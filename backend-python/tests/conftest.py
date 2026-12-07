"""Общие фикстуры. Интеграционные тесты работают с отдельной базой frt_test,
которая пересоздаётся из db/01_schema.sql и db/02_seed.sql перед запуском.
Если PostgreSQL недоступен, интеграционные тесты пропускаются."""
import os
import sys
from pathlib import Path

import psycopg
import pytest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "backend-python"))

from furniture import create_app  # noqa: E402
from furniture.config import settings  # noqa: E402

TEST_DB = os.getenv("TEST_DB_NAME", "frt_test")


def recreate_test_database(cfg):
    admin = psycopg.connect(host=cfg["DB_HOST"], port=cfg["DB_PORT"], dbname="postgres",
                            user=cfg["DB_USER"], password=cfg["DB_PASSWORD"], autocommit=True, connect_timeout=3)
    admin.execute(f'DROP DATABASE IF EXISTS "{TEST_DB}" WITH (FORCE)')
    admin.execute(f'CREATE DATABASE "{TEST_DB}"')
    admin.close()
    conn = psycopg.connect(host=cfg["DB_HOST"], port=cfg["DB_PORT"], dbname=TEST_DB,
                           user=cfg["DB_USER"], password=cfg["DB_PASSWORD"], autocommit=True)
    for script in ("01_schema.sql", "02_seed.sql"):
        conn.execute((ROOT / "db" / script).read_text(encoding="utf-8"))
    conn.close()


@pytest.fixture(scope="session")
def app():
    cfg = settings()
    try:
        recreate_test_database(cfg)
    except psycopg.OperationalError as exc:
        pytest.skip(f"PostgreSQL недоступен: {exc}")
    return create_app({"DB_NAME": TEST_DB})


@pytest.fixture()
def client(app):
    return app.test_client()


@pytest.fixture()
def auth(client):
    """auth('cashier1') → заголовки с токеном сотрудника."""
    def login(user):
        resp = client.post("/api/auth/login", json={"login": user, "password": "1234"})
        assert resp.status_code == 200, resp.json
        return {"Authorization": f"Bearer {resp.json['token']}"}
    return login
