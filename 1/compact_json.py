import json
import os

FILES = [
    'ingredients_used.json',
    'ingredients_main.json',
    'ingredients_drinks.json',
    'ingredients_exotic.json',
    'ingredients_restaurant.json',
    'ingredients_supplements.json',
]

for fname in FILES:
    if not os.path.exists(fname):
        print(f'⚠️  {fname} не найден, пропускаю')
        continue
    with open(fname, encoding='utf-8') as f:
        data = json.load(f)
    # Компактно: без отступов, без пробелов после разделителей
    with open(fname, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, separators=(',', ':'))
    size_mb = os.path.getsize(fname) / 1024 / 1024
    print(f'{fname}: {size_mb:.1f} MB')