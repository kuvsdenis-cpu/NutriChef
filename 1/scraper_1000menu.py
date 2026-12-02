# scraper_1000menu.py
# -*- coding: utf-8 -*-
"""
Единый скрапер 1000.menu с полной классификацией и скачиванием картинок.

Особенности:
  • Картинки: og:image без "_color_" (чистое фото автора),
    fallback на img[itemprop=image] с очисткой /res/N/,
    только в крайнем случае — og:image с _color_ (обложка с текстом)
  • КБЖУ: calories / protein / fat / carbs (на всё блюдо)
  • servings, cookingTimeMin, difficulty, goalTag
  • tags (все фильтры приложения)
  • siteCategories (рубрики сайта)
  • Локальное хранение картинок: WebP 640×640 q65 в app/src/main/assets/images/

Дедупликация по name.

Запуск:
    py scraper_1000menu.py
    py scraper_1000menu.py --regular 5000 --diet 5000
    py scraper_1000menu.py --fresh
    py scraper_1000menu.py --no-images        # без скачивания картинок

Установка:
    pip install requests beautifulsoup4 pillow transliterate
"""

import json
import os
import re
import time
import random
import hashlib
import threading
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor, as_completed

import requests
from bs4 import BeautifulSoup
from PIL import Image
from transliterate import translit


# =============================================================================
#  КОНФИГ
# =============================================================================

BASE_URL = "https://1000.menu"
HEADERS = {
    "User-Agent": (
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
        "AppleWebKit/537.36 (KHTML, like Gecko) "
        "Chrome/122.0.0.0 Safari/537.36"
    ),
    "Accept-Language": "ru-RU,ru;q=0.9,en;q=0.8",
}

SITEMAP_INDEX = f"{BASE_URL}/sitemap.xml"
SITEMAP_NS = {"sm": "http://www.sitemaps.org/schemas/sitemap/0.9"}
SITEMAP_CONTENT_PREFIXES = ("sitemap-content",)

OUTPUT_FILE = "cookbook_1000menu.json"
TEMP_FILE   = "cookbook_1000menu_temp.json"
URLS_CACHE  = "cookbook_1000menu_urls.json"

IMAGES_DIR = "app/src/main/assets/images"

RECIPE_WORKERS = 8
RECIPE_DELAY   = (0.4, 0.9)
REQUEST_TIMEOUT = 15
SAVE_EVERY = 50

TARGET_REGULAR = 10000
TARGET_DIET    = 10000

# Скачивание картинок
DOWNLOAD_IMAGES = True
IMG_MAX_WIDTH = 640
IMG_MAX_HEIGHT = 640
IMG_QUALITY = 65
IMG_TARGET_BYTES = 60 * 1024
IMG_MIN_QUALITY = 45
IMG_MIN_SIZE = 1024
IMG_MIN_DIMENSION = 80

UNIT_MAP = {
    "гр": "g", "г": "g", "грамм": "g", "грамма": "g", "граммов": "g",
    "кг": "kg", "килограмм": "kg", "килограмма": "kg", "килограммов": "kg",
    "мл": "ml", "миллилитр": "ml", "миллилитра": "ml", "миллилитров": "ml",
    "л": "l", "литр": "l", "литра": "l", "литров": "l",
    "шт": "pcs", "шт.": "pcs", "штука": "pcs", "штуки": "pcs", "штук": "pcs",
    "кусок": "pcs", "куска": "pcs", "кусков": "pcs",
    "кусочек": "pcs", "кусочка": "pcs", "кусочков": "pcs",
    "ломтик": "pcs", "ломтика": "pcs", "ломтиков": "pcs",
    "головка": "pcs", "головки": "pcs", "головок": "pcs",
    "зубчик": "pcs", "зубчика": "pcs", "зубчиков": "pcs",
    "пучок": "pcs", "пучка": "pcs", "пучков": "pcs",
    "веточка": "pcs", "веточки": "pcs", "веточек": "pcs",
    "стебель": "pcs", "стебля": "pcs", "стеблей": "pcs",
    "луковица": "pcs", "луковицы": "pcs", "луковиц": "pcs",
    "кочан": "pcs", "кочана": "pcs", "кочанов": "pcs",
    "банка": "pcs", "банки": "pcs", "банок": "pcs",
    "пачка": "pcs", "пачки": "pcs", "пачек": "pcs",
    "стак": "cup", "стак.": "cup", "стакан": "cup",
    "стакана": "cup", "стаканов": "cup",
    "чайн.л.": "tsp", "чайная": "tsp", "чайной": "tsp",
    "чайные": "tsp", "чайных": "tsp", "ч.л": "tsp", "ч.л.": "tsp",
    "стол.л.": "tbsp", "столовая": "tbsp", "столовой": "tbsp",
    "столовые": "tbsp", "столовых": "tbsp", "ст.л": "tbsp", "ст.л.": "tbsp",
    "десерт.л.": "dsp", "десертная": "dsp", "десертной": "dsp",
    "по вкусу": "to_taste", "по-вкусу": "to_taste",
}

SKIP_SLUGS = {
    "vse-recepty", "recepty", "catalog", "katalog",
    "retsepty", "vse", "glavnaya",
}

BREADCRUMB_CONTAINERS = (
    'nav[aria-label="breadcrumb"]', 'nav[aria-label="Breadcrumb"]',
    '.breadcrumbs', '.breadcrumb', '.bread-crumbs',
    '[itemprop="breadcrumb"]', '.crumbs',
    '.breadcrumb-trail', '.breadcrumb__list', '.breadcrumb-list',
)

STEP_CONTAINERS = (
    "ol.instructions", "div.instructions",
    "div[itemprop='recipeInstructions']",
    "ol[itemprop='recipeInstructions']",
    ".instructions", ".recipe-steps", ".steps",
    ".cooking-steps", ".step-list",
)


# =============================================================================
#  SLUG_MAP
# =============================================================================

