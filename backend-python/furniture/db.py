"""Работа с PostgreSQL через psycopg 3: одно соединение на HTTP-запрос.

Строки возвращаются словарями. Транзакция открывается неявно при первом
запросе; маршрут, который меняет данные, вызывает commit(). Если запрос
завершился ошибкой, при закрытии соединения изменения откатываются.
"""
import psycopg
from flask import current_app, g
from psycopg.rows import dict_row


def connect(cfg):
    return psycopg.connect(host=cfg["DB_HOST"], port=cfg["DB_PORT"], dbname=cfg["DB_NAME"],
                           user=cfg["DB_USER"], password=cfg["DB_PASSWORD"], row_factory=dict_row)


def get_db():
    if "db" not in g:
        g.db = connect(current_app.config["SETTINGS"])
    return g.db


def close_db(_error=None):
    conn = g.pop("db", None)
    if conn is not None:
        conn.rollback()            # незафиксированные изменения не сохраняются
        conn.close()


def fetch_all(sql, params=None):
    with get_db().cursor() as cur:
        cur.execute(sql, params)
        return cur.fetchall()


def fetch_one(sql, params=None):
    with get_db().cursor() as cur:
        cur.execute(sql, params)
        return cur.fetchone()


def execute(sql, params=None):
    """INSERT/UPDATE/DELETE. Если в запросе есть RETURNING — возвращает первую строку."""
    with get_db().cursor() as cur:
        cur.execute(sql, params)
        return cur.fetchone() if cur.description else None


def commit():
    get_db().commit()
