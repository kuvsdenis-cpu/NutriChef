# build_lookup.py
# -*- coding: utf-8 -*-
"""
Быстрая версия: fuzzy только по кандидатам через инвертированный индекс по леммам.

Итерация 5:
  - Убраны self-aliases (X → X), которые не работают
  - Расширены LEMMA_OVERRIDES для проблемных слов (печенье, ботва, шелуха, корж)
  - lemma_to_keys как set
  - единый пайплайн match_by_lemmas()
  - subset: все леммы запроса ⊆ леммы имени, min(extra)
  - alias идёт через полный пайплайн
"""
import json, re, os, time
from collections import OrderedDict, defaultdict
from rapidfuzz import fuzz, process

try:
    import pymorphy3
    MORPH = pymorphy3.MorphAnalyzer()
    HAS_MORPH = True
except ImportError:
    HAS_MORPH = False
    print("[!] pip install pymorphy3 pymorphy3-dicts-ru")

INGREDIENTS_FILES = [
    "ingredients_main.json",
    "ingredients_drinks.json",
    "ingredients_exotic.json",
    "ingredients_restaurant.json",
    "ingredients_supplements.json",
]
COOKBOOK = "cookbook.json"
OUT_LOOKUP = "ingredient_lookup.json"
OUT_REPORT = "ingredient_lookup_report.json"

FUZZY_THRESHOLD_HIGH = 92
FUZZY_THRESHOLD_HIGH_SHORT = 96
FUZZY_THRESHOLD_LOW = 88

MIN_LEN_FUZZY = 3
MIN_WORD_LEN = 2
MAX_CANDIDATES_PER_LEMMA = 3000
MAX_LEMMAS_TO_TRY = 4
FUZZY_TOP_N = 5
EXTRA_LEMMA_PENALTY = 3
SUBSET_MAX_CANDIDATES = 2000

STOPWORDS = {
    "и","или","но","а","с","из","для","на","по","в","к","о","об","от","до",
    "через","между","среди","вокруг","без","при","у","за","под","над","перед",
    "не","ни","же","бы","ли","то","как","так","что","чтобы","это","весь","всё",
    "вся","все","этот","эта","эти","тот","та","те","свой",
    "своя","своё","свои","мой","моя","моё","мои","наш","наша","наше","наши",
    "его","её","их","мне","тебе","ему","ей","нам","вам","им",
}

UNITS = {
    "стакан","стакана","стаканов","стаканчик","стаканчика","стаканчиков",
    "чашка","чашки","чашек","чашечка","чашечки",
    "ложка","ложки","ложек","ложечка","ложечки",
    "столовая","столовой","столовые","столовых","столовую",
    "чайная","чайной","чайные","чайных","чайную",
    "грамм","грамма","граммов","г","кг","килограмм","килограмма","килограммов",
    "фунт","фунта","фунтов","унция","унции","унций","oz","lb","lbs",
    "литр","литра","литров","мл","миллилитр","миллилитра","миллилитров",
    "штука","штуки","штук","шт","банка","банки","банок","пачка","пачки","пачек",
    "головка","головки","головок","зубчик","зубчика","зубчиков","зубчики",
    "стебель","стебля","стеблей","веточка","веточки","веток","ветка",
    "пучок","пучка","пучков","ломтик","ломтика","ломтиков","ломтики","ломтями",
    "кусок","куска","кусков","кусочек","кусочка","кусочков",
    "щепотка","щепотки","щепоток","капля","капли","капель",
    "кочан","кочана","кочанов","луковица","луковицы","луковиц",
    "половина","половины","половинки","половину","треть","трети","четверть",
    "большой","большая","большое","большие","больших",
    "маленький","маленькая","маленькое","маленькие","маленьких",
    "средний","средняя","среднее","средние","средних",
    "крупный","крупная","крупное","крупные","крупных",
    "небольшой","небольшая","небольшое","небольшие","небольших",
    "малый","малая","малое","малые",
    "целый","целая","целое","целые","целых",
    # Единицы из 1000.menu (после нормализации)
    "cup","tsp","tbsp","dsp","to_taste","g","kg","ml","l","pcs",
}

