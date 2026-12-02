#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
NutriChef: обновление цен на ингредиенты.

Что делает:
  1. Парсит цены с сайтов сетей (Пятёрочка, Магнит, Лента, ВкусВилл) → market_prices.json
  2. Матчит их с ingredients_*.json (fuzzy + exact) → проставляет pricePerKg
  3. Пишет обновлённые ingredients_*.json обратно

Использование:
  python update_prices.py                    # полный цикл: парсинг + матчинг
  python update_prices.py --skip-parse       # только матчинг по кэшу market_prices.json
  python update_prices.py --only-used        # только ingredients_used.json (топ-818)
  python update_prices.py --region spb       # регион (по умолчанию moscow)
  python update_prices.py --no-write         # dry-run: не пишет файлы, показывает статистику
"""

import argparse
import json
import re
import sys
import time
from pathlib import Path

try:
    import requests
    from bs4 import BeautifulSoup
except ImportError:
    print("❌ Установи зависимости: pip install requests beautifulsoup4 rapidfuzz", file=sys.stderr)
    sys.exit(1)

try:
    from rapidfuzz import fuzz, process
except ImportError:
    print("❌ Установи rapidfuzz: pip install rapidfuzz", file=sys.stderr)
    sys.exit(1)


# ============================================================
#  КОНФИГ
# ============================================================

USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " \
             "(KHTML, like Gecko) Chrome/120.0 Safari/537.36"

MARKET_CACHE = Path("market_prices.json")

# Что обрабатывать. Порядок важен: сначала топ, потом всё остальное.
INGREDIENT_FILES_PRIORITY = [
    "ingredients_used.json",        # 818 самых нужных
    "ingredients_main.json",
    "ingredients_drinks.json",
    "ingredients_exotic.json",
    "ingredients_restaurant.json",
    "ingredients_supplements.json",
]

FUZZY_THRESHOLD = 88

# Стоп-слова — убираем из названий при нормализации
STOP_WORDS = re.compile(
    r'\b(свежий|свежая|свежее|свежие|'
    r'охлаждённый|охлажденная|охлаждённое|охл|'
    r'замороженный|замороженная|замороженное|зам|'
    r'1\s*сорт|высший\s*сорт|отборный|'
    r'весовой|весовая|в/у|в/к|вак|вес|'
    r'упаковка|пакет|уп)\b',
    re.IGNORECASE
)


# ============================================================
#  НОРМАЛИЗАЦИЯ
# ============================================================

def normalize(s: str) -> str:
    s = s.strip().lower().replace('ё', 'е')
    s = re.sub(r'\(.*?\)', '', s)
    s = STOP_WORDS.sub('', s)
    s = re.sub(r'[^а-яa-z0-9\s]', ' ', s)
    s = re.sub(r'\s+', ' ', s).strip()
    return s


# ============================================================
#  ПАРСИНГ
# ============================================================

def parse_pyaterochka(region: str) -> dict:
    """Пятёрочка: https://5ka.ru — Next.js, товары в __NEXT_DATA__."""
    out = {}
    base = "https://5ka.ru"
    categories = [
        "/catalog/ovoshchi-i-frukty/ovoshchi/",
        "/catalog/ovoshchi-i-frukty/frukty/",
        "/catalog/myasnye-produkty/",
        "/catalog/ryba-i-moreprodukty/",
        "/catalog/molochnye-produkty/",
        "/catalog/krupy-i-makaronnye-izdeliya/",
        "/catalog/yaytsa/",
    ]
    headers = {"User-Agent": USER_AGENT, "Accept-Language": "ru-RU,ru;q=0.9"}

    for cat in categories:
        try:
            url = base + cat
            r = requests.get(url, headers=headers, timeout=30)
            r.raise_for_status()
            soup = BeautifulSoup(r.text, "html.parser")
            script = soup.find("script", id="__NEXT_DATA__")
            if not script:
                print(f"  ⚠️  {cat}: нет __NEXT_DATA__", file=sys.stderr)
                continue
            data = json.loads(script.string)
            products = (
                data.get("props", {})
                    .get("pageProps", {})
                    .get("products", [])
                or data.get("props", {})
                    .get("pageProps", {})
                    .get("initialState", {})
                    .get("catalog", {})
                    .get("products", [])
            )
            cnt = 0
            for p in products:
                name = (p.get("name") or "").strip()
                price = p.get("price") or p.get("min_price") or 0
                if isinstance(price, str):
                    price = float(re.sub(r'[^\d.]', '', price) or 0)
                if price > 1000:   # копейки
                    price = price / 100.0
                if name and price > 0:
                    out[name] = float(price)
                    cnt += 1
            print(f"  ✓ Пятёрочка {cat}: {cnt} товаров", file=sys.stderr)
            time.sleep(2)
        except Exception as e:
            print(f"  ❌ Пятёрочка {cat}: {e}", file=sys.stderr)
    return out


def parse_magnit(region: str) -> dict:
    """Магнит: https://magnit.ru — оставлю заготовку, т.к. API нестабилен."""
    # Полноценный парсер требует эмуляции сессии и токенов.
    # Для MVP: можно подключить готовую библиотеку (см. README).
    return {}


