# diag.py
import json

with open('cookbook_1000menu.json', encoding='utf-8') as f:
    d = json.load(f)

print('Всего:', len(d))
print('С calories:', sum(1 for r in d if r.get('calories')))
print('С protein:', sum(1 for r in d if r.get('protein')))
print('С imageUrl:', sum(1 for r in d if r.get('imageUrl')))
print('С goalTag != Обычное:', sum(1 for r in d if r.get('goalTag') != 'Обычное'))
print('Дублей по name:', len(d) - len(set(r['name'] for r in d)))
print('Без ингредиентов:', sum(1 for r in d if not r.get('ingredients')))
print('Без шагов:', sum(1 for r in d if not r.get('steps')))
print()
print('Ключи первого рецепта:', list(d[0].keys()))
print()
print('Первый рецепт:')
print(json.dumps(d[0], ensure_ascii=False, indent=2)[:800])