ADJECTIVES_NOISE = {
    "свежий","свежая","свежее","свежие","свежих","свежего","свежему","свежим",
    "сушеный","сушеная","сушеное","сушеные","сушеных","сушеного",
    "замороженный","замороженная","замороженное","замороженные",
    "консервированный","консервированная","консервированное","консервированные",
    "маринованный","маринованная","маринованное","маринованные",
    "соленый","соленая","соленое","соленые","соленых",
    "копченый","копченая","копченое","копченые",
    "вареный","вареная","вареное","варенные","вареные",
    "жареный","жареная","жареное","жареные",
    "молотый","молотая","молотое","молотые","молотого","молотых",
    "измельченный","измельченная","измельченное","измельченные",
    "нарезанный","нарезанная","нарезанное","нарезанные","нарезанного","нарезанных","нарезанными",
    "очищенный","очищенная","очищенное","очищенные","очищенного","очищенных",
    "натертый","натертая","натертое","натертые",
    "раздавленный","раздавленная","раздавленное","раздавленные",
    "раскрошенный","раскрошенная","раскрошенное","раскрошенные",
    "тонкий","тонкая","тонкое","тонкие","тонких",
    "толстый","толстая","толстое","толстые",
    "мелкий","мелкая","мелкое","мелкие","мелко",
    "крупно","грубо",
    "сладкий","сладкая","сладкое","сладкие",
    "острый","острая","острое","острые",
    "кислый","кислая","кислое","кислые",
    "горький","горькая","горькое","горькие",
    "спелый","спелая","спелое","спелые",
    "незрелый","незрелая",
    "холодный","холодная","холодное","холодные","холодной",
    "горячий","горячая","горячее","горячие",
    "теплый","теплая","теплое","теплые",
    "кошерный","кошерная","кошерное","кошерные",
    "морской","морская","морское","морские",
    "речной","речная","речное","речные",
    "куриный","куриная","куриное","куриные",
    "говяжий","говяжья","говяжье","говяжьи",
    "свиной","свиная","свиное","свиные",
    "бараний","баранья","баранье","бараньи",
    "утиный","утиная","утиное","утиные",
    "первый","первая","первое","первые","первого","первых",
    "второй","вторая","второе","вторые",
    "низкий","низкая","низкое","низкие","низким","низкого",
    "высокий","высокая","высокое","высокие",
    "темный","темная","темное","темные","темного","темной",
    "светлый","светлая","светлое","светлые",
    "красный","красная","красное","красные","красного","красной","красных",
    "зеленый","зеленая","зеленое","зеленые","зеленого","зеленой","зеленых",
    "белый","белая","белое","белые","белого","белой","белых",
    "черный","черная","черное","черные","черного","черной","черных",
    "желтый","желтая","желтое","желтые",
    "коричневый","коричневая","коричневое","коричневые",
    "золотистый","золотистая",
    "рубленый","рубленая","рубленое","рубленые",
    "тертый","тертая","тертое","тертые",
    "растертый","растертая",
    "давленный",
    "готовый","готовая","готовое","готовые","готового","готовых",
    "любой","любая","любое","любые",
    "вкус","вкуса","вкусу","вкусом","вкусе",
    "аромат","цвет","вид","размер","форма","качество",
    "содержание","содержания","содержанием",
    "степень","степени",
    "желание","желания","возможность","возможности",
    "необходимость","необходимости",
    "количество","количества",
    "часть","части","частью",
    "конец","конца",
    "начало","начала",
    "сторона","стороны","стороной",
    "место","места","местом",
}