SLUG_MAP = {
    "na-zavtrak": "breakfast", "omlety-recipes": "breakfast",
    "supj": "soup", "supy": "soup",
    "salaty": "salad", "salatj-na-zimu": "salad",
    "zakuski": "snack",
    "vtoroe-bludo": "dinner", "zvanji-uzhin": "dinner",
    "desert": "dessert", "dessert": "dessert",
    "tortj": "cake", "torty": "cake", "dlya-tortov": "baking",
    "pirogi": "pie", "pirozgki": "pie", "vareniki": "pie",
    "blinj-i-blinchiki": "pancake", "oladi": "pancake",
    "zapekanki": "casserole",
    "buterbrodj": "sandwich",
    "pitstsa": "pizza",
    "spagetti": "pasta", "lazanja": "pasta",
    "plov": "rice",
    "kasha-recipes": "grains",
    "garnirj": "side", "pure": "side",
    "sousj": "sauce", "bluda-s-podlivkoi": "sauce",
    "ragu": "stew", "gulash": "stew", "befstroganov": "stew",
    "shcherbet": "dessert", "kisel": "dessert",
    "napitki": "drink",
    "vino": "drink", "kvas": "drink",
    "mors": "drink", "kompot": "drink", "kompot-iz-slivy": "drink",
    "kofe": "hot-drink",
    "nastoika-na-vodke": "drink", "nastoiki-domashnie": "drink",
    "domashnie-nalivki": "drink", "samogon": "drink",
    "limonchello-domashnii": "drink",
    "alkogolnje-kokteili": "cocktail",
    "kotletj": "meat", "tefteli": "meat",
    "myaso-v-duxovke": "meat",
    "farsh-na-skovorode": "meat", "farsh-v-duxovke": "meat",
    "farshirovannyi-perec": "meat",
    "kartoshka-s-myasom": "meat", "golubtci": "meat",
    "steik": "meat", "svinina-na-skovorode": "meat",
    "otbivnye": "meat", "pechen-s-lukom": "meat",
    "xinkali": "meat", "chebureki": "meat", "pelmeni": "meat",
    "kurica-v-duxovke": "poultry", "kurica-na-skovorode": "poultry",
    "kurica-v-souse": "poultry", "kurica-s-gribami": "poultry",
    "ryba-v-duxovke": "fish",
    "griby-na-skovorode": "mushrooms", "zagotovki-iz-gribov": "mushrooms",
    "syr-v-duxovke": "dairy", "domashnii-sjr": "dairy",
    "tvorog-domashnii": "dairy", "pomidory-s-syrom": "dairy",
    "kartoshka-v-duxovke": "vegetable", "kartoshka-na-skovorode": "vegetable",
    "kartoshka-jarenaya": "vegetable", "tushenaya-kartoshka": "vegetable",
    "morkov-s-lukom": "vegetable", "svekla-morkov": "vegetable",
    "pomidory-s-chesnokom": "vegetable", "pomidory-s-lukom": "vegetable",
    "pomidory-v-duxovke": "vegetable", "ovoshchi-v-duxovke": "vegetable",
    "kapusta-na-skovorode": "vegetable", "kapusta-tushenaya": "vegetable",
    "kapusta-so-svekloi": "vegetable",
    "kabachki-na-skovorode": "vegetable", "kabachki-v-duxovke": "vegetable",
    "tykva-v-duxovke": "vegetable",
    "vjpechka": "baking", "vypechka": "baking",
    "pechenje-domashnee": "baking", "retsept-testa": "baking",
    "klyar": "baking", "muka": "baking", "retseptj-v-folge": "baking",
    "shashljki": "grilling",
    "bez-saxara": "sugar-free",
    "bez-laktozy": "dairy-free", "bez-moloka": "dairy-free",
    "pp-recepty": "healthy",
    "diety-recepty-dlya-poxudeniya": "low-calorie",
    "postnji-stol": "vegan", "postnye-blyuda": "vegan",
    "vegetarianskie-blyuda": "vegetarian",
    "prazdnichnji-stol": "holiday",
    "detskie-retseptj": "kid-friendly",
    "bjstro-i-vkusno": "quick",
    "domashnie-zagotovki": "make-ahead",
    "pomidory-na-zimu": "make-ahead",
    "v-bankax-na-zimu": "make-ahead",
    "bolgarskii-perec-na-zimu": "make-ahead",
    "baklajany-na-zimu": "make-ahead",
    "ogurcy-na-zimu": "make-ahead",
    "yabloki-na-zimu": "make-ahead",
}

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


def slugs_to_tags(slugs) -> set:
    out = set()
    for slug in slugs or []:
        s = (slug or "").lower()
        if s in SLUG_MULTI:
            out.update(SLUG_MULTI[s])
        elif s in SLUG_MAP:
            out.add(SLUG_MAP[s])
    return out


# =============================================================================
#  СКАЧИВАНИЕ И СЖАТИЕ КАРТИНОК
# =============================================================================

def _safe_image_name(name: str, max_len: int = 40) -> str:
    try:
        latin = translit(name, "ru", reversed=True)
    except Exception:
        latin = name
    clean = re.sub(r"[^a-zA-Z0-9-]", "", latin).strip("-")
    if not clean:
        clean = "recipe"
    if len(clean) > max_len:
        clean = clean[:max_len]
    h = hashlib.md5(name.encode("utf-8")).hexdigest()[:8]
    return f"{clean}_{h}"


def _compress_to_webp(src_path: str, dst_path: str) -> bool:
    try:
        img = Image.open(src_path)
    except Exception:
        return False

    if img.mode in ("RGBA", "LA", "P"):
        bg = Image.new("RGB", img.size, (255, 255, 255))
        if img.mode == "P":
            img = img.convert("RGBA")
        if img.mode == "RGBA":
            bg.paste(img, mask=img.split()[-1])
        else:
            bg.paste(img)
        img = bg
    elif img.mode != "RGB":
        img = img.convert("RGB")

    w, h = img.size
    if w > IMG_MAX_WIDTH or h > IMG_MAX_HEIGHT:
        ratio = min(IMG_MAX_WIDTH / w, IMG_MAX_HEIGHT / h)
        img = img.resize((max(1, int(w * ratio)), max(1, int(h * ratio))),
                         Image.LANCZOS)

    q = IMG_QUALITY
    try:
        img.save(dst_path, "WEBP", quality=q, method=6, optimize=True)
    except Exception:
        return False

    while os.path.getsize(dst_path) > IMG_TARGET_BYTES and q > IMG_MIN_QUALITY:
        q = max(IMG_MIN_QUALITY, q - 7)
        try:
            img.save(dst_path, "WEBP", quality=q, method=6, optimize=True)
        except Exception:
            break

    return True


def download_recipe_image(session: requests.Session, image_url: str,
                          recipe_name: str) -> str:
    """Скачивает картинку, сжимает в WebP, сохраняет. Возвращает локальный путь."""
    if not image_url or not image_url.startswith("http"):
        return ""

    os.makedirs(IMAGES_DIR, exist_ok=True)

    base = _safe_image_name(recipe_name)
    dst_path = os.path.join(IMAGES_DIR, base + ".webp")
    rel_path = f"images/{base}.webp"

    if os.path.isfile(dst_path):
        return rel_path

    tmp_path = dst_path + ".tmp"

    try:
        r = session.get(image_url, timeout=20,
                        headers={"User-Agent": HEADERS["User-Agent"]})
        if r.status_code != 200:
            return ""
        if not r.headers.get("Content-Type", "").lower().startswith("image/"):
            return ""

        with open(tmp_path, "wb") as f:
            f.write(r.content)

        if os.path.getsize(tmp_path) < IMG_MIN_SIZE:
            os.remove(tmp_path)
            return ""

        try:
            with Image.open(tmp_path) as im:
                if (im.size[0] < IMG_MIN_DIMENSION
                        or im.size[1] < IMG_MIN_DIMENSION):
                    os.remove(tmp_path)
                    return ""
        except Exception:
            os.remove(tmp_path)
            return ""

        ok = _compress_to_webp(tmp_path, dst_path)
        try:
            os.remove(tmp_path)
        except OSError:
            pass

        return rel_path if ok else ""
    except Exception:
        try:
            if os.path.exists(tmp_path):
                os.remove(tmp_path)
        except OSError:
            pass
        return ""


# =============================================================================
#  СЛОВАРИ КЛАССИФИКАЦИИ
# =============================================================================

SAFE_PHRASES = [
    "яйцо куриное", "яйца куриные", "куриное яйцо", "куриные яйца",
    "яйцо курин", "яйца курин", "куриного яйца", "куриных яиц",
    "яйцо перепелиное", "яйца перепелиные",
    "перепелиное яйцо", "перепелиные яйца",
    "яйцо перепел", "яйца перепел",
    "куриный белок", "куриный желток",
    "куриного белка", "куриного желтка",
    "яичный белок", "яичный желток",
    "яичного белка", "яичного желтка",
    "белок курин", "желток курин",
    "белок яйца", "желток яйца",
]

SAFE_FLOURS = [
    "мука кукурузн", "кукурузная мука", "кукурузной муки",
    "мука рисов", "рисовая мука", "рисовой муки",
    "мука гречнев", "гречневая мука",
    "мука миндальн", "миндальная мука",
    "мука кокосов", "кокосовая мука",
    "мука нутов", "нутовая мука",
    "мука льняная", "льняная мука",
    "мука овсян", "овсяная мука", "овсяной муки",
    "мука картофельн", "картофельная мука",
    "мука соев", "соевая мука",
    "крахмал", "крахмала", "крахмалом",
]

