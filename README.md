# FurnitureStore — информационная система мебельного салона в ТЦ

Учебная практика РТУ МИРЭА, тема «Розничная торговля мебелью в торговом центре».

Система автоматизирует продажу мебели в салоне торгового центра:

* **Планшет консультанта** — каталог с фильтрами, подбор товаров вместе с покупателем,
  формирование подборки с номером (например, `П-0047`).
* **Рабочее место кассира** — открытие подборки по номеру, проверка наличия и резерв,
  расчёт стоимости (скидки, доставка, подъём, сборка), оплата, планирование доставки, отчёты.

Одна и та же серверная логика реализована дважды, с одинаковым REST API:

| Реализация | Стиль | Стек |
|---|---|---|
| `backend-python/` | процедурное программирование | Python 3.12, Flask, psycopg, чистый SQL |
| `backend-java/` | объектно-ориентированное программирование | Java 21, Spring Boot, JDBC |

Фронтенд (`frontend/`, React + Vite) работает с любым из бэкендов.

## Структура репозитория

```
FurnitureStore/
├── db/                  схема БД и тестовые данные (PostgreSQL)
│   ├── 01_schema.sql
│   ├── 02_seed.sql
│   └── tools/generate_seed.py
├── docs/
│   ├── bpmn/            модели бизнес-процесса (BPMN 2.0, импортируются в Штормбпмн)
│   ├── database.md      описание БД, бизнес-правила, ER-диаграмма
│   ├── api.md           контракт REST API (общий для обоих бэкендов)
│   └── comparison.md    сопоставление Python- и Java-реализаций
├── backend-python/      процедурная реализация (Python, Flask)
├── backend-java/        объектно-ориентированная реализация (Java, Spring Boot)
├── frontend/            интерфейс планшета и кассы (React + Vite)
└── docker-compose.yml   PostgreSQL в Docker
```

## Быстрый старт

Нужен [Docker Desktop](https://www.docker.com/products/docker-desktop/).

```bash
git clone https://github.com/FITHI72/FurnitureStore.git
cd FurnitureStore
docker compose up -d          # PostgreSQL на localhost:5432, БД frt, пользователь/пароль frt/frt
```

При первом запуске база создаётся и заполняется тестовыми данными автоматически.
Пересоздать базу с нуля: `docker compose down -v && docker compose up -d`.

Проверить, что всё загрузилось:

```bash
docker exec -it frt-db psql -U frt -d frt -c "SELECT count(*) FROM product;"
```

### Тестовые учётные записи (пароль у всех `1234`)

| Логин | Роль |
|---|---|
| `consultant1`, `consultant2` | консультант (планшет) |
| `cashier1`, `cashier2` | кассир |
| `admin` | администратор |

## Запуск серверов

* Python: см. [backend-python/README.md](backend-python/README.md) — `python run.py`, порт 8000.
* Java: см. [backend-java/README.md](backend-java/README.md) — `.\mvnw.cmd spring-boot:run`, порт 8080.
* Интерфейс: см. [frontend/README.md](frontend/README.md) — `npm install`, затем `npm run dev`,
  откройте http://localhost:5173. Сервер (Python или Java) выбирается переключателем в шапке.

## Как это выглядит

| Планшет консультанта | Касса |
|---|---|
| ![Каталог с фильтром по нише](docs/screenshots/03_niche.png) | ![Оформление заказа](docs/screenshots/11_checkout_filled.png) |
| ![Карточка товара с чертежом](docs/screenshots/04_sheet.png) | ![Выбор даты доставки](docs/screenshots/13_slots.png) |
| ![Номер подборки для кассы](docs/screenshots/06_code.png) | ![Карточка заказа](docs/screenshots/16_order_detail.png) |

Остальные экраны — в [docs/screenshots](docs/screenshots/).

## Документация

* [Модели бизнес-процесса (BPMN)](docs/bpmn/)
* [База данных: таблицы, правила расчёта, ER-диаграмма](docs/database.md)
* [Контракт REST API](docs/api.md)
* [Сопоставление процедурной и ООП-реализаций](docs/comparison.md)

## Порядок работы

Разработка ведётся в отдельных ветках (`feature/...`), изменения попадают в `main` через pull request.
