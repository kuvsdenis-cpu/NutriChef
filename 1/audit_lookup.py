# audit_lookup.py
# -*- coding: utf-8 -*-
"""
Аудит ingredient_lookup.json — находит подозрительные совпадения.
Читает: ingredient_lookup.json, ingredient_lookup_report.json,
        ingredients_*.json, cookbook.json
Пишет:  lookup_audit.json, lookup_audit_critical.json
"""
import json, re, os
from collections import defaultdict

try:
    import pymorphy3
    MORPH = pymorphy3.MorphAnalyzer()
    HAS_MORPH = True
except ImportError:
    HAS_MORPH = False
    print("[!] без лемматизации — установи pymorphy3")

INGREDIENTS_FILES = [
    "ingredients_main.json",
    "ingredients_drinks.json",
    "ingredients_exotic.json",
    "ingredients_restaurant.json",
    "ingredients_supplements.json",
]
LOOKUP_FILE  = "ingredient_lookup.json"
REPORT_FILE  = "ingredient_lookup_report.json"
COOKBOOK     = "cookbook.json"
OUT_AUDIT    = "lookup_audit.json"
OUT_CRITICAL = "lookup_audit_critical.json"

PAREN_RE = re.compile(r"\([^)]*\)")

# Слова, которых не должно быть в «правильном» ингредиенте
SUSPICIOUS_WORDS = {
    "закуска", "закуски", "снек", "снеки", "чипс", "чипсы",
    "батончик", "батончики", "печенье", "конфета", "конфеты",
    "напиток", "напитки", "коктейль", "смузи", "лимонад",
    "вино", "пиво", "водка", "виски", "ром", "ликер",
    "мороженое", "десерт", "пудинг", "желе",
    "детское", "babifood", "babyfood",
    "консервы", "консервированный",
}

# Ожидаемые категории для часто встречающихся запросов
EXPECTED_CATEGORIES = {
    "сахар": {"Sugars and Sweeteners", "Sweets", "Baked Products", "Generic Foods"},
    "соль":  {"Spices and Herbs", "Condiments and Sauces", "Generic Foods"},
    "уксус": {"Condiments and Sauces", "Generic Foods"},
    "мука":  {"Cereal Grains and Pasta", "Baked Products"},
    "масло": {"Fats and Oils", "Dairy and Egg Products"},
    "молоко":{"Dairy and Egg Products"},
    "яйцо":  {"Dairy and Egg Products"},
    "яйца":  {"Dairy and Egg Products"},
    "капуста":{"Vegetables and Vegetable Products"},
    "морковь":{"Vegetables and Vegetable Products"},
    "лук":   {"Vegetables and Vegetable Products"},
    "помидор":{"Vegetables and Vegetable Products"},
    "картофель":{"Vegetables and Vegetable Products"},
    "перец": {"Spices and Herbs", "Vegetables and Vegetable Products"},
    "виноград":{"Fruits and Fruit Juices"},
}

def norm(s: str) -> str:
    s = (s or "").strip().lower().replace("ё", "е")
    s = PAREN_RE.sub("", s)
    s = re.sub(r"[^a-zа-я0-9]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()

def lemma(w: str) -> str:
    if not HAS_MORPH:
        return w
    try:
        return MORPH.parse(w)[0].normal_form
    except Exception:
        return w

def key_words(s: str, min_len: int = 4):
    """Список значимых лемм."""
    out = []
    for w in norm(s).split():
        if len(w) < min_len:
            continue
        l = lemma(w)
        if len(l) >= min_len:
            out.append(l)
    return out

def load(path):
    if not os.path.exists(path):
        return None
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)