ALIASES = {
    # ============ масла/мука/молоко ============
    "пшеничная мука": "мука пшеничная",
    "мука пшеничная в/с": "мука пшеничная",
    "мука в/с": "мука пшеничная",
    "универсальная мука": "мука пшеничная",
    "мука универсальная": "мука пшеничная",
    "растительное масло": "масло растительное",
    "оливковое масло": "масло оливковое",
    "оливковое масло первого отжима": "масло оливковое",
    "сливочное масло": "масло сливочное",
    "несоленое сливочное масло": "масло сливочное",
    "масло сливочное несоленое": "масло сливочное",
    "сгущенное молоко": "молоко сгущенное",
    "сгущённое молоко": "молоко сгущенное",
    "сливки для взбивания": "сливки",
    "жирные сливки": "сливки",
    "сливки жирные": "сливки",
    # ============ яйца ============
    "куриное яйцо": "яйцо куриное",
    "куриные яйца": "яйца куриные",
    "яйцо куриное": "яйцо куриное",
    "перепелиное яйцо": "перепелиные яйца",
    # ============ томаты ============
    "томатная паста": "паста томатная",
    "томатное пюре": "пюре томатное",
    "томатный соус": "соус томатный",
    # ============ перец ============
    "черный перец": "перец черный",
    "чёрный перец": "перец черный",
    "молотый перец": "перец черный молотый",
    "свежемолотый черный перец": "перец черный молотый",
    "свежемолотый чёрный перец": "перец черный молотый",
    "перец горошком": "перец черный",
    "перец серрано": "перец серрано",
    "серрано перец": "перец серрано",
    "перец острый стручковый": "перец стручковый острый",
    "гвоздичный перец (душистый перец)": "перец душистый",
    "гвоздичный перец": "перец душистый",
    "смесь перцев горошком": "перец горошком",
    # ============ соль ============
    "кошерная соль": "соль",
    "морская соль": "соль",
    "морская соль крупная": "соль",
    "крупная соль": "соль",
    "соль морская": "соль",
    # ============ сахар ============
    "сахарный песок": "сахар",
    "сахар песок": "сахар",
    "сахар-песок": "сахар",
    "тростниковый сахар": "сахар",
    "коричневый сахар": "сахар",
    "сахарная пудра": "пудра сахарная",
    "ванильный сахар": "сахар ванильный",
    # ============ уксус ============
    "столовый уксус": "уксус",
    "уксус столовый": "уксус",
    "винный уксус": "уксус",
    "красный винный уксус": "уксус",
    "белый винный уксус": "уксус",
    "яблочный уксус": "уксус",
    "бальзамический уксус": "уксус бальзамический",
    # ============ бульон ============
    "куриный бульон": "бульон куриный",
    "овощной бульон": "бульон овощной",
    "говяжий бульон": "бульон говяжий",
    "мясной бульон": "бульон мясной",
    # ============ сок/цедра ============
    "лимонный сок": "сок лимонный",
    "свежевыжатый лимонный сок": "сок лимонный",
    "апельсиновая цедра": "цедра апельсина",
    # ============ капуста/лук ============
    "капуста белокочанная": "капуста белокочанная",
    "белокочанная капуста": "капуста белокочанная",
    "капуста": "капуста белокочанная",
    "лук репчатый": "лук репчатый",
    "репчатый лук": "лук репчатый",
    "красный лук": "лук красный",
    "зеленый лук": "лук зеленый",
    "зелёный лук": "лук зеленый",
    "лук-шалот": "лук-шалот",
    "шалот": "лук-шалот",
    # ============ какао/фасоль ============
    "какао-масло": "масло какао",
    "масло какао": "масло какао",
    "фасоль": "фасоль",
    "фасоль стручковая": "фасоль стручковая",
    "фасоль консервированная": "фасоль консервированная",

    # ============ под none/low из отчёта (первая партия) ============
    "картошка": "картофель",
    "манка": "крупа манная",
    "перловка": "крупа перловая",
    "корейская морковь": "морковь по-корейски",
    "морковь по корейски": "морковь по-корейски",
    "горчица зернистая": "горчица",
    "дижонская горчица": "горчица дижонская",
    "лимонная кислота": "кислота лимонная",
    "круглый рис": "рис круглозерный",
    "королевские креветки": "креветки королевские",
    "копченые ребрышки": "ребрышки копченые",
    "копчёные ребрышки": "ребрышки копченые",
    "мак пищевой": "мак",
    "пропаренный рис": "рис пропаренный",
    "блю кюрасао ликер": "ликер блю кюрасао",
    "блю кюрасао ликёр": "ликер блю кюрасао",
    "корень петрушки": "петрушка корень",
    "листья вишни": "вишня листья",
    "голяшки говяжьи": "голяшка говяжья",
    "семечки подсолнечника": "семена подсолнечника",
    "кедровые орешки": "кедровый орех",
    "мука амаранта": "мука амарантовая",
    "порошок имбиря": "имбирь молотый",
    "зелень кинзы": "кинза",
    "листья смородины": "лист смородиновый",
    "специи сухие": "специи",
    "апельсиновый ликер": "ликер апельсиновый",
    "апельсиновый ликёр": "ликер апельсиновый",

    # ============ бренды/заимствования ============
    "джин": "джин",
    "кока-кола": "кока-кола",
    "кока кола": "кока-кола",

    # ============================================================
    #  НОВЫЕ (вторая партия) — только рабочие варианты.
    #  Self-aliases (X → X) убраны — они бесполезны, если X нет в USDA.
    # ============================================================

    # --- Рыба: рабочие только если есть близкое в USDA ---
    "ледяная рыба": "рыба ледяная",
    "икра сазана": "икра рыбная",
    "щучья икра": "икра рыбная",
    "икра трески": "икра трески",
    "кальмар тушка": "кальмар",
    "виноградные улитки": "улитки виноградные",
    "брюшки семги": "брюшко семги",

    # --- Мясо ---
    "куриные бедрышки": "бедро куриное",
    "филе утки": "филе утиное",
    "мясо страуса": "страус",
    "мясо косули": "косуля",
    "мясо нутрии": "нутрия",
    "сердце индейки": "сердце индейки",
    "колбаса полукопченая": "колбаса",
    "охотничьи колбаски": "колбаски охотничьи",
    "сахарные кости": "кости сахарные",

    # --- Овощи ---
    "молодые кабачки": "кабачки",
    "молодая капуста": "капуста",
    "луковая шелуха": "шелуха лука",
    "морковная ботва": "ботва моркови",
    "свекольная ботва": "ботва свеклы",
    "салат-латук": "латук",
    "салат корн": "корн салат",
    "спаржевая фасоль": "фасоль спаржевая",
    "спаржа фиолетовая": "спаржа",
    "ростки бамбука": "бамбук",
    "арбузные корки": "корки арбуза",
    "листья ежевики": "ежевика листья",

    # --- Грибы ---
    "грузди": "груздь",
    "рыжики": "рыжик",
    "горькушки": "горькушка",
    "строчки": "строчок",
    "королевские шампиньоны": "шампиньоны",

    # --- Крупы, макароны, тесто ---
    "макароны гнезда": "макароны",
    "макароны ракушки": "макароны",
    "китайская лапша быстрого приготовления": "лапша",
    "пророщенная гречка": "гречка",
    "пророщенный овес": "овес",
    "пророщенная соя": "соя",
    "птитим": "кускус",
    "готовое слоеное дрожжевое тесто": "тесто слоеное",
    "готовая закваска": "закваска",
    "коржи вафельные": "вафельные коржи",
    "коржи песочные": "песочные коржи",
    "коржи бисквитные": "бисквитные коржи",
    "коржи готовые": "корж",
    "готовое песочное печенье": "печенье песочное",
    "печенье савоярди": "печенье савоярди",

    # --- Молочка и сыры ---
    "сыр любой": "сыр",
    "сыр косичка": "сыр косичка",
    "фетакса": "фета",
    "чечил": "сыр чечил",
    "рассольный сыр": "сыр рассольный",
    "страчателла": "сыр страчателла",
    "готовый паштет": "паштет",

    # --- Специи, травы ---
    "орегано сухой": "орегано",
    "майоран сухой": "майоран",
    "порошок горчицы": "горчица порошок",
    "таркинский перец": "перец",
    "цветки липы": "липа цветки",
    "ванильная настойка": "настойка ванильная",
    "глютамат натрия": "глутамат натрия",
    "винный камень": "винный камень",
    "зверобой": "зверобой",
    "чистотел": "чистотел",
    "щирица": "щирица",
    "конопляное зерно": "семена конопли",

    # --- Напитки ---
    "ликер baileys": "ликер baileys",
    "сухой кисель": "кисель сухой",
    "сухой квас": "квас сухой",
    "виноградный жмых": "жмых виноградный",
    "вино крепкое (мадера)": "вино крепленое",

    # --- Прочее ---
    "кора дуба": "кора дуба",
    "кора берёзы": "кора березы",
    "кора березы": "кора березы",
    "миндальные лепестки": "лепестки миндаля",
    "ядра косточек абрикоса": "ядра абрикосовых косточек",
}