MEAT_WORDS = [
    "мясо", "мясн", "говяж", "говядин", "свин",
    "барани", "барань", "теляч", "телятин",
    "ягнятин", "козлятин", "конин", "оленин", "лосятин", "кабанин",
    "кролик", "зайц", "заяч",
    "хамон", "прошутт", "спек", "панчетт", "гуанчал", "брезаол",
    "чоризо", "салями", "пепперони", "хербал", "мортаделл",
    "бекон", "ветчин", "колбас", "сосиск", "сардельк",
    "сало", "шпик", "карбонад", "буженин", "окорок",
    "грудинк", "балык", "корейка", "шейка",
    "ростбиф", "стейк", "вырезк", "антрекот", "эскалоп",
    "бефстрог", "рульк",
    "рибай", "тибон", "стриплойн", "портерхаус", "томагавк",
    "ти-боун", "т-боун", "филей",
    "голяшк", "пашин", "кострец", "огузок",
    "толстый край", "тонкий край",
    "ребрышк", "ребер", "рёбрышк", "рёбер",
    "лопатк", "ножк", "голен", "бедр", "окорочк",
    "филе",
    "кабан", "косул", "лань", "буйвол", "бизон",
    "муфлон", "серн", "сайгак", "джейран",
    "фарш", "печенк", "печеночн", "почк", "сердц", "язык",
    "селезенк", "мозг",
    "паштет", "холодец", "студень", "заливн", "сальтисон",
    "потрох", "потрошк", "требух",
    "котлет", "тефтел", "фрикадел", "люля", "кебаб",
    "шашлык", "шашлыч", "голубц", "долма",
]

POULTRY_WORDS = [
    "куриц", "курин", "курочк", "курятин", "цыплен", "цыплён",
    "петух", "петуш", "клуш", "молодк",
    "индейк", "индюш", "индюшон",
    "утк", "утён", "утен",
    "гус", "гусын", "гусён", "гусен", "гусак", "селезн",
    "перепел", "перепёл",
    "куропатк", "рябчик", "фазан", "тетерев", "тетёр", "глухар",
    "корнишон",
    "куриное", "куриный", "куриные",
    "грудк", "крыл", "бедр", "голен", "окорочк", "филе",
]

FISH_WORDS = [
    "рыб", "рыбн",
    "лосос", "семг", "семьг", "форел", "кета", "кет",
    "горбуш", "нерка", "нерк", "кижуч", "чавыч",
    "сиг", "омуль", "ряпушк", "пеляд", "чир", "муксун",
    "нельм", "нельма", "таймен", "ленок", "ленк", "хариус",
    "голец", "гольц", "кундж", "микиж",
    "осетр", "осётр", "стерляд", "белуг", "севрюг", "шип", "калуг",
    "треск", "пикш", "наваг", "минтай", "сайд", "мерланг",
    "налим", "мень", "путасс",
    "карп", "карас", "карась", "сазан",
    "толстолобик", "толстолоб", "лещ", "язь", "голавл",
    "жерех", "линь", "линё", "плотв", "краснопёрк", "красноперк",
    "уклейк", "верховк", "чехон", "белоглаз",
    "окун", "судак", "ёрш", "ерш", "берш", "чоп",
    "сом", "щук",
    "камбал", "палтус", "калкан",
    "морск.язык", "морской язык", "палтусовидн",
    "сельд", "салак", "сардин", "сардинелл", "шпрот",
    "кильк", "тюльк", "хамс", "анчоус",
    "скумбри", "макрел", "тунец", "тунц", "пеламид",
    "дорад", "дорадо", "сибас", "лаврак",
    "зубан", "зубарь", "скорпен", "морск.ёрш", "морской ерш",
    "барабул", "барабульк", "ставрид", "вомер",
    "сериол", "луфар", "меч-рыб", "марлин",
    "махи-махи", "корифен", "летуч.рыб", "летучая рыб",
    "тилап", "пангасиус", "кларий", "нильск",
    "змееголов", "дори", "зубатк", "терпуг",
    "пинагор", "липарис",
    "ротан", "бычок", "подкаменщик", "гольян",
    "вьюн", "щиповк", "горчак", "пескар",
    "акул", "скат", "химер", "угор", "мурен",
    "мойв", "корюшк", "снеток",
    "бульон курин", "бульон мясн", "бульон рыбн",
    "бульон говяж", "бульон свин", "рыбный соус",
]

SEAFOOD_WORDS = [
    "креветк", "креветоч",
    "кальмар", "кальмаров",
    "миди", "мидий",
    "осьминог", "осьминож",
    "гребешк",
    "краб", "крабов", "крабовые палочк",
    "лангустин", "лангуст", "омар", "лобстер",
    "устриц", "ракушк", "рапанов", "рапан",
    "морск.коктейл", "морской коктейл",
    "морск.гребешок", "морской гребешок",
    "трепанг", "кукумари", "морск.ёж", "морской еж",
    "икра", "криль", "спрут",
]

DAIRY_WORDS = [
    "молок", "сливк", "сметан", "кефир", "йогурт", "ряженк",
    "простокваш", "айран", "тан", "кумыс", "сыворотк",
    "обрат", "пахт",
    "мацони", "катык", "сузьма", "чал",
    "творог", "творожн",
    "сыр", "сырн", "сырок",
    "маскарпоне", "рикотт", "моцарелл", "пармезан",
    "брынз", "фета", "чеддер", "гауд", "дор блю", "дорблю",
    "плавлен", "сливочн",
    "камамбер", "бри", "рокфор", "горгонзол", "пекорино",
    "эмментал", "груйер", "буррата", "страччиателл",
    "скаморц", "халлуми", "панир",
    "крем-чиз", "крем чиз", "филадельф",
    "топлен", "гхи", "сл.масло", "слив.масло", "сл. масло", "слив. масло",
    "казеин", "лактоз", "сгущенк", "сгущён",
    "мороженое",
]

EGGS_WORDS = ["яйц", "яичн", "желтк", "альбумин", "меланж"]

HONEY_WORDS = ["мед", "прополис", "перга", "маточное молочко"]

GLUTEN_WORDS = [
    "мука",
    "хлеб", "батон", "булк", "багет", "лаваш", "пита", "чиабатт",
    "манк", "манн", "макарон", "спагетти", "вермишел", "паста",
    "перловк", "пшениц", "рожь", "ржи", "ячмен", "ячневая",
    "овсян", "овес", "овсянк",
    "пиво", "соус соев", "соевый соус", "кускус", "булгур",
    "полба", "спельт", "фарина",
]

SUGAR_WORDS = [
    "сахар", "мед", "варень", "сироп", "сгущенк", "шоколад",
    "патока", "фруктоз", "декстроз", "глюкоз", "мальтоз",
    "ирис", "карамел", "нутелл", "сгущён",
]

SOY_WORDS = [
    "соя", "сои", "соев", "соевый", "соевого",
    "тофу", "эдамаме", "мисо", "темпе", "натто",
    "соевый соус", "соевое молоко", "соевая мука",
    "соевый белок", "соевые бобы",
]

MUSHROOM_WORDS = [
    "гриб", "грибн",
    "шампиньон", "вешенк", "опят", "опёнок", "опенок",
    "лисичк", "грузд",
    "боровик", "белый гриб", "подберезовик", "подберёзовик",
    "подосиновик", "масленок", "маслёнок",
    "рыжик", "сыроежк", "сморчок", "строчок", "дождевик",
    "шиитаке", "эринги", "эрinги", "портобелло", "портобелл",
    "трюфель",
]