def main():
    print("Загрузка базы...")
    by_id = {}
    for f in INGREDIENTS_FILES:
        data = load(f) or []
        for ing in data:
            if isinstance(ing, dict) and ing.get("id") is not None:
                by_id.setdefault(ing["id"], ing)
    print(f"  ингредиентов: {len(by_id)}")

    print("Загрузка lookup...")
    lookup = load(LOOKUP_FILE) or {}
    report_list = load(REPORT_FILE) or []
    # индекс report: query → {method, score, matched_to}
    report = {}
    for r in report_list:
        if r.get("query"):
            report[r["query"]] = r
    print(f"  записей в lookup: {len(lookup)}")

    print("Загрузка cookbook для поиска рецептов...")
    cookbook = load(COOKBOOK) or []
    # namePart → [recipe_names]
    part_in_recipes = defaultdict(list)
    for rec in cookbook:
        rname = rec.get("name", "?")
        for ing in rec.get("ingredients", []) or []:
            if isinstance(ing, dict):
                np_name = (ing.get("namePart") or "").strip()
                if np_name:
                    part_in_recipes[np_name].append(rname)

    # ============ АУДИТ ============
    audit = []
    critical = []

    for query, ing_id in lookup.items():
        matched = by_id.get(ing_id)
        if matched is None:
            entry = {
                "query": query,
                "matched_id": ing_id,
                "matched_name": None,
                "reasons": ["MATCHED_ID_NOT_IN_DB"],
                "severity": "critical",
                "recipes": part_in_recipes.get(query, [])[:5],
            }
            audit.append(entry)
            critical.append(entry)
            continue

        m_name = matched.get("name", "")
        m_cat  = matched.get("category", "")
        r_info = report.get(query, {})

        # ключевые слова
        q_kw = set(key_words(query))
        m_kw = set(key_words(m_name))
        overlap = q_kw & m_kw

        reasons = []
        severity = "ok"

        # 1. НЕТ ОБЩИХ СЛОВ — критично
        if q_kw and not overlap:
            reasons.append("NO_WORD_OVERLAP")
            severity = "critical"

        # 2. Целевое имя содержит мусорные слова, которых нет в запросе
        m_lower = m_name.lower()
        for bad in SUSPICIOUS_WORDS:
            if bad in m_lower and bad not in query.lower():
                # исключение: query — тоже про снеки
                q_lower = query.lower()
                if any(s in q_lower for s in ["закуск", "снек", "чипс", "конфет",
                                              "печен", "батончик", "морож", "напит",
                                              "вино", "пиво", "ликер", "детское"]):
                    continue
                reasons.append(f"SUSPICIOUS_WORD:{bad}")
                if severity == "ok":
                    severity = "high"
                break

        # 3. Длина matched / длина query
        q_len = len(norm(query))
        m_len = len(norm(m_name))
        if q_len > 0:
            ratio = m_len / q_len
            if ratio > 3.5 and q_len < 25:
                reasons.append(f"LENGTH_RATIO:{ratio:.1f}")
                if severity == "ok":
                    severity = "high"

        # 4. Категория не соответствует ожидаемой
        for q_key, cats in EXPECTED_CATEGORIES.items():
            if q_key in query.lower() or query.lower() == q_key:
                if m_cat and m_cat not in cats:
                    reasons.append(f"UNEXPECTED_CATEGORY:{m_cat}")
                    if severity in ("ok", "high"):
                        severity = "high"
                break

        # 5. Метод fuzzy со низким score
        method = r_info.get("method", "?")
        score = r_info.get("score", 100)
        if method.startswith("fuzzy") and score < 92:
            reasons.append(f"LOW_SCORE:{method}:{score}")
            if severity == "ok":
                severity = "medium"

        entry = {
            "query": query,
            "matched_id": ing_id,
            "matched_name": m_name,
            "matched_category": m_cat,
            "method": method,
            "score": score,
            "q_words": sorted(q_kw),
            "m_words": sorted(m_kw),
            "overlap": sorted(overlap),
            "reasons": reasons,
            "severity": severity,
            "recipes": part_in_recipes.get(query, [])[:5],
        }
        audit.append(entry)
        if severity == "critical":
            critical.append(entry)

    # Сохраняем
    with open(OUT_AUDIT, "w", encoding="utf-8") as f:
        json.dump(audit, f, ensure_ascii=False, indent=2)
    with open(OUT_CRITICAL, "w", encoding="utf-8") as f:
        json.dump(critical, f, ensure_ascii=False, indent=2)

    # Статистика
    by_sev = defaultdict(int)
    for e in audit:
        by_sev[e["severity"]] += 1

    print(f"\n=== АУДИТ LOOKUP ===")
    print(f"  ok:       {by_sev['ok']}")
    print(f"  medium:   {by_sev['medium']}")
    print(f"  high:     {by_sev['high']}")
    print(f"  critical: {by_sev['critical']}")
    print(f"\n[ok] {OUT_AUDIT}: {len(audit)}")
    print(f"[ok] {OUT_CRITICAL}: {len(critical)}")

    # Печатаем критичные
    print(f"\n=== КРИТИЧНЫЕ ({len(critical)}) ===")
    for e in critical[:60]:
        recs = ", ".join(e["recipes"][:2])
        print(f"  '{e['query']}' → '{e['matched_name']}' [{e['matched_category']}]")
        print(f"      причины: {', '.join(e['reasons'])}")
        if recs:
            print(f"      в рецептах: {recs}")
    if len(critical) > 60:
        print(f"  ... и ещё {len(critical) - 60}, полный список в {OUT_CRITICAL}")

    # Печатаем high
    high = [e for e in audit if e["severity"] == "high"]
    print(f"\n=== HIGH ({len(high)}) ===")
    for e in high[:40]:
        print(f"  '{e['query']}' → '{e['matched_name']}' [{e['matched_category']}]")
        print(f"      причины: {', '.join(e['reasons'])}")
    if len(high) > 40:
        print(f"  ... и ещё {len(high) - 40}")


if __name__ == "__main__":
    main()