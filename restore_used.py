import json
import os

USED_PATH = 'app/src/main/assets/ingredients_used.json'
REMOVED_PATH = 'removed_garbage.txt'

SOURCES = [
    'ingredients_main.json',
    'ingredients_drinks.json',
    'ingredients_exotic.json',
    'ingredients_restaurant.json',
    'ingredients_supplements.json',
]

# Загружаем ВСЕ источники
main_by_id = {}
for src in SOURCES:
    path = os.path.join('app', 'src', 'main', 'assets', src)
    if not os.path.exists(path):
        print(f'⚠️  {src} не найден')
        continue
    with open(path, encoding='utf-8') as f:
        data = json.load(f)
    for item in data:
        main_by_id[item['id']] = item
    print(f'{src}: {len(data)} записей')

print(f'Всего уникальных id: {len(main_by_id)}')

# Загружаем текущий used
with open(USED_PATH, encoding='utf-8') as f:
    used_data = json.load(f)
print(f'Сейчас в used: {len(used_data)}')

used_ids = {item['id'] for item in used_data}

# ids, которые были удалены
removed_ids = []
if os.path.exists(REMOVED_PATH):
    with open(REMOVED_PATH, encoding='utf-8') as f:
        for line in f:
            parts = line.strip().split('\t')
            if parts and parts[0].isdigit():
                removed_ids.append(int(parts[0]))
    print(f'В отчёте удалённых: {len(removed_ids)}')

# Восстанавливаем
restored = 0
missing = []
for rid in removed_ids:
    if rid in used_ids:
        continue
    if rid in main_by_id:
        used_data.append(main_by_id[rid])
        restored += 1
    else:
        missing.append(rid)

used_data.sort(key=lambda x: x.get('id', 0))

with open(USED_PATH, 'w', encoding='utf-8') as f:
    json.dump(used_data, f, ensure_ascii=False, separators=(',', ':'))

size = os.path.getsize(USED_PATH) / 1024
print()
print(f'✅ Восстановлено: {restored}')
print(f'✅ Итого: {len(used_data)} записей, {size:.1f} KB')

if missing:
    print()
    print(f'⚠️  Не найдено в источниках: {len(missing)} id')
    print(f'   {missing}')