NUTS_WORDS = [
    "орех", "орешк",
    "миндал", "миндальн",
    "фундук", "лещин",
    "кешью",
    "фисташк",
    "грецк",
    "кедров",
    "арахис",
    "пекан", "макадам", "макадамия",
    "бразильск",
    "каштан",
    "кокос",
]

FIBER_WORDS = [
    "отруби", "клетчатк",
    "фасол", "горох", "чечевиц", "нут", "бобы", "маш",
    "брокколи", "шпинат", "капуста", "морковь", "свекла",
    "геркулес", "овсян", "гречк", "булгур", "киноа",
    "коричневый рис", "бурый рис", "цельнозернов",
    "семена льна", "льнян", "чиа", "семечки тыкв",
    "кунжут",
]

KOSHER_FORBIDDEN = [
    "свин", "бекон", "ветчин", "окорок", "грудинк", "карбонад",
    "буженин", "сало", "шпик", "корейка", "балык",
    "заяц", "зайц", "кролик",
    "креветк", "кальмар", "миди", "осьминог", "краб",
    "устриц", "ракушк", "лангустин", "омар", "гребешк", "спрут",
    "морск.коктейл", "морской коктейл",
]

SODIUM_FORBIDDEN = [
    "соевый соус", "соус соев", "терияки",
    "солен", "солён", "маринован", "копчен", "копчён",
    "консерв", "сельдь", "селедк", "шпрот", "анчоус",
    "оливк", "каперс", "маслин", "соленья", "квашен",
    "бекон", "ветчин", "колбас", "сосиск", "сардельк",
    "чипс", "сухарик", "крекер", "бульон кубик", "бульонн",
    "аджик", "горчиц", "кетчуп", "майонез",
]
SALT_WORDS = ["соль", "соли", "солью"]

PALEO_FORBIDDEN_GRAINS = [
    "пшениц", "рожь", "ржи", "ячмен", "овсян", "овес", "овёс",
    "рис", "кукуруз", "гречк", "киноа", "пшен", "просо",
    "булгур", "кускус", "манк", "перловк",
    "макарон", "спагетти", "вермишел", "паста", "лапш",
    "хлеб", "батон", "булк", "багет", "лаваш", "пита", "чиабатт",
    "полба", "спельт", "фарина", "крахмал",
]
PALEO_FORBIDDEN_LEGUMES = [
    "фасол", "горох", "чечевиц", "нут", "соя", "боб",
    "маш", "тофу", "эдамаме", "мисо", "темпе", "натто",
]
PALEO_FORBIDDEN_SUGAR = [
    "сахар", "мед", "варень", "сироп", "сгущенк", "сгущён",
    "шоколад", "патока", "фруктоз", "декстроз", "глюкоз",
    "мальтоз", "ирис", "карамел", "нутелл",
]
PALEO_FORBIDDEN_PROCESSED = [
    "маргарин", "спред", "майонез",
    "консерв", "колбас", "сосиск", "сардельк",
]
PALEO_FORBIDDEN_POTATO = ["картоф", "картошк"]

HOLIDAY_MAP = {
    "new-year": ["новогодн", "новый год", "нового года", "под новый"],
    "christmas": ["рождеств", "рождествен", "сочельник"],
    "easter": ["пасхальн", "пасха", "пасх"],
    "birthday": ["день рожден", "днюх", "именин"],
    "valentines": ["валентин", "14 февраля"],
    "halloween": ["хэллоуин", "хеллоуин", "хэллоуинск"],
    "thanksgiving": ["день благодарени", "thanksgiving"],
    "party": ["вечеринк", "праздничн", "торжеств"],
    "picnic": ["пикник"],
}

SEASON_MAP = {
    "spring": ["весенн", "весна", "весны"],
    "summer": ["летн", "лето", "лета"],
    "autumn": ["осенн", "осень", "осени"],
    "winter": ["зимн", "зима", "зимы"],
}

MEAT_REGEX = [
    re.compile(r"\bпечен[ьи]\b"),
    re.compile(r"\bлегк[оаие]х?\b"),
]


# =============================================================================
#  КЛАССИФИКАЦИЯ
# =============================================================================

def _ing_text(r):
    return " | ".join(
        (i.get("namePart") or "").lower().replace("ё", "е")
        for i in r.get("ingredients", []) if isinstance(i, dict)
    )


def _clean_text_for_meat(text: str) -> str:
    t = text
    for p in SAFE_PHRASES:
        t = t.replace(p, " ")
    return t


def _clean_text_for_gluten(text: str) -> str:
    t = text
    for p in SAFE_FLOURS:
        t = t.replace(p, " ")
    return t


def _has(text, words):
    return any(w in text for w in words)


def _has_regex(text, regexes):
    return any(rx.search(text) for rx in regexes)


def _total_weight_g(recipe: dict) -> float:
    total = 0.0
    for i in recipe.get("ingredients", []) or []:
        if not isinstance(i, dict):
            continue
        w = float(i.get("weight") or 0)
        u = (i.get("unit") or "g").lower()
        if u == "kg":
            w *= 1000
        elif u == "pcs":
            w *= 100
        total += w
    return total


def _get_kbju(recipe: dict, key: str) -> float:
    v = recipe.get(key)
    if v is None:
        v = recipe.get("_" + key)
    try:
        return float(v or 0)
    except (TypeError, ValueError):
        return 0.0