LEMMA_OVERRIDES = {
    # --- Заимствования / бренды ---
    "джин": "джин", "джина": "джин", "джины": "джин",
    "кока": "кока", "кола": "кола",
    "кока-кола": "кока-кола", "кока кола": "кока-кола",
    "терн": "терн", "тёрн": "терн", "терна": "терн", "терны": "терн",
    "кизил": "кизил", "кизила": "кизил",
    "лемонграсс": "лемонграсс", "лемонграсса": "лемонграсс",
    "груздь": "груздь", "груздя": "груздь", "грузди": "груздь",
    "ранет": "ранет", "ранетка": "ранет", "ранетки": "ранет",

    # --- Проблемные склонения ---
    "рёбрышко": "ребрышко", "ребрышко": "ребрышко",
    "рёбрышки": "ребрышко", "ребрышки": "ребрышко",
    "голяшка": "голяшка", "голяшки": "голяшка",

    # --- pymorphy3 ошибается: «печенье» → «печение» ---
    "печенье": "печенье", "печенья": "печенье", "печенью": "печенье",
    "печеньем": "печенье", "печений": "печенье",

    # --- Прилагательные, не лемматизируются правильно ---
    "ботва": "ботва", "ботвы": "ботва",
    "шелуха": "шелуха", "шелухи": "шелуха",
    "лепесток": "лепесток", "лепестки": "лепесток",
    "лепестков": "лепесток", "лепестка": "лепесток",
    "корж": "корж", "коржи": "корж", "коржей": "корж",

    # --- Прочее ---
    "косуля": "косуля", "косули": "косуля",
    "нутрия": "нутрия", "нутрии": "нутрия",
    "корнишон": "корнишон", "корнишоны": "корнишон",
    "цыпленок": "цыпленок", "цыплёнок": "цыпленок",
    "цыплята": "цыпленок",
    "брюшко": "брюшко", "брюшки": "брюшко",
}

