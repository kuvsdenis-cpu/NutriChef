#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
tag_recipes_from_site.py

Переносит siteCategories (слаги 1000.menu) в tags (английские коды приложения).
Дописывает tags, не удаляя существующие.
Сеть НЕ трогает — работает с уже скачанным cookbook_1000menu.json.

Запуск:
    py tag_recipes_from_site.py                # применить маппинг
    py tag_recipes_from_site.py --dry-run      # показать без записи
    py tag_recipes_from_site.py --show-slugs   # список слагов + маппинг
"""

import argparse
import json
import os
from collections import Counter

DEFAULT_JSON = "cookbook_1000menu.json"


# ============================================================
#  СЛАГИ 1000.MENU → АНГЛИЙСКИЕ ТЕГИ ПРИЛОЖЕНИЯ
#  Ключи собраны из реальных 112 рубрик ваших рецептов.
#  Значения — только те, что есть в tagTranslations (CookbookScreen.kt).
# ============================================================

SLUG_MAP = {
    # ---------- Тип блюда / приём пищи ----------
    "na-zavtrak":                    "breakfast",
    "omlety-recipes":                "breakfast",         # + eggs ниже
    "supj":                          "soup",
    "supy":                          "soup",              # y-вариант
    "salaty":                        "salad",
    "salatj-na-zimu":                "salad",
    "zakuski":                       "snack",
    "vtoroe-bludo":                  "dinner",
    "desert":                        "dessert",
    "dessert":                       "dessert",
    "tortj":                         "cake",
    "torty":                         "cake",
    "dlya-tortov":                   "baking",
    "pirogi":                        "pie",
    "pirozgki":                      "pie",
    "vareniki":                      "pie",
    "blinj-i-blinchiki":             "pancake",
    "oladi":                         "pancake",
    "zapekanki":                     "casserole",
    "buterbrodj":                    "sandwich",
    "pitstsa":                       "pizza",
    "spagetti":                      "pasta",
    "lazanja":                       "pasta",
    "plov":                          "rice",
    "kasha-recipes":                 "grains",
    "garnirj":                       "side",
    "pure":                          "side",
    "sousj":                         "sauce",
    "bluda-s-podlivkoi":             "sauce",
    "ragu":                          "stew",
    "gulash":                        "stew",
    "befstroganov":                  "stew",
    "shcherbet":                     "dessert",
    "kisel":                         "dessert",

    # ---------- Напитки ----------
    "napitki":                       "drink",
    "vino":                          "drink",
    "kvas":                          "drink",
    "mors":                          "drink",
    "kompot":                        "drink",
    "kompot-iz-slivy":               "drink",
    "kofe":                          "hot-drink",
    "nastoika-na-vodke":             "drink",
    "nastoiki-domashnie":            "drink",
    "domashnie-nalivki":             "drink",
    "samogon":                       "drink",
    "limonchello-domashnii":         "drink",
    "alkogolnje-kokteili":           "cocktail",

    # ---------- По ингредиенту ----------
    "kotletj":                       "meat",
    "tefteli":                       "meat",
    "myaso-v-duxovke":               "meat",
    "farsh-na-skovorode":            "meat",
    "farsh-v-duxovke":               "meat",
    "farshirovannyi-perec":          "meat",
    "kartoshka-s-myasom":            "meat",
    "golubtci":                      "meat",
    "steik":                         "meat",
    "svinina-na-skovorode":          "meat",
    "otbivnye":                      "meat",
    "pechen-s-lukom":                "meat",
    "xinkali":                       "meat",
    "chebureki":                     "meat",
    "pelmeni":                       "meat",

    "kurica-v-duxovke":              "poultry",
    "kurica-na-skovorode":           "poultry",
    "kurica-v-souse":                "poultry",
    "kurica-s-gribami":              "poultry",

    "ryba-v-duxovke":                "fish",

    "griby-na-skovorode":            "mushrooms",
    "zagotovki-iz-gribov":           "mushrooms",

    "syr-v-duxovke":                 "dairy",
    "domashnii-sjr":                 "dairy",
    "tvorog-domashnii":              "dairy",
    "pomidory-s-syrom":              "dairy",
    "omlety-recipes":                "eggs",          # перезапишется ниже — обработаем отдельно

    "kartoshka-v-duxovke":           "vegetable",
    "kartoshka-na-skovorode":        "vegetable",
    "kartoshka-jarenaya":            "vegetable",
    "tushenaya-kartoshka":           "vegetable",
    "morkov-s-lukom":                "vegetable",
    "svekla-morkov":                 "vegetable",
    "pomidory-s-chesnokom":          "vegetable",
    "pomidory-s-lukom":              "vegetable",
    "pomidory-s-syrom":              "vegetable",
    "pomidory-v-duxovke":            "vegetable",
    "ovoshchi-v-duxovke":            "vegetable",
    "kapusta-na-skovorode":          "vegetable",
    "kapusta-tushenaya":             "vegetable",
    "kapusta-so-svekloi":            "vegetable",
    "kabachki-na-skovorode":         "vegetable",
    "kabachki-v-duxovke":            "vegetable",
    "tykva-v-duxovke":               "vegetable",

    # ---------- Способ приготовления ----------
    "vjpechka":                      "baking",
    "vypechka":                      "baking",           # y-вариант
    "pechenje-domashnee":            "baking",
    "retsept-testa":                 "baking",
    "klyar":                         "baking",
    "muka":                          "baking",
    "retseptj-v-folge":              "baking",

    "shashljki":                     "grilling",
    "kurica-na-skovorode":           "pan-fry",
    "svinina-na-skovorode":          "pan-fry",
    "farsh-na-skovorode":            "pan-fry",
    "kartoshka-na-skovorode":        "pan-fry",
    "kapusta-na-skovorode":          "pan-fry",
    "kabachki-na-skovorode":         "pan-fry",
    "griby-na-skovorode":            "pan-fry",
    "pechen-s-lukom":                "pan-fry",
    "otbivnye":                      "pan-fry",

    # ---------- Диета / здоровое ----------
    "bez-saxara":                    "sugar-free",
    "bez-laktozy":                   "dairy-free",
    "pp-recepty":                    "healthy",
    "diety-recepty-dlya-poxudeniya": "low-calorie",
    "postnji-stol":                  "vegan",

    # ---------- Праздники / поводы ----------
    "prazdnichnji-stol":             "holiday",
    "zvanji-uzhin":                  "dinner",

    # ---------- Для детей ----------
    "detskie-retseptj":              "kid-friendly",

    # ---------- Быстрое ----------
    "bjstro-i-vkusno":               "quick",

    # ---------- Заготовки / консервация ----------
    "domashnie-zagotovki":           "make-ahead",
    "pomidory-na-zimu":              "make-ahead",
    "pomidory-s-chesnokom":          "make-ahead",
    "pomidory-s-lukom":              "make-ahead",
    "v-bankax-na-zimu":              "make-ahead",
    "bolgarskii-perec-na-zimu":      "make-ahead",
    "baklajany-na-zimu":             "make-ahead",
    "ogurcy-na-zimu":                "make-ahead",
    "yabloki-na-zimu":               "make-ahead",
    "salatj-na-zimu":                "make-ahead",
    "zagotovki-iz-gribov":           "make-ahead",
}

# Слаги, у которых несколько тегов (не помещаются в одну пару)
SLUG_MULTI = {
    "kartoshka-v-duxovke":     ["vegetable", "baking"],
    "syr-v-duxovke":           ["dairy", "baking"],
    "zapekanki":               ["casserole", "baking"],
    "myaso-v-duxovke":         ["meat", "baking"],
    "kurica-v-duxovke":        ["poultry", "baking"],
    "shashljki":               ["grilling", "meat"],
    "kartoshka-s-myasom":      ["meat", "vegetable"],
    "golubtci":                ["meat", "vegetable"],
    "ryba-v-duxovke":          ["fish", "baking"],
    "pure":                    ["side", "vegetable"],
    "ragu":                    ["stew"],
    "gulash":                  ["stew", "meat"],
    "befstroganov":            ["stew", "meat"],
    "farshirovannyi-perec":    ["meat", "vegetable"],
    "farsh-v-duxovke":         ["meat", "baking"],
    "kurica-na-skovorode":     ["poultry", "pan-fry"],
    "kurica-v-souse":          ["poultry", "sauce"],
    "kurica-s-gribami":        ["poultry", "mushrooms"],
    "svinina-na-skovorode":    ["meat", "pan-fry"],
    "farsh-na-skovorode":      ["meat", "pan-fry"],
    "kartoshka-na-skovorode":  ["vegetable", "pan-fry"],
    "kapusta-na-skovorode":    ["vegetable", "pan-fry"],
    "kabachki-na-skovorode":   ["vegetable", "pan-fry"],
    "griby-na-skovorode":      ["mushrooms", "pan-fry"],
    "pechen-s-lukom":          ["meat", "pan-fry"],
    "otbivnye":                ["meat", "pan-fry"],
    "kabachki-v-duxovke":      ["vegetable", "baking"],
    "ovoshchi-v-duxovke":      ["vegetable", "baking"],
    "tykva-v-duxovke":         ["vegetable", "baking"],
    "pomidory-v-duxovke":      ["vegetable", "baking"],
    "pomidory-s-syrom":        ["vegetable", "dairy"],
    "pomidory-s-chesnokom":    ["vegetable", "make-ahead"],
    "pomidory-s-lukom":        ["vegetable", "make-ahead"],
    "kapusta-tushenaya":       ["vegetable", "stewing"],
    "tushenaya-kartoshka":     ["vegetable", "stewing"],
    "kartoshka-jarenaya":      ["vegetable", "frying"],
    "zagotovki-iz-gribov":     ["mushrooms", "make-ahead"],
    "salatj-na-zimu":          ["salad", "make-ahead"],
    "baklajany-na-zimu":       ["vegetable", "make-ahead"],
    "omlety-recipes":          ["breakfast", "eggs"],
    "kisel":                   ["drink", "dessert"],
    "mors":                    ["drink", "juice"],
    "kompot":                  ["drink", "juice"],
    "kompot-iz-slivy":         ["drink", "juice"],
}


# ============================================================
#  РАБОТА
# ============================================================

def tags_for_slugs(slugs) -> set:
    out = set()
    for slug in slugs or []:
        s = (slug or "").lower()
        if s in SLUG_MULTI:
            out.update(SLUG_MULTI[s])
        elif s in SLUG_MAP:
            out.add(SLUG_MAP[s])
    return out


def load_json(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def save_json(path, data):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
    os.replace(tmp, path)


def show_slugs(recipes):
    slugs = set()
    for r in recipes:
        slugs.update(r.get("siteCategories") or [])
    slugs = sorted(slugs)

    mapped = 0
    unmapped = []
    for s in slugs:
        if s in SLUG_MULTI or s in SLUG_MAP:
            mapped += 1
        else:
            unmapped.append(s)

    print(f"\n🔎 Всего уникальных слагов: {len(slugs)}")
    print(f"   С маппингом: {mapped}")
    print(f"   Без маппинга: {len(unmapped)}")

    if unmapped:
        print("\n⚠️  Без маппинга:")
        for s in unmapped:
            print(f"   {s}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--json", default=DEFAULT_JSON)
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--show-slugs", action="store_true")
    parser.add_argument("--merge", action="store_true", default=True,
                        help="Дописывать к существующим (по умолчанию)")
    args = parser.parse_args()

    if not os.path.exists(args.json):
        print(f"[!] Нет файла: {args.json}")
        return

    recipes = load_json(args.json)
    print(f"📖 Загружено рецептов: {len(recipes)}")

    if args.show_slugs:
        show_slugs(recipes)
        return

    updated = 0
    for r in recipes:
        new_tags = tags_for_slugs(r.get("siteCategories"))
        if not new_tags:
            continue
        old = set(r.get("tags") or [])
        merged = old | new_tags
        if merged != old:
            r["tags"] = sorted(merged)
            updated += 1

    if args.dry_run:
        print(f"\n(dry-run) Было бы обновлено: {updated}")
        return

    save_json(args.json, recipes)

    # статистика
    counter = Counter()
    with_tags = 0
    for r in recipes:
        if r.get("tags"):
            with_tags += 1
        for t in r.get("tags") or []:
            counter[t] += 1

    print(f"\n✅ Обновлено: {updated} рецептов")
    print(f"🏷️  С тегами: {with_tags} / {len(recipes)}")
    print("\n📊 Топ-40 тегов:")
    for t, n in counter.most_common(40):
        print(f"   {t:22} {n}")


if __name__ == "__main__":
    main()