def classify_diet(r) -> dict:
    base_text = (_ing_text(r) + " | " +
                 (r.get("name") or "").lower().replace("ё", "е"))

    meat_text = _clean_text_for_meat(base_text)
    meat_tags = set()
    has_meat = _has(meat_text, MEAT_WORDS)
    has_poultry = _has(meat_text, POULTRY_WORDS)
    has_fish = _has(meat_text, FISH_WORDS)
    has_seafood = _has(meat_text, SEAFOOD_WORDS)
    has_meat_regex = _has_regex(meat_text, MEAT_REGEX)

    if has_meat or has_meat_regex:
        meat_tags.add("meat")
    if has_poultry:
        meat_tags.add("poultry")
    if has_fish:
        meat_tags.add("fish")
    if has_seafood:
        meat_tags.add("seafood")

    is_meat = bool(meat_tags)
    is_vegetarian = not is_meat
    is_pescatarian = (has_fish or has_seafood) and not (
        has_meat or has_poultry or has_meat_regex
    )

    has_dairy = _has(meat_text, DAIRY_WORDS)
    has_eggs = _has(meat_text, EGGS_WORDS)
    has_honey = _has(meat_text, HONEY_WORDS)
    is_vegan = is_vegetarian and not (has_dairy or has_eggs or has_honey)
    is_dairy_free = not has_dairy

    has_soy = _has(base_text, SOY_WORDS)
    has_nuts = _has(base_text, NUTS_WORDS)
    is_soy_free = not has_soy
    is_nut_free = not has_nuts

    gluten_text = _clean_text_for_gluten(base_text)
    is_gluten_free = not _has(gluten_text, GLUTEN_WORDS)
    is_sugar_free = not _has(base_text, SUGAR_WORDS)

    has_mushrooms = _has(base_text, MUSHROOM_WORDS)
    fiber_hits = sum(1 for w in FIBER_WORDS if w in base_text)
    is_high_fiber = fiber_hits >= 2

    is_kosher = not _has(meat_text, KOSHER_FORBIDDEN)
    if is_kosher and (has_meat or has_poultry) and has_dairy:
        is_kosher = False

    has_sodium_ing = _has(base_text, SODIUM_FORBIDDEN)
    salt_count = sum(base_text.count(w) for w in SALT_WORDS)
    is_low_sodium = (not has_sodium_ing) and salt_count <= 1

    has_grains = _has(base_text, PALEO_FORBIDDEN_GRAINS)
    has_legumes = _has(base_text, PALEO_FORBIDDEN_LEGUMES)
    has_sugar = _has(base_text, PALEO_FORBIDDEN_SUGAR)
    has_processed = _has(base_text, PALEO_FORBIDDEN_PROCESSED)
    has_potato = _has(base_text, PALEO_FORBIDDEN_POTATO)
    is_paleo = (
        not has_grains
        and not has_legumes
        and not has_dairy
        and not has_sugar
        and not has_processed
        and not has_potato
    )

    weight = _total_weight_g(r)
    kcal_100 = protein_100 = fat_100 = carbs_100 = 0.0
    if weight > 0:
        kcal_100 = _get_kbju(r, "calories") * 100.0 / weight
        protein_100 = _get_kbju(r, "protein") * 100.0 / weight
        fat_100 = _get_kbju(r, "fat") * 100.0 / weight
        carbs_100 = _get_kbju(r, "carbs") * 100.0 / weight

    is_low_carb = 0 < carbs_100 <= 10
    is_low_fat = 0 < fat_100 <= 3
    is_low_calorie = 0 < kcal_100 <= 150

    is_healthy = (
        (0 < kcal_100 <= 300)
        or is_high_fiber
        or (is_low_carb and not is_meat)
    )
    if is_healthy and _has(base_text, ["маргарин", "спред", "пальмовое масло"]):
        is_healthy = False

    name_low = (r.get("name") or "").lower().replace("ё", "е")
    holiday_tags = set()
    for tag, words in HOLIDAY_MAP.items():
        if _has(name_low, words):
            holiday_tags.add(tag)
    if holiday_tags:
        holiday_tags.add("holiday")

    season_tags = set()
    for tag, words in SEASON_MAP.items():
        if _has(name_low, words):
            season_tags.add(tag)

    return {
        "is_meat": is_meat,
        "is_vegetarian": is_vegetarian,
        "is_vegan": is_vegan,
        "is_pescatarian": is_pescatarian,
        "is_dairy_free": is_dairy_free,
        "is_gluten_free": is_gluten_free,
        "is_sugar_free": is_sugar_free,
        "is_soy_free": is_soy_free,
        "is_nut_free": is_nut_free,
        "is_kosher": is_kosher,
        "is_low_carb": is_low_carb,
        "is_low_fat": is_low_fat,
        "is_low_sodium": is_low_sodium,
        "is_high_fiber": is_high_fiber,
        "is_low_calorie": is_low_calorie,
        "is_paleo": is_paleo,
        "is_healthy": is_healthy,
        "has_mushrooms": has_mushrooms,
        "has_nuts": has_nuts,
        "meat_tags": meat_tags,
        "holiday_tags": holiday_tags,
        "season_tags": season_tags,
        "kcal_100": kcal_100,
        "carbs_100": carbs_100,
        "fat_100": fat_100,
    }


def is_diet_recipe(r) -> bool:
    c = classify_diet(r)
    return c["is_vegetarian"]


def assign_tags(recipe: dict):
    tags = slugs_to_tags(recipe.get("siteCategories"))
    c = classify_diet(recipe)

    if c["is_meat"]:
        tags |= c["meat_tags"]
    else:
        tags -= {"meat", "poultry", "fish", "seafood"}

    if c["is_vegetarian"]:
        tags.add("vegetarian")
    if c["is_vegan"]:
        tags.add("vegan")
    if c["is_pescatarian"]:
        tags.add("pescatarian")
    if c["is_dairy_free"]:
        tags.add("dairy-free")
    if c["is_gluten_free"]:
        tags.add("gluten-free")
    if c["is_sugar_free"]:
        tags.add("sugar-free")
    if c["is_soy_free"]:
        tags.add("soy-free")
    if c["is_nut_free"]:
        tags.add("nut-free")
    if c["is_kosher"]:
        tags.add("kosher")
    if c["is_low_carb"]:
        tags.add("low-carb")
    if c["is_low_fat"]:
        tags.add("low-fat")
    if c["is_low_sodium"]:
        tags.add("low-sodium")
    if c["is_high_fiber"]:
        tags.add("high-fiber")
    if c["is_low_calorie"]:
        tags.add("low-calorie")
    if c["is_paleo"]:
        tags.add("paleo")
    if c["is_healthy"]:
        tags.add("healthy")

    if c["has_mushrooms"]:
        tags.add("mushrooms")
    if c["has_nuts"]:
        tags.add("nuts")

    tags |= c["holiday_tags"]
    tags |= c["season_tags"]

    if (recipe.get("cookingTimeMin") or 0) <= 30:
        tags.add("quick")

    recipe["tags"] = sorted(tags)
    return recipe


# =============================================================================
#  СБОР URL
# =============================================================================

def collect_urls_from_sitemaps(headers=HEADERS) -> set:
    print(f"🔍 Загрузка sitemap-index: {SITEMAP_INDEX}")
    try:
        r = requests.get(SITEMAP_INDEX, headers=headers, timeout=REQUEST_TIMEOUT)
        r.raise_for_status()
    except Exception as e:
        print(f"[!] Не удалось загрузить sitemap-index: {e}")
        return set()

    try:
        root = ET.fromstring(r.content)
    except ET.ParseError as e:
        print(f"[!] Битый XML: {e}")
        return set()

    nested = [loc.text for loc in root.findall(".//sm:loc", SITEMAP_NS) if loc.text]
    targets = [u for u in nested if any(p in u for p in SITEMAP_CONTENT_PREFIXES)]
    print(f"📋 Вложенных sitemap: {len(nested)}, релевантных: {len(targets)}")

    all_urls = set()
    for i, sm_url in enumerate(targets, 1):
        try:
            rr = requests.get(sm_url, headers=headers, timeout=30)
            rr.raise_for_status()
            sm_root = ET.fromstring(rr.content)
            before = len(all_urls)
            for loc in sm_root.findall(".//sm:loc", SITEMAP_NS):
                url = (loc.text or "").strip()
                if "/cooking/" in url:
                    all_urls.add(url.split("?")[0].rstrip("/"))
            print(f"   [{i}/{len(targets)}] {sm_url.split('/')[-1]}: "
                  f"+{len(all_urls) - before} (всего {len(all_urls)})", flush=True)
        except Exception as e:
            print(f"   [!] {sm_url}: {e}")

    print(f"\n✅ Всего URL на сайте: {len(all_urls)}")
    return all_urls


# =============================================================================
#  ПАРСЕР
# =============================================================================

