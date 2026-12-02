#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Собирает ingredients_used.json — только те ингредиенты из 5 USDA-файлов,
которые реально нужны для рецептов (ссылки из ingredient_lookup.json).

Запуск:
    py build_used_ingredients.py
"""
import json
import os

# Все файлы лежат в assets
BASE_DIR = "app/src/main/assets"

INGREDIENTS_FILES = [
    f"{BASE_DIR}/ingredients_main.json",
    f"{BASE_DIR}/ingredients_drinks.json",
    f"{BASE_DIR}/ingredients_exotic.json",
    f"{BASE_DIR}/ingredients_restaurant.json",
    f"{BASE_DIR}/ingredients_supplements.json",
]
LOOKUP = f"{BASE_DIR}/ingredient_lookup.json"
OUTPUT = f"{BASE_DIR}/ingredients_used.json"


def main():
    if not os.path.exists(LOOKUP):
        print(f"[!] Нет файла: {LOOKUP}")
        return

    with open(LOOKUP, "r", encoding="utf-8") as f:
        lookup = json.load(f)

    # Собираем нужные id
    needed_ids = set()
    for entry in lookup.values():
        iid = entry.get("id") if isinstance(entry, dict) else entry
        if iid:
            needed_ids.add(int(iid))

    print(f"✅ Уникальных id в lookup: {len(needed_ids)}")

    # Читаем 5 файлов, берём только нужные (с фильтром на дубликаты)
    used = []
    found = set()
    seen_ids = set()

    for fname in INGREDIENTS_FILES:
        if not os.path.exists(fname):
            print(f"[skip] {fname}")
            continue
        with open(fname, "r", encoding="utf-8") as f:
            data = json.load(f)
        for ing in data:
            if not isinstance(ing, dict):
                continue
            iid = ing.get("id")
            if iid in needed_ids and iid not in seen_ids:
                used.append(ing)
                found.add(iid)
                seen_ids.add(iid)

    print(f"✅ Найдено в USDA: {len(found)} / {len(needed_ids)}")

    missing = needed_ids - found
    if missing:
        print(f"⚠️  Нет в USDA ({len(missing)}): {sorted(missing)[:20]}...")
        # Заглушки, чтобы не падало
        for iid in missing:
            used.append({
                "id": iid,
                "name": f"[Не найдено в USDA: id={iid}]",
                "calories": 0.0, "protein": 0.0, "fat": 0.0, "carbs": 0.0,
                "pricePerKg": 0.0, "category": "Не найдено",
                "isGluten": False, "isDairy": False, "isNuts": False,
                "isEggs": False, "isSoy": False, "isFish": False,
                "avgUnitWeight": 0.0, "isVegan": True,
            })

    # Сохраняем
    os.makedirs(os.path.dirname(OUTPUT), exist_ok=True)
    with open(OUTPUT, "w", encoding="utf-8") as f:
        json.dump(used, f, ensure_ascii=False, indent=1)

    size_kb = os.path.getsize(OUTPUT) / 1024
    print(f"\n💾 {OUTPUT}: {len(used)} записей, {size_kb:.0f} КБ")


if __name__ == "__main__":
    main()