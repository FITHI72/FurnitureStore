"""Настройки из переменных окружения (или файла .env в корне репозитория)."""
import os
from pathlib import Path

from dotenv import load_dotenv

# .env ищется в корне репозитория: backend-python/furniture/config.py → ../../.env
load_dotenv(Path(__file__).resolve().parents[2] / ".env")


def settings():
    return {
        "DB_HOST": os.getenv("DB_HOST", "localhost"),
        "DB_PORT": int(os.getenv("DB_PORT", "5432")),
        "DB_NAME": os.getenv("DB_NAME", "frt"),
        "DB_USER": os.getenv("DB_USER", "frt"),
        "DB_PASSWORD": os.getenv("DB_PASSWORD", "frt"),
        "JWT_SECRET": os.getenv("JWT_SECRET", "dev-secret-change-me-at-least-32-bytes!"),
        "TOKEN_HOURS": int(os.getenv("TOKEN_HOURS", "12")),
    }