class RecipeParser:
    def __init__(self):
        self._local = threading.local()

    @property
    def session(self):
        s = getattr(self._local, "session", None)
        if s is None:
            s = requests.Session()
            s.headers.update(HEADERS)
            self._local.session = s
        return s

    def extract_site_categories(self, soup) -> list:
        for sel in BREADCRUMB_CONTAINERS:
            container = soup.select_one(sel)
            if not container:
                continue
            links = container.select('a[href*="/catalog/"]')
            if not links:
                continue
            seen, ordered = set(), []
            for a in links:
                m = re.search(r"/catalog/([a-z0-9\-]+)", a.get("href") or "")
                if not m:
                    continue
                slug = m.group(1)
                if slug in SKIP_SLUGS or slug in seen:
                    continue
                seen.add(slug)
                ordered.append(slug)
            if ordered:
                return ordered
        return []

    def extract_servings(self, soup, cook_data_serves=None) -> int:
        if cook_data_serves:
            try:
                n = int(cook_data_serves)
                if 1 <= n <= 100:
                    return n
            except (TypeError, ValueError):
                pass
        for meta in soup.select(
            'meta[itemprop="recipeYield"], meta[property="og:recipe:yield"]'):
            content = (meta.get("content") or "").strip()
            m = re.search(r"\d+", content)
            if m:
                n = int(m.group(0))
                if 1 <= n <= 100:
                    return n
        page_text = soup.get_text(" ", strip=True)
        for pat in (
            r"(?:на|выход[:\s]+)\s*(\d+)\s*порци",
            r"(\d+)\s*порци",
            r"порци(?:й|и)[:\s]+(\d+)",
        ):
            m = re.search(pat, page_text, re.I)
            if m:
                n = int(m.group(1))
                if 1 <= n <= 100:
                    return n
        return 1

    def extract_cooking_time(self, soup) -> int:
        text = soup.get_text(" ", strip=True)
        m = re.search(
            r"Общее время приготовления[:\s]*"
            r"(?:(\d+)\s*(?:ч|час[аов]*)\s*)?"
            r"(?:(\d+)\s*(?:мин|минут[ы]?))?",
            text, re.I)
        if m and (m.group(1) or m.group(2)):
            h = int(m.group(1)) if m.group(1) else 0
            mn = int(m.group(2)) if m.group(2) else 0
            if h * 60 + mn > 0:
                return h * 60 + mn
        tm = re.search(
            r"Общее время приготовления:\s*(\d+)\s*(ч|час|мин|минут)",
            text, re.I)
        if not tm:
            tm = re.search(
                r"(?:Общее время|Приготовление)[^\d]*(\d+)\s*"
                r"(ч|час|мин|минут)", text, re.I)
        if tm:
            val = int(tm.group(1))
            return val * 60 if tm.group(2) in ("ч", "час") else val
        return 30

    # -------------------------------------------------------------------------
    #  КАРТИНКА БЕЗ ВОДЯНОГО ЗНАКА
    # -------------------------------------------------------------------------
    def extract_image_url(self, soup) -> str:
        """
        Ищет картинку рецепта БЕЗ обложки-водяного.

        На 1000.menu две og:image:
          • ..._max.JPG          — чистое фото автора
          • ..._color_fac40...   — обложка с текстом сайта

        Приоритет:
          1) og:image без "_color_"  → оригинал автора
          2) img[itemprop=image]     → тот же оригинал, чистим /res/N/
          3) og:image с "_color_"    → фолбэк (обложка с текстом)
        """
        # 1) og:image без _color_
        for el in soup.select('meta[property="og:image"], meta[name="og:image"]'):
            u = (el.get("content") or "").strip()
            if not u.startswith("http"):
                continue
            if "_color_" in u:
                continue
            return u

        # 2) img[itemprop=image] — чистим /res/N/
        for img in soup.select('img[itemprop="image"]'):
            u = (img.get("src") or img.get("data-src") or "").strip()
            if u.startswith("//"):
                u = "https:" + u
            if not u.startswith("http"):
                continue
            u = re.sub(r"/res/\d+/", "/", u)
            return u

        # 3) og:image с _color_ — фолбэк
        for el in soup.select('meta[property="og:image"], meta[name="og:image"]'):
            u = (el.get("content") or "").strip()
            if u.startswith("http"):
                return u

        return ""

    def extract_ingredients_from_js(self, soup):
        for script in soup.find_all("script"):
            s = script.string or ""
            if "cook_ing_data" not in s:
                continue
            m = re.search(
                r"var\s+cook_ing_data\s*=\s*(\{.*?\})\s*;\s*var\s+nutrition_data",
                s, re.S)
            if not m:
                m = re.search(r"var\s+cook_ing_data\s*=\s*(\{.*\})\s*;", s, re.S)
            if not m:
                continue
            try:
                data = json.loads(m.group(1))
            except Exception:
                continue
            measures = {mm.get("id"): (mm.get("short_name") or "")
                        for mm in data.get("measures", [])}
            out = []
            for ing in data.get("ingredients", []):
                name = (ing.get("value") or "").strip()
                if not name:
                    continue
                qty = float(ing.get("quantity") or 0)
                short = (measures.get(ing.get("measure_id"), "") or "").strip().lower()
                if short == "по вкусу" or ing.get("measure_id") == 14:
                    out.append({"namePart": name, "weight": 0.0, "unit": "to_taste"})
                    continue
                unit = UNIT_MAP.get(short.replace(" ", ""), short)
                out.append({"namePart": name, "weight": round(qty, 2), "unit": unit})
            if out:
                return out, data.get("serves")
        return None, None

    def extract_ingredients_from_meta(self, soup):
        out = []
        for meta in soup.select('meta[itemprop="recipeIngredient"]'):
            line = (meta.get("content") or "").strip()
            if not line:
                continue
            p = self.parse_ingredient_line(line)
            if p and len(p["namePart"]) > 1:
                out.append(p)
        return out if out else None

    def extract_ingredients_from_dom(self, soup):
        def _num(txt):
            if not txt:
                return None
            mm = re.search(r"\d+(?:[.,]\d+)?", txt)
            return float(mm.group(0).replace(",", ".")) if mm else None

        out = []
        for row in soup.select("#recept-list .ingredient"):
            name_el = row.select_one("a.name, .name")
            name = name_el.get_text(" ", strip=True) if name_el else ""
            if not name:
                continue
            qty_el = row.select_one("span.squant.value, .squant")
            qty = _num(qty_el.get_text() if qty_el else None) or 0.0
            unit = ""
            sel = row.select_one("select.recalc_s_num, select")
            if sel:
                opt = sel.select_one("option[selected]")
                if opt:
                    unit = UNIT_MAP.get(
                        opt.get_text(" ", strip=True).lower().replace(" ", ""), "")
            type_el = row.select_one("span.type")
            if type_el and "по вкусу" in type_el.get_text().lower():
                unit, qty = "to_taste", 0.0
            out.append({"namePart": name, "weight": round(qty, 2), "unit": unit})
        return out if out else None

    def parse_ingredient_line(self, text):
        text = re.sub(r"\s+", " ", text).strip()
        text = re.sub(r"Калькулятор замены.*$", "", text, flags=re.I).strip()
        if not text:
            return None
        m = re.match(
            r"^(?P<name>.+?)\s*-\s*(?P<qty>\d+(?:[.,]\d+)?)?\s*"
            r"(?P<unit>гр|г|кг|мл|л|шт\.?|стак\.?|чайн\.л\.?|стол\.л\.?|"
            r"десерт\.л\.?|по вкусу)?\s*$", text, re.I)
        if not m:
            m = re.match(
                r"^(?P<name>.+?)\s*(?P<qty>\d+(?:[.,]\d+)?)\s*"
                r"(?P<unit>гр|г|кг|мл|л|шт\.?|стак\.?|чайн\.л\.?|"
                r"стол\.л\.?|десерт\.л\.?)?\s*$", text, re.I)
        if not m:
            return None
        name = m.group("name").strip()
        qty = float(m.group("qty").replace(",", ".")) if m.group("qty") else 0.0
        unit_raw = (m.group("unit") or "").strip().lower()
        if unit_raw == "по вкусу":
            return {"namePart": name, "weight": 0.0, "unit": "to_taste"}
        unit = UNIT_MAP.get(unit_raw.replace(" ", ""), "")
        if not unit and unit_raw:
            unit = unit_raw
        return {"namePart": name, "weight": round(qty, 2), "unit": unit}

    def extract_steps(self, soup) -> list:
        for sel in STEP_CONTAINERS:
            containers = soup.select(sel)
            if not containers:
                continue
            collected = []
            for container in containers:
                for li in container.select("li"):
                    if "as-ad-step" in (li.get("class") or []):
                        continue
                    inner = li.select_one(
                        "div.instruction, .instruction, .step-text, .text")
                    text = (inner.get_text(" ", strip=True)
                            if inner else li.get_text(" ", strip=True))
                    if text and len(text) > 20:
                        collected.append(text)
                if not collected:
                    for div in container.select(
                        "div.instruction, div.step, div.step-text, div.text, p"):
                        text = div.get_text(" ", strip=True)
                        if text and len(text) > 20:
                            collected.append(text)
            if collected:
                seen, unique = set(), []
                for s in collected:
                    key = s[:100]
                    if key in seen:
                        continue
                    seen.add(key)
                    unique.append(s)
                return unique[:20]
        return []

    def parse_single_recipe(self, url):
        try:
            time.sleep(random.uniform(*RECIPE_DELAY))
            r = self.session.get(url, timeout=REQUEST_TIMEOUT)
            if r.status_code != 200:
                return None
            soup = BeautifulSoup(r.text, "html.parser")

            h1 = soup.find("h1")
            if not h1:
                return None
            title = h1.get_text(strip=True)
            if len(title) < 3:
                return None

            desc_el = soup.select_one(".description-text, .description")
            description = desc_el.get_text(" ", strip=True) if desc_el else ""

            cooking_time = self.extract_cooking_time(soup)

            calories = protein = fat = carbs = 0
            kcal_el = soup.select_one('#nutr_kcal, span[itemprop="calories"]')
            if kcal_el:
                mm = re.search(r"\d+", kcal_el.get_text())
                calories = int(mm.group(0)) if mm else 0
            p_el = soup.select_one("#nutr_p")
            f_el = soup.select_one("#nutr_f")
            c_el = soup.select_one("#nutr_c")
            if p_el: protein = float(p_el.get_text() or 0)
            if f_el: fat = float(f_el.get_text() or 0)
            if c_el: carbs = float(c_el.get_text() or 0)

            ingredients, serves_js = self.extract_ingredients_from_js(soup)
            if not ingredients:
                ingredients = self.extract_ingredients_from_meta(soup)
            if not ingredients:
                ingredients = self.extract_ingredients_from_dom(soup)
            ingredients = ingredients or []

            if not ingredients:
                return None

            servings = self.extract_servings(soup, serves_js)
            steps = self.extract_steps(soup)
            image_url = self.extract_image_url(soup)

            difficulty = (
                "Легкая" if cooking_time < 30
                else ("Сложная"
                      if cooking_time > 90 or len(steps) > 8
                      else "Средняя")
            )

            total_w = 0.0
            for ing in ingredients:
                w = float(ing.get("weight") or 0)
                u = (ing.get("unit") or "g").lower()
                if u == "kg":
                    w *= 1000
                elif u == "pcs":
                    w *= 100
                total_w += w
            kcal_100 = (calories * 100.0 / total_w) if total_w > 0 else 0
            if 0 < kcal_100 <= 200:
                goal = "Похудение"
            elif kcal_100 >= 400:
                goal = "Набор массы"
            else:
                goal = "Поддержание"

            site_categories = self.extract_site_categories(soup)

            return {
                "name": title,
                "imageUrl": image_url,
                "cookingTimeMin": cooking_time,
                "difficulty": difficulty,
                "goalTag": goal,
                "servings": servings,
                "tags": [],
                "siteCategories": site_categories,
                "description": description,
                "steps": steps[:15],
                "ingredients": ingredients,
                "calories": calories,
                "protein": protein,
                "fat": fat,
                "carbs": carbs,
                "_url": url,
            }
        except Exception:
            return None


