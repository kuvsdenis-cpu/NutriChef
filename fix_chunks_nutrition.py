import json
import re
import os
import math

# === НАСТРОЙКИ ===
CHUNKS_DIR = "app/src/main/assets/cookbook"
INDEX_FILE = "app/src/main/assets/cookbook_index.json"
LOOKUP_FILE = "app/src/main/assets/ingredient_lookup.json"
# Если у тебя есть файл с полной базой ингредиентов (как в примере chunk_0052), укажи его здесь.
# Если нет, оставь пустым, и скрипт будет использовать усредненные значения.
INGREDIENT_DB_FILE = "ingredients_restaurant.json" 

def load_ingredient_db(path):
    """Загружает базу ингредиентов по ID"""
    db = {}
    if not os.path.exists(path):
        return db
    try:
        with open(path, 'r', encoding='utf-8') as f:
            data = json.load(f)
            # Предполагаем, что это список объектов с полем 'id'
            if isinstance(data, list):
                for item in data:
                    if 'id' in item:
                        db[item['id']] = item
    except Exception as e:
        print(f"⚠️ Не удалось загрузить базу ингредиентов: {e}")
    return db

def load_lookup(path):
    """Загружает словарь поиска: {название: id}"""
    lookup = {}
    try:
        with open(path, 'r', encoding='utf-8') as f:
            data = json.load(f)
            # Структура может быть разной, адаптируем под типичный lookup
            if isinstance(data, dict):
                for key, val in data.items():
                    # Если значение - объект с id
                    if isinstance(val, dict) and 'id' in val:
                        lookup[key.lower()] = val['id']
                    # Если значение - просто id
                    elif isinstance(val, int):
                        lookup[key.lower()] = val
    except Exception as e:
        print(f"⚠️ Ошибка загрузки lookup: {e}")
    return lookup

def get_nutrition_from_db(ing_id, db):
    if ing_id in db:
        item = db[ing_id]
        return {
            "cal": item.get("calories", 0),
            "prot": item.get("protein", 0),
            "fat": item.get("fat", 0),
            "carb": item.get("carbs", 0)
        }
    return None

# Усредненная база на 100г (если не нашли в lookup/db)
FALLBACK = {
    "мясо": {"cal": 250, "prot": 20, "fat": 15, "carb": 0},
    "курица": {"cal": 160, "prot": 23, "fat": 8, "carb": 0},
    "овощ": {"cal": 30, "prot": 1, "fat": 0, "carb": 6},
    "мука": {"cal": 330, "prot": 10, "fat": 1, "carb": 75},
    "сахар": {"cal": 398, "prot": 0, "fat": 0, "carb": 100},
    "масло": {"cal": 884, "prot": 0, "fat": 100, "carb": 0},
}

def get_fallback_nutrition(name):
    name_l = name.lower()
    for key, vals in FALLBACK.items():
        if key in name_l:
            return vals
    return {"cal": 0, "prot": 0, "fat": 0, "carb": 0}

def convert_to_grams(weight, unit):
    if unit == 'kg': return weight * 1000
    if unit == 'ml': return weight 
    if unit in ['tbsp', 'ст.л.']: return weight * 15
    if unit in ['tsp', 'ч.л.']: return weight * 5
    if unit == 'pcs': return weight * 50 
    return weight 

def process_all_chunks():
    print("🚀 Загрузка баз данных...")
    ing_db = load_ingredient_db(INGREDIENT_DB_FILE)
    lookup = load_lookup(LOOKUP_FILE)
    
    if not os.path.exists(INDEX_FILE):
        print("❌ Нет индекса чанков!"); return

    with open(INDEX_FILE, 'r', encoding='utf-8') as f:
        index_data = json.load(f)
        
    total_chunks = index_data.get('chunks_count', 0)
    print(f"📊 Найдено {total_chunks} чанков. Начинаем расчет...")

    for i in range(total_chunks):
        chunk_path = os.path.join(CHUNKS_DIR, f"chunk_{i}.json")
        if not os.path.exists(chunk_path): continue
        
        try:
            with open(chunk_path, 'r', encoding='utf-8') as f:
                recipes = json.load(f)
            
            updated = False
            for recipe in recipes:
                t_cal = t_prot = t_fat = t_carb = 0.0
                
                if "ingredients" in recipe:
                    for ing in recipe["ingredients"]:
                        if isinstance(ing, dict):
                            name = ing.get("namePart", "")
                            weight = ing.get("weight", 0)
                            unit = ing.get("unit", "g")
                            
                            grams = convert_to_grams(weight, unit)
                            
                            # 1. Ищем в Lookup
                            ing_id = lookup.get(name.lower())
                            nutrition = None
                            
                            # 2. Если нашли ID, ищем в полной БД
                            if ing_id and ing_db:
                                nutrition = get_nutrition_from_db(ing_id, ing_db)
                            
                            # 3. Если не нашли, берем заглушку
                            if not nutrition:
                                fb = get_fallback_nutrition(name)
                                factor = grams / 100.0
                                nutrition = {k: v * factor for k, v in fb.items()}
                            else:
                                # В БД обычно на 100г
                                factor = grams / 100.0
                                nutrition = {k: v * factor for k, v in nutrition.items()}

                            t_cal += nutrition["cal"]
                            t_prot += nutrition["prot"]
                            t_fat += nutrition["fat"]
                            t_carb += nutrition["carb"]

                recipe["calories"] = round(t_cal, 1)
                recipe["protein"] = round(t_prot, 1)
                recipe["fat"] = round(t_fat, 1)
                recipe["carbs"] = round(t_carb, 1)
                updated = True

            if updated:
                with open(chunk_path, 'w', encoding='utf-8') as f:
                    json.dump(recipes, f, ensure_ascii=False, indent=2)
                    
        except Exception as e:
            print(f"❌ Ошибка в чанке {i}: {e}")

    print("\n✅ ГОТОВО! Чанки обновлены реальными данными.")

if __name__ == "__main__":
    process_all_chunks()