def parse_lenta(region: str) -> dict:
    """Лента: https://lenta.com — тоже заготовка."""
    return {}


def parse_edadeal(region: str) -> dict:
    """Едадил — агрегатор. Заготовка."""
    return {}


def parse_all(region: str) -> dict:
    print(f"🌐 Парсинг цен (регион: {region})...", file=sys.stderr)
    merged = {}
    for fn, name in [
        (parse_pyaterochka, "Пятёрочка"),
        (parse_magnit, "Магнит"),
        (parse_lenta, "Лента"),
        (parse_edadeal, "Едадил"),
    ]:
        try:
            result = fn(region)
            for k, v in result.items():
                # Если товар уже есть — берём минимальную цену (консервативно)
                if k not in merged or v < merged[k]:
                    merged[k] = v
        except Exception as e:
            print(f"  ❌ {name}: {e}", file=sys.stderr)
    print(f"✅ Собрано {len(merged)} товаров", file=sys.stderr)
    return merged


# ============================================================
#  МАТЧИНГ
# ============================================================

def match_prices(market: dict, only_used: bool = False, dry_run: bool = False):
    if not market:
        print("❌ market пустой — парсинг не дал результатов", file=sys.stderr)
        return

    market_norm = {normalize(k): v for k, v in market.items()}
    market_keys = list(market_norm.keys())

    files = [INGREDIENT_FILES_PRIORITY[0]] if only_used else INGREDIENT_FILES_PRIORITY

    stats = {"exact": 0, "fuzzy": 0, "no_match": 0, "already": 0}

    for fname in files:
        path = Path(fname)
        if not path.exists():
            continue

        with open(path, encoding='utf-8') as f:
            data = json.load(f)

        for item in data:
            # Уже есть ручная цена — не трогаем
            if item.get('priceSource') == 'manual' and item.get('pricePerKg', 0) > 0:
                stats['already'] += 1
                continue

            name_norm = normalize(item.get('name', ''))
            if not name_norm:
                stats['no_match'] += 1
                continue

            # 1. Точное
            if name_norm in market_norm:
                item['pricePerKg'] = market_norm[name_norm]
                item['priceSource'] = 'auto_exact'
                stats['exact'] += 1
                continue

            # 2. Fuzzy
            best = process.extractOne(name_norm, market_keys, scorer=fuzz.token_sort_ratio)
            if best and best[1] >= FUZZY_THRESHOLD:
                item['pricePerKg'] = market_norm[best[0]]
                item['priceSource'] = 'auto_fuzzy'
                stats['fuzzy'] += 1
            else:
                item.setdefault('pricePerKg', 0.0)
                item.setdefault('priceSource', 'unknown')
                stats['no_match'] += 1

        if not dry_run:
            with open(path, 'w', encoding='utf-8') as f:
                json.dump(data, f, ensure_ascii=False, indent=2)
            print(f"💾 {fname}: обновлён", file=sys.stderr)
        else:
            print(f"👀 {fname}: dry-run, не записан", file=sys.stderr)

    total = sum(stats.values())
    print(f"\n📊 Итог матчинга ({total} ингредиентов):", file=sys.stderr)
    print(f"   точных:        {stats['exact']}", file=sys.stderr)
    print(f"   fuzzy:         {stats['fuzzy']}", file=sys.stderr)
    print(f"   не найдено:    {stats['no_match']}", file=sys.stderr)
    print(f"   уже ручных:    {stats['already']}", file=sys.stderr)


# ============================================================
#  MAIN
# ============================================================

def main():
    ap = argparse.ArgumentParser(description="NutriChef: обновление цен")
    ap.add_argument("--skip-parse", action="store_true",
                    help="Не парсить, использовать market_prices.json")
    ap.add_argument("--only-used", action="store_true",
                    help="Обрабатывать только ingredients_used.json")
    ap.add_argument("--region", default="moscow",
                    help="Регион (moscow, spb, ...)")
    ap.add_argument("--no-write", action="store_true",
                    help="Dry-run: не писать файлы")
    args = ap.parse_args()

    # --- Парсинг ---
    if args.skip_parse:
        if not MARKET_CACHE.exists():
            print(f"❌ {MARKET_CACHE} не найден. Запусти без --skip-parse", file=sys.stderr)
            sys.exit(1)
        with open(MARKET_CACHE, encoding='utf-8') as f:
            market = json.load(f)
        print(f"📦 Загружено из кэша: {len(market)} товаров", file=sys.stderr)
    else:
        market = parse_all(args.region)
        if market and not args.no_write:
            with open(MARKET_CACHE, 'w', encoding='utf-8') as f:
                json.dump(market, f, ensure_ascii=False, indent=2)
            print(f"💾 Сохранено: {MARKET_CACHE}", file=sys.stderr)

    # --- Матчинг ---
    match_prices(market, only_used=args.only_used, dry_run=args.no_write)


if __name__ == "__main__":
    main()