# =============================================================================
#  ОРКЕСТРАТОР
# =============================================================================

class Scraper:
    def __init__(self, target_regular=TARGET_REGULAR, target_diet=TARGET_DIET):
        self.target_regular = target_regular
        self.target_diet = target_diet

        self.recipes = []
        self.downloaded_urls = set()
        self._seen_names = set()
        self.parser = RecipeParser()
        self._lock = threading.Lock()
        self._save_lock = threading.Lock()
        self._load_existing()

    def _load_existing(self):
        if os.path.exists(OUTPUT_FILE):
            try:
                with open(OUTPUT_FILE, "r", encoding="utf-8") as f:
                    self.recipes = json.load(f)
                print(f"📂 Загружено существующих рецептов: {len(self.recipes)}")
                self._seen_names = set(
                    r.get("name") for r in self.recipes if r.get("name")
                )
            except Exception as e:
                print(f"[!] Не удалось прочитать {OUTPUT_FILE}: {e}")
                self.recipes = []

        if os.path.exists(TEMP_FILE):
            try:
                with open(TEMP_FILE, "r", encoding="utf-8") as f:
                    temp = json.load(f)
                for r in temp:
                    if "_url" in r:
                        self.downloaded_urls.add(r["_url"])
                print(f"📂 Уже скачано URL: {len(self.downloaded_urls)}")
            except Exception:
                pass

    def _counts(self):
        regular = diet = 0
        for r in self.recipes:
            if is_diet_recipe(r):
                diet += 1
            else:
                regular += 1
        return regular, diet

    def _atomic_write(self, path, data):
        tmp = path + ".tmp"
        with open(tmp, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
        os.replace(tmp, path)

    def save_progress(self, final=False):
        with self._save_lock:
            temp_data = [{"_url": r.get("_url", "")}
                         for r in self.recipes if "_url" in r]
            self._atomic_write(TEMP_FILE, temp_data)
            clean = [{k: v for k, v in r.items() if not k.startswith("_")}
                     for r in self.recipes]
            self._atomic_write(OUTPUT_FILE, clean)
            if final:
                print(f"\n🎉 Финальное сохранение: {len(clean)} рецептов → {OUTPUT_FILE}")
            else:
                print(f"   💾 Сохранено: {len(clean)} рецептов")

    def _parse_worker(self, url):
        recipe = self.parser.parse_single_recipe(url)
        if not recipe:
            return None

        with self._lock:
            if recipe["name"] in self._seen_names:
                return None

        assign_tags(recipe)

        if DOWNLOAD_IMAGES:
            src_url = recipe.get("imageUrl", "")
            if src_url.startswith("http"):
                local_path = download_recipe_image(
                    self.parser.session, src_url, recipe["name"]
                )
                if local_path:
                    recipe["imageUrl"] = local_path

        with self._lock:
            if recipe["name"] in self._seen_names:
                return None

            r_count, d_count = self._counts()
            is_diet = is_diet_recipe(recipe)

            if is_diet and d_count >= self.target_diet:
                return None
            if not is_diet and r_count >= self.target_regular:
                return None

            self.recipes.append(recipe)
            self._seen_names.add(recipe["name"])
            self.downloaded_urls.add(url)

            r_count, d_count = self._counts()

        marker = "🥗" if is_diet else "🍽️"
        img_mark = "📷" if recipe.get("imageUrl", "").startswith("images/") else "  "
        print(f"   {marker}{img_mark} [reg={r_count}/{self.target_regular} "
              f"diet={d_count}/{self.target_diet}] "
              f"{recipe['name'][:45]}", flush=True)

        if (r_count + d_count) % SAVE_EVERY == 0:
            self.save_progress()
        return recipe

    def _done(self):
        r, d = self._counts()
        return r >= self.target_regular and d >= self.target_diet

    def _get_urls(self):
        if os.path.exists(URLS_CACHE):
            try:
                with open(URLS_CACHE, "r", encoding="utf-8") as f:
                    cached = set(json.load(f))
                if cached:
                    print(f"📂 Используем кэш URL: {len(cached)}")
                    return cached
            except Exception:
                pass
        urls = collect_urls_from_sitemaps(HEADERS)
        if urls:
            try:
                with open(URLS_CACHE, "w", encoding="utf-8") as f:
                    json.dump(sorted(urls), f, ensure_ascii=False, indent=0)
                print(f"💾 Кэш URL сохранён: {URLS_CACHE}")
            except Exception as e:
                print(f"[!] Не удалось сохранить кэш URL: {e}")
        return urls

    def run(self, fresh=False, max_urls=None):
        t0 = time.time()

        if fresh:
            print("🧹 FRESH-режим: сбрасываем накопленные данные")
            self.recipes = []
            self.downloaded_urls = set()
            self._seen_names = set()
            for p in (OUTPUT_FILE, TEMP_FILE):
                if os.path.exists(p):
                    try:
                        os.remove(p)
                    except OSError:
                        pass

        r_count, d_count = self._counts()
        print(f"🚀 Цель: {self.target_regular} обычных + {self.target_diet} диетических")
        print(f"📊 Уже есть: обычных {r_count}, диетических {d_count}")
        if DOWNLOAD_IMAGES:
            print(f"📷 Картинки: скачиваются в {IMAGES_DIR} (WebP 640×640 q65)")
        else:
            print("📷 Картинки: НЕ скачиваются (только URL)")

        all_urls = self._get_urls()
        print(f"\n📋 Всего ссылок найдено: {len(all_urls)}")

        pending = [u for u in all_urls if u not in self.downloaded_urls]
        if max_urls:
            pending = pending[:max_urls]
        print(f"📋 Новых для парсинга: {len(pending)}\n")

        if self._done():
            print("✅ Обе цели уже достигнуты.")
            self.show_stats()
            return

        print(f"⚙️  Парсинг в {RECIPE_WORKERS} потоков...")
        with ThreadPoolExecutor(max_workers=RECIPE_WORKERS) as ex:
            futures = [ex.submit(self._parse_worker, url) for url in pending]
            try:
                for _ in as_completed(futures):
                    if self._done():
                        for f in futures:
                            f.cancel()
                        break
            except KeyboardInterrupt:
                print("\n[!] Прервано, сохраняем прогресс...")
                for f in futures:
                    f.cancel()

        self.save_progress(final=True)
        print(f"\n⏱  Общее время: {time.time() - t0:.0f}с")
        self.show_stats()

    def show_stats(self):
        from collections import Counter
        print("\n" + "=" * 60)
        r_count, d_count = self._counts()

        print("📊 СТАТИСТИКА:")
        print(f"   Всего рецептов:    {len(self.recipes)}")
        print(f"   🍽️  Обычных:       {r_count}")
        print(f"   🥗 Диетических:    {d_count}")
        print(f"   С ингредиентами:   {sum(1 for r in self.recipes if r.get('ingredients'))}")
        print(f"   С шагами:          {sum(1 for r in self.recipes if r.get('steps'))}")
        print(f"   С imageUrl:        {sum(1 for r in self.recipes if r.get('imageUrl'))}")
        print(f"   📷 Локальных img:  {sum(1 for r in self.recipes if (r.get('imageUrl') or '').startswith('images/'))}")
        print(f"   С calories:        {sum(1 for r in self.recipes if r.get('calories'))}")
        print(f"   С порциями > 1:    {sum(1 for r in self.recipes if (r.get('servings') or 1) > 1)}")
        print(f"   goalTag != Обычное: {sum(1 for r in self.recipes if r.get('goalTag') != 'Обычное')}")

        def count_tag(tag):
            return sum(1 for r in self.recipes if tag in (r.get("tags") or []))

        print(f"\n   === 🌿 Диета ===")
        print(f"   🌱 Вегетарианских:   {count_tag('vegetarian')}")
        print(f"   🌿 Веганских:        {count_tag('vegan')}")
        print(f"   🐟 Пескетарианских:  {count_tag('pescatarian')}")
        print(f"   🚫🌾 Без глютена:    {count_tag('gluten-free')}")
        print(f"   🚫🥛 Без лактозы:    {count_tag('dairy-free')}")
        print(f"   🚫🫘 Без сои:        {count_tag('soy-free')}")
        print(f"   🚫🥜 Без орехов:     {count_tag('nut-free')}")
        print(f"   ✡️  Кошерных:         {count_tag('kosher')}")
        print(f"   📉 Низкожирных:      {count_tag('low-fat')}")
        print(f"   📉 Низкокалорийных:  {count_tag('low-calorie')}")
        print(f"   📉 Низкоуглеводных:  {count_tag('low-carb')}")
        print(f"   📉 Низкосолевых:     {count_tag('low-sodium')}")
        print(f"   🍬 Без сахара:       {count_tag('sugar-free')}")
        print(f"   🌾 Высококлетчатки:  {count_tag('high-fiber')}")
        print(f"   🦴 Палео:            {count_tag('paleo')}")
        print(f"   💚 Полезных:         {count_tag('healthy')}")

        print(f"\n   === 🥩 Мясные ===")
        print(f"   🥩 С мясом:          {count_tag('meat')}")
        print(f"   🍗 С птицей:         {count_tag('poultry')}")
        print(f"   🐟 С рыбой:          {count_tag('fish')}")
        print(f"   🦐 С морепродуктами: {count_tag('seafood')}")

        print(f"\n   === 🎉 Праздничные ===")
        print(f"   🎄 Праздничных:      {count_tag('holiday')}")
        print(f"   🎊 Новогодних:       {count_tag('new-year')}")
        print(f"   🎂 На день рождения: {count_tag('birthday')}")

        counter = Counter()
        for r in self.recipes:
            for t in r.get("tags") or []:
                counter[t] += 1
        if counter:
            print("\n   Топ-25 тегов:")
            for t, n in counter.most_common(25):
                print(f"      {t:15} {n}")

        units = Counter()
        for r in self.recipes:
            for i in r.get("ingredients", []):
                units[i.get("unit", "") or "(пусто)"] += 1
        if units:
            print("\n   Единицы измерения:")
            for u, n in units.most_common(12):
                print(f"      {u:12} {n}")

        if DOWNLOAD_IMAGES and os.path.isdir(IMAGES_DIR):
            total_size = 0
            count = 0
            for root, _, files in os.walk(IMAGES_DIR):
                for f in files:
                    count += 1
                    total_size += os.path.getsize(os.path.join(root, f))
            if count:
                print(f"\n   📷 Картинок в {IMAGES_DIR}: {count}")
                print(f"      Размер: {total_size / 1024 / 1024:.1f} МБ")

        print("=" * 60)


# =============================================================================
#  ЗАПУСК
# =============================================================================

if __name__ == "__main__":
    import argparse
    p = argparse.ArgumentParser()
    p.add_argument("--regular", type=int, default=TARGET_REGULAR)
    p.add_argument("--diet", type=int, default=TARGET_DIET)
    p.add_argument("--fresh", action="store_true")
    p.add_argument("--max-urls", type=int, default=None)
    p.add_argument("--no-images", action="store_true",
                   help="Не скачивать картинки (только URL в imageUrl)")
    args = p.parse_args()

    if args.no_images:
        DOWNLOAD_IMAGES = False

    Scraper(target_regular=args.regular, target_diet=args.diet).run(
        fresh=args.fresh, max_urls=args.max_urls,
    )