CATEGORY_BLACKLIST_FOR_QUERY = {
    "сахар":    {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Vegetables and Vegetable Products"},
    "соль":     {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "уксус":    {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "мука":     {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "масло":    {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages"},
    "молоко":   {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "яйцо":     {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "яйца":     {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "капуста":  {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "морковь":  {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "помидор":  {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "перец":    {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages"},
    "виноград": {"Snacks", "Beverages", "Sweets"},
    "курица":   {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "говядина": {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "свинина":  {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
    "сыр":      {"Snacks", "Fruits and Fruit Juices", "Alcoholic Beverages",
                 "Beverages", "Sweets"},
}


def is_bad_category(query: str, ing: dict) -> bool:
    q = query.lower().strip()
    cat = (ing.get("category") or "").strip()
    if not cat:
        return False
    for key, bad in CATEGORY_BLACKLIST_FOR_QUERY.items():
        if q == key or q.startswith(key + " ") or q.startswith(key + ","):
            return cat in bad
    return False


LEMMA_CACHE = {}


def lemma(w: str) -> str:
    if not w:
        return w
    override = LEMMA_OVERRIDES.get(w)
    if override is not None:
        return override
    cached = LEMMA_CACHE.get(w)
    if cached is not None:
        return cached
    if HAS_MORPH:
        try:
            l = MORPH.parse(w)[0].normal_form
        except Exception:
            l = w
    else:
        l = w
    l = LEMMA_OVERRIDES.get(l, l)
    LEMMA_CACHE[w] = l
    return l


def lemmas_of(s: str):
    if not s:
        return []
    s = (s or "").strip().lower().replace("ё", "е")
    s = re.sub(r"\([^)]*\)", " ", s)
    s = re.sub(r"[«»\"'`]", " ", s)
    s = re.sub(r"[^a-zа-я0-9\-]+", " ", s)
    s = re.sub(r"\b\d+[\/\.]\d+\b", " ", s)
    s = re.sub(r"\b\d+\b", " ", s)
    out = []
    for w in s.split():
        w = w.strip("-")
        if len(w) < MIN_WORD_LEN:
            continue
        if w in STOPWORDS or w in UNITS or w in ADJECTIVES_NOISE:
            continue
        l = lemma(w)
        if len(l) < MIN_WORD_LEN:
            continue
        if l in STOPWORDS or l in UNITS or l in ADJECTIVES_NOISE:
            continue
        out.append(l)
    return out


def clean_query(s: str):
    if not s:
        return [], ""
    raw = s.strip()
    raw = raw.split(",")[0]
    raw = re.split(r"\s+или\s+", raw)[0]
    raw = re.split(r"\s+с\s+", raw)[0]
    raw = re.split(r"\s+(без|для|на|в|от|до|при)\s+", raw)[0]
    raw = raw.split("/")[0]
    raw = re.sub(r"\d+[\/\.]?\d*", " ", raw)
    lemmas = lemmas_of(raw)
    return lemmas, " ".join(lemmas)


def load(path):
    if not os.path.exists(path):
        print(f"[skip] {path}")
        return []
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def normalize_name(s: str) -> str:
    return (s or "").strip().lower().replace("ё", "е")


def pick_best_exact(query: str, candidates: list):
    if not candidates:
        return None
    good = [c for c in candidates if not is_bad_category(query, c)]
    if not good:
        good = candidates
    q = normalize_name(query)
    for c in good:
        if normalize_name(c.get("name", "")) == q:
            return c
    return min(good, key=lambda c: len(c.get("name", "")))


def main():
    t0 = time.time()

    # ===== 1. База =====
    by_id = {}
    for f in INGREDIENTS_FILES:
        data = load(f)
        print(f"  {f}: {len(data)} записей")
        for ing in data:
            if not isinstance(ing, dict):
                continue
            iid = ing.get("id")
            if iid is None:
                continue
            by_id.setdefault(iid, ing)
    print(f"Уникальных id: {len(by_id)}")

    # ===== 2. Индексы =====
    exact = defaultdict(list)
    lemma_to_keys = defaultdict(set)
    by_exact_name = {}
    key_to_ing = {}

    for ing in by_id.values():
        nm = ing.get("name")
        if not nm:
            continue
        nm_norm = normalize_name(nm)
        by_exact_name.setdefault(nm_norm, ing)
        lemmas = lemmas_of(nm)
        if not lemmas:
            continue
        key = " ".join(sorted(set(lemmas)))
        exact[key].append(ing)
        if key not in key_to_ing:
            key_to_ing[key] = ing
        for l in set(lemmas):
            lemma_to_keys[l].add(key)

    print(f"Лемм-индекс: exact_keys={len(exact)}, уникальных лемм={len(lemma_to_keys)}")
    print(f"Подготовка индексов: {time.time()-t0:.1f}с")

    # ===== 3. namePart из cookbook =====
    cookbook = load(COOKBOOK)
    print(f"Рецептов: {len(cookbook)}")
    parts = OrderedDict()
    for rec in cookbook:
        for ing in rec.get("ingredients", []) or []:
            if isinstance(ing, dict):
                n = (ing.get("namePart") or "").strip()
                if n:
                    parts[n] = parts.get(n, 0) + 1
    print(f"Уникальных namePart: {len(parts)}")

    # ===== 4. Функции матчинга =====

    def fuzzy_by_candidates(query_lemmas, query_key):
        sorted_lemmas = sorted(
            set(query_lemmas),
            key=lambda l: len(lemma_to_keys.get(l, ()))
        )
        candidates = set()
        for l in sorted_lemmas[:MAX_LEMMAS_TO_TRY]:
            keys = lemma_to_keys.get(l)
            if not keys:
                continue
            if len(keys) > MAX_CANDIDATES_PER_LEMMA:
                continue
            candidates.update(keys)
            if len(candidates) >= MAX_CANDIDATES_PER_LEMMA:
                break
        if not candidates:
            return None, 0
        cand_list = list(candidates)

        results = process.extract(
            query_key, cand_list,
            scorer=fuzz.token_sort_ratio,
            limit=FUZZY_TOP_N,
            score_cutoff=FUZZY_THRESHOLD_LOW,
        )
        if not results:
            return None, 0

        qset = set(query_lemmas)
        best = None

        for k, raw_score, _ in results:
            ing = key_to_ing.get(k)
            if ing is None:
                continue
            cand_lemmas = set(lemmas_of(ing.get("name", "")))
            if not cand_lemmas:
                continue
            if not (qset & cand_lemmas):
                continue
            score = float(raw_score)
            extra = len(cand_lemmas - qset)
            score -= extra * EXTRA_LEMMA_PENALTY
            if qset and qset.issubset(cand_lemmas):
                score = max(score, FUZZY_THRESHOLD_HIGH)
            if best is None or score > best[1]:
                best = (ing, score)

        if best is None:
            return None, 0
        return best[0], int(round(best[1]))

    def subset_by_lemmas(np_name, query_lemmas):
        if not query_lemmas:
            return None
        qset = set(query_lemmas)
        rare = min(qset, key=lambda l: len(lemma_to_keys.get(l, ())))
        keys = lemma_to_keys.get(rare, set())
        if not keys or len(keys) > SUBSET_MAX_CANDIDATES:
            return None
        best = None
        best_extra = 10**9
        for k in keys:
            c = key_to_ing.get(k)
            if c is None:
                continue
            if is_bad_category(np_name, c):
                continue
            c_lemmas = set(lemmas_of(c.get("name", "")))
            if not qset.issubset(c_lemmas):
                continue
            extra = len(c_lemmas - qset)
            if extra < best_extra:
                best = c
                best_extra = extra
                if extra == 0:
                    break
        return best

    def match_by_lemmas(np_name, lemmas, key):
        if not key:
            return None, None, 0
        # 1. exact
        sorted_key = " ".join(sorted(set(lemmas)))
        if sorted_key in exact:
            cand = pick_best_exact(np_name, exact[sorted_key])
            if cand is not None and not is_bad_category(np_name, cand):
                return cand, "exact", 100
        # 2. unique rare lemma
        for l in sorted(set(lemmas), key=lambda x: len(lemma_to_keys.get(x, ()))):
            keys = lemma_to_keys.get(l, set())
            if not keys or len(keys) > MAX_CANDIDATES_PER_LEMMA:
                continue
            if len(keys) == 1:
                cand = key_to_ing[next(iter(keys))]
                if not is_bad_category(np_name, cand):
                    return cand, "lemmas_unique", 100
                break
        # 3. subset
        cand = subset_by_lemmas(np_name, lemmas)
        if cand is not None:
            return cand, "subset", 95
        # 4. fuzzy
        cand_ing, sc = fuzzy_by_candidates(lemmas, key)
        if cand_ing is not None and not is_bad_category(np_name, cand_ing):
            effective_high = (FUZZY_THRESHOLD_HIGH_SHORT if len(lemmas) == 1
                              else FUZZY_THRESHOLD_HIGH)
            if sc >= effective_high:
                return cand_ing, "fuzzy", sc
        return None, None, 0

    def try_alias(np_lower, np_name):
        if np_lower not in ALIASES:
            return None, None, 0
        alias_text = ALIASES[np_lower]
        # 1. точное имя
        alias_norm = normalize_name(alias_text)
        if alias_norm in by_exact_name:
            cand = by_exact_name[alias_norm]
            if not is_bad_category(np_name, cand):
                return cand, "alias_exact", 100
        # 2. полный пайплайн по леммам алиаса
        a_lemmas, a_key = clean_query(alias_text)
        cand, method, score = match_by_lemmas(alias_text, a_lemmas, a_key)
        if cand is not None:
            return cand, "alias_" + (method or "none"), score
        return None, None, 0

    # ===== 5. Матчинг =====
    lookup = {}
    report = []
    total = len(parts)
    t1 = time.time()

    for idx, np_name in enumerate(parts, 1):
        ing, method, score = None, "none", 0
        low_candidate = None
        np_lower = normalize_name(np_name)
        lemmas, key = clean_query(np_name)

        # 0. alias
        a_ing, a_method, a_score = try_alias(np_lower, np_name)
        if a_ing is not None:
            ing, method, score = a_ing, a_method, a_score

        # 1–4. прямой пайплайн
        if ing is None:
            d_ing, d_method, d_score = match_by_lemmas(np_name, lemmas, key)
            if d_ing is not None:
                ing, method, score = d_ing, d_method, d_score

        # 5. fuzzy-low
        if ing is None and key and len(key) >= MIN_LEN_FUZZY:
            cand_ing, sc = fuzzy_by_candidates(lemmas, key)
            if cand_ing is not None:
                if is_bad_category(np_name, cand_ing):
                    low_candidate = (cand_ing, "fuzzy_bad_cat", sc)
                else:
                    low_candidate = (cand_ing, "fuzzy_low", sc)

        # ===== ЗАПИСЬ =====
        if ing is not None:
            lookup[np_name] = {"id": ing["id"], "confidence": "high"}
            report.append({
                "query": np_name, "id": ing["id"], "matched_to": ing["name"],
                "category": ing.get("category", ""),
                "method": method, "score": score, "confidence": "high",
                "count": parts[np_name], "cleaned": key
            })
        elif low_candidate is not None:
            cand_ing, cand_method, cand_score = low_candidate
            lookup[np_name] = {
                "id": cand_ing["id"],
                "confidence": "low",
                "suggested_name": cand_ing["name"],
                "score": int(cand_score)
            }
            report.append({
                "query": np_name, "id": cand_ing["id"], "matched_to": cand_ing["name"],
                "category": cand_ing.get("category", ""),
                "method": cand_method, "score": cand_score, "confidence": "low",
                "count": parts[np_name], "cleaned": key
            })
        else:
            report.append({
                "query": np_name, "id": None, "matched_to": None,
                "category": None, "method": "none", "score": 0, "confidence": "none",
                "count": parts[np_name], "cleaned": key
            })

        if idx % 100 == 0 or idx == total:
            elapsed = time.time() - t1
            eta = (elapsed / idx) * (total - idx) if idx else 0
            high = sum(1 for v in lookup.values() if v["confidence"] == "high")
            low = sum(1 for v in lookup.values() if v["confidence"] == "low")
            none = sum(1 for r in report if r["confidence"] == "none")
            print(f"  [{idx}/{total}] elapsed={elapsed:.0f}s ETA={eta:.0f}s "
                  f"high={high} low={low} none={none}")

    # ===== 6. Сохранение =====
    with open(OUT_LOOKUP, "w", encoding="utf-8") as f:
        json.dump(lookup, f, ensure_ascii=False, indent=2)
    with open(OUT_REPORT, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)

    high = sum(1 for v in lookup.values() if v["confidence"] == "high")
    low = sum(1 for v in lookup.values() if v["confidence"] == "low")
    none = sum(1 for r in report if r["confidence"] == "none")

    print(f"\n[ok] {OUT_LOOKUP}: {len(lookup)} "
          f"(high={high}, low={low}, none={none})")
    print(f"[ok] {OUT_REPORT}: {len(report)}")

    print(f"\n=== LOW ({low}) ===")
    low_items = [(k, v) for k, v in lookup.items() if v["confidence"] == "low"]
    for q, v in low_items[:60]:
        print(f"  '{q}' → '{v.get('suggested_name')}' "
              f"[id={v['id']}, score={v.get('score')}]")
    if len(low_items) > 60:
        print(f"  ... и ещё {len(low_items) - 60}")

    print(f"\n=== NONE ({none}) ===")
    none_items = [r for r in report if r["confidence"] == "none"]
    for r in none_items[:60]:
        print(f"  '{r['query']}' (cleaned='{r['cleaned']}')")
    if len(none_items) > 60:
        print(f"  ... и ещё {len(none_items) - 60}")

    print(f"\nВсего: {time.time() - t0:.1f}с")


if __name__ == "__main__":
    main()