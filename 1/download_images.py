#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Скачивание и МАКСИМАЛЬНОЕ сжатие изображений для рецептов.

Особенности сжатия:
  - Формат WebP (по умолчанию) — до 35% меньше JPEG при том же качестве
  - Уменьшенные размеры (800x800, опционально 640x640 в ultra-режиме)
  - Progressive JPEG + optimize + удаление метаданных (EXIF/ICC/comment)
  - Автоподбор качества, если файл превышает TARGET_MAX_BYTES
  - Отдельный проход по уже существующим картинкам (--compress-existing)
"""

import asyncio
import aiohttp
import json
import os
import re
import random
import hashlib
import logging
import argparse
import io
from typing import Optional, List

import requests
from bs4 import BeautifulSoup
from ddgs import DDGS
from tqdm import tqdm
from transliterate import translit
from PIL import Image

# ---------- Подавление шумных логов ----------
logging.getLogger("ddgs").setLevel(logging.ERROR)

# ---------- НАСТРОЙКИ ----------
DEFAULT_JSON_PATH = "app/src/main/assets/cookbook.json"
DEFAULT_IMAGES_DIR = "app/src/main/assets/images"
LOG_FILE = "image_fetcher.log"

MAX_CONCURRENT = 10
SAVE_EVERY = 20
MIN_IMAGE_SIZE = 2048
MIN_IMAGE_DIMENSION = 50

# --- Максимальное сжатие ---
# Формат вывода: webp | jpeg | png. webp даёт лучший результат.
OUTPUT_FORMAT = "webp"
# Дефолтные размеры — уменьшены для мобильного экрана
DEFAULT_MAX_WIDTH = 800
DEFAULT_MAX_HEIGHT = 800
# Дефолтное качество — 72 для WebP/JPEG хватает с запасом
DEFAULT_QUALITY = 72
# Целевой максимум в байтах — если файл больше, качество будет снижено
TARGET_MAX_BYTES = 60 * 1024  # 60 КБ
# Минимальное качество, ниже которого не опускаемся
MIN_QUALITY = 45
# Шаг снижения качества
QUALITY_STEP = 7

USER_AGENTS = [
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36",
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Safari/605.1.15",
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/119.0.0.0 Safari/537.36",
]

# ---------- Логирование ----------
logging.basicConfig(
    level=logging.INFO,
    format='%(asctime)s - %(levelname)s - %(message)s',
    handlers=[logging.StreamHandler()]
)
logger = logging.getLogger(__name__)
file_handler = logging.FileHandler(LOG_FILE, encoding='utf-8')
file_handler.setLevel(logging.INFO)
logger.addHandler(file_handler)


# =============================================================================
#  СЖАТИЕ ИЗОБРАЖЕНИЙ — МАКСИМАЛЬНОЕ
# =============================================================================

def _open_and_prepare(filepath: str) -> Optional[Image.Image]:
    """Открывает картинку и приводит к RGB. Возвращает None при ошибке."""
    try:
        img = Image.open(filepath)
    except Exception as e:
        logger.error(f"Не открыть {filepath}: {e}")
        return None

    # Всегда превращаем в RGB (убирает alpha, palette, CMYK, grayscale).
    if img.mode in ("RGBA", "LA", "P"):
        # Прозрачность -> белый фон
        background = Image.new("RGB", img.size, (255, 255, 255))
        if img.mode == "P":
            img = img.convert("RGBA")
        # У PNG/WebP с alpha — вырезаем маску
        if img.mode == "RGBA":
            background.paste(img, mask=img.split()[-1])
        else:
            background.paste(img)
        img = background
    elif img.mode != "RGB":
        img = img.convert("RGB")

    return img


def _resize_to_fit(img: Image.Image, max_w: int, max_h: int) -> Image.Image:
    """Пропорциональный ресайз, если сторона больше лимита."""
    w, h = img.size
    if w <= max_w and h <= max_h:
        return img
    ratio = min(max_w / w, max_h / h)
    new_size = (max(1, int(w * ratio)), max(1, int(h * ratio)))
    return img.resize(new_size, Image.LANCZOS)


def _save_webp(img: Image.Image, filepath: str, quality: int) -> bool:
    try:
        img.save(
            filepath, "WEBP",
            quality=quality,
            method=6,          # 0-6, 6 = максимальное сжатие (медленнее)
            optimize=True,
            lossless=False,
        )
        return True
    except Exception as e:
        logger.error(f"WEBP save failed {filepath}: {e}")
        return False


def _save_jpeg(img: Image.Image, filepath: str, quality: int) -> bool:
    try:
        img.save(
            filepath, "JPEG",
            quality=quality,
            optimize=True,
            progressive=True,
            subsampling=2,       # 4:2:0 — сильнее жмёт
            exif=b"",            # выкидываем метаданные
            icc_profile=None,
            comment=b"",
        )
        return True
    except Exception as e:
        logger.error(f"JPEG save failed {filepath}: {e}")
        return False


def _save_png(img: Image.Image, filepath: str, quality: int) -> bool:
    """
    PNG без потерь огромный; для «максимального сжатия» переводим в палитру
    256 цветов (сильно уменьшает размер, потеря незаметна для фото-контента).
    """
    try:
        pal = img.convert("P", palette=Image.ADAPTIVE, colors=256)
        pal.save(filepath, "PNG", optimize=True, compress_level=9)
        return True
    except Exception as e:
        logger.error(f"PNG save failed {filepath}: {e}")
        return False


def compress_image(
    filepath: str,
    max_width: int = DEFAULT_MAX_WIDTH,
    max_height: int = DEFAULT_MAX_HEIGHT,
    quality: int = DEFAULT_QUALITY,
    output_format: str = OUTPUT_FORMAT,
    target_max_bytes: int = TARGET_MAX_BYTES,
) -> Optional[str]:
    """
    Максимально сжимает картинку. Возвращает итоговый путь
    (может отличаться от исходного: .jpg -> .webp).
    """
    img = _open_and_prepare(filepath)
    if img is None:
        return None

    img = _resize_to_fit(img, max_width, max_height)

    base, _ = os.path.splitext(filepath)
    fmt = output_format.lower()

    # Имя выходного файла с правильным расширением
    if fmt == "webp":
        out_path = base + ".webp"
        save_fn = _save_webp
    elif fmt == "jpeg":
        out_path = base + ".jpg"
        save_fn = _save_jpeg
    elif fmt == "png":
        out_path = base + ".png"
        save_fn = _save_png
    else:
        out_path = base + ".jpg"
        save_fn = _save_jpeg

    # Первый проход
    q = quality
    if not save_fn(img, out_path, q):
        return None

    # Итеративно снижаем качество, если файл всё ещё слишком большой
    while os.path.getsize(out_path) > target_max_bytes and q > MIN_QUALITY:
        q = max(MIN_QUALITY, q - QUALITY_STEP)
        if not save_fn(img, out_path, q):
            return None

    # Если после всех попыток всё ещё велик — уменьшаем размеры на 20% и повторяем
    attempts = 0
    while (os.path.getsize(out_path) > target_max_bytes
           and attempts < 3):
        w, h = img.size
        img = img.resize((int(w * 0.8), int(h * 0.8)), Image.LANCZOS)
        save_fn(img, out_path, max(MIN_QUALITY, q - 3))
        attempts += 1

    # Если исходник не совпадает с итоговым путём — удаляем старый
    if os.path.abspath(filepath) != os.path.abspath(out_path):
        try:
            os.remove(filepath)
        except OSError:
            pass

    return out_path


def compress_existing_images(
    images_dir: str,
    max_width: int,
    max_height: int,
    quality: int,
    output_format: str,
):
    """Сжатие всех существующих картинок в папке (без скачивания)."""
    if not os.path.exists(images_dir):
        logger.warning(f"Папка {images_dir} не найдена")
        return

    image_extensions = (".jpg", ".jpeg", ".png", ".gif", ".webp")
    files = []
    for root, _, filenames in os.walk(images_dir):
        for f in filenames:
            if f.lower().endswith(image_extensions):
                files.append(os.path.join(root, f))

    if not files:
        logger.info("Нет изображений для сжатия")
        return

    logger.info(f"Найдено изображений для сжатия: {len(files)}")
    saved = 0
    for filepath in tqdm(files, desc="Сжатие существующих"):
        before = os.path.getsize(filepath)
        result = compress_image(filepath, max_width, max_height,
                                quality, output_format)
        if result:
            after = os.path.getsize(result)
            saved += max(0, before - after)
    logger.info(f"Экономия: {saved / 1024 / 1024:.2f} МБ")


# =============================================================================
#  ВСПОМОГАТЕЛЬНЫЕ ФУНКЦИИ
# =============================================================================

def safe_filename(name: str, max_len: int = 30) -> str:
    latin = translit(name, "ru", reversed=True)
    clean = re.sub(r"[^a-zA-Z0-9-]", "", latin).strip("-")
    if not clean:
        clean = "recipe"
    if len(clean) > max_len:
        clean = clean[:max_len]
    h = hashlib.md5(name.encode("utf-8")).hexdigest()[:6]
    return f"{clean}_{h}"


def get_ext_from_url(url: str) -> str:
    ext = url.split(".")[-1].split("?")[0].lower()
    return ext if ext in ("jpg", "jpeg", "png", "gif", "webp") else "jpg"


async def download_image_async(
    session: aiohttp.ClientSession,
    url: str,
    filepath: str,
    max_width: int,
    max_height: int,
    quality: int,
    output_format: str,
) -> Optional[str]:
    """
    Качает картинку во временный файл, валидирует и сжимает.
    Возвращает путь к итоговому файлу или None.
    """
    headers = {"User-Agent": random.choice(USER_AGENTS)}
    try:
        async with session.get(url, headers=headers, timeout=30) as resp:
            if resp.status != 200:
                return None
            content_type = resp.headers.get("Content-Type", "").lower()
            if not content_type.startswith("image/"):
                return None

            temp_path = filepath + ".tmp"
            with open(temp_path, "wb") as f:
                while True:
                    chunk = await resp.content.read(8192)
                    if not chunk:
                        break
                    f.write(chunk)

            if os.path.getsize(temp_path) < MIN_IMAGE_SIZE:
                os.remove(temp_path)
                return None

            try:
                with Image.open(temp_path) as img:
                    if (img.size[0] < MIN_IMAGE_DIMENSION
                            or img.size[1] < MIN_IMAGE_DIMENSION):
                        os.remove(temp_path)
                        return None
            except Exception:
                os.remove(temp_path)
                return None

            # Переносим во «финальное» имя, потом сжимаем (сжатие удалит/переименует)
            final_tmp = os.path.splitext(filepath)[0] + os.path.splitext(temp_path)[1]
            os.replace(temp_path, final_tmp)

            result = compress_image(final_tmp, max_width, max_height,
                                    quality, output_format)
            return result
    except Exception as e:
        logger.debug(f"download failed {url}: {e}")
        return None


# =============================================================================
#  ПОИСКОВЫЕ ДВИЖКИ
# =============================================================================

def search_duckduckgo_bing(query: str) -> Optional[str]:
    try:
        with DDGS() as ddgs:
            results = list(ddgs.images(f"{query} food recipe", max_results=1))
            if results and "image" in results[0]:
                return results[0]["image"]
    except Exception:
        try:
            with DDGS() as ddgs:
                results = list(ddgs.images(query, max_results=1))
                if results and "image" in results[0]:
                    return results[0]["image"]
        except Exception:
            pass
    return None


def search_yandex_images(query: str, limit: int = 1) -> List[str]:
    search_url = "https://yandex.ru/images/search"
    params = {"text": query, "nl": 1, "source": "all"}
    headers = {
        "User-Agent": random.choice(USER_AGENTS),
        "Accept-Language": "ru-RU,ru;q=0.9",
    }
    try:
        resp = requests.get(search_url, params=params, headers=headers, timeout=10)
        if resp.status_code != 200:
            return []
        soup = BeautifulSoup(resp.text, "html.parser")
        images = []
        for img in soup.find_all("img"):
            src = img.get("src") or img.get("data-original")
            if src and src.startswith("http"):
                images.append(src)
            if len(images) >= limit:
                break
        return images
    except Exception:
        return []


def search_image(query: str) -> Optional[str]:
    url = search_duckduckgo_bing(query)
    if url:
        return url
    images = search_yandex_images(query, limit=1)
    if images:
        return images[0]
    return None


# =============================================================================
#  ОСНОВНАЯ ЛОГИКА
# =============================================================================

async def process_recipe(
    session: aiohttp.ClientSession,
    recipe: dict,
    images_dir: str,
    idx: int,
    total: int,
    semaphore: asyncio.Semaphore,
    max_width: int,
    max_height: int,
    quality: int,
    output_format: str,
) -> bool:
    name = recipe.get("name", "").strip()
    if not name:
        return False

    # Уже есть imageUrl и файл существует? — пропускаем
    if recipe.get("imageUrl"):
        rel_path = recipe["imageUrl"]
        if rel_path.startswith("images/"):
            full_path = os.path.join(os.path.dirname(images_dir), rel_path)
            if os.path.isfile(full_path):
                return False

    base_filename = safe_filename(name)
    # Ищем уже существующий файл в любом расширении
    for ext in ("webp", "jpg", "jpeg", "png", "gif"):
        full_path = os.path.join(images_dir, f"{base_filename}.{ext}")
        if os.path.isfile(full_path):
            recipe["imageUrl"] = os.path.join(
                "images", f"{base_filename}.{ext}"
            ).replace("\\", "/")
            logger.info(f"✅ [{idx}/{total}] {name} – найден существующий")
            return True

    logger.info(f"🔍 [{idx}/{total}] {name} – поиск...")
    url = search_image(name)
    if not url:
        logger.warning(f"❌ [{idx}/{total}] {name} – не найдено")
        return False

    ext = get_ext_from_url(url)
    filepath = os.path.join(images_dir, f"{base_filename}.{ext}")

    async with semaphore:
        result_path = await download_image_async(
            session, url, filepath,
            max_width, max_height, quality, output_format,
        )

    if result_path:
        rel_path = os.path.join(
            "images", os.path.basename(result_path)
        ).replace("\\", "/")
        recipe["imageUrl"] = rel_path
        logger.info(f"✅ [{idx}/{total}] {name} – сохранено: {rel_path}")
        return True
    else:
        logger.error(f"❌ [{idx}/{total}] {name} – ошибка скачивания/сжатия")
        return False


async def main_async(
    json_path: str,
    images_dir: str,
    resume: bool,
    min_delay: float,
    max_delay: float,
    max_width: int,
    max_height: int,
    quality: int,
    output_format: str,
):
    os.makedirs(images_dir, exist_ok=True)

    with open(json_path, "r", encoding="utf-8") as f:
        recipes = json.load(f)

    total = len(recipes)
    logger.info(f"📖 Найдено рецептов: {total}")
    logger.info(f"⚙️  Формат: {output_format}, {max_width}x{max_height}, q={quality}")

    semaphore = asyncio.Semaphore(MAX_CONCURRENT)
    progress = tqdm(total=total, desc="Обработка", unit="rec",
                    postfix="✔️0 ❌0 ⏭️0")

    stats = {"found": 0, "downloaded": 0, "failed": 0, "skipped": 0}

    async with aiohttp.ClientSession() as session:
        tasks = []
        for idx, recipe in enumerate(recipes, 1):
            if resume and recipe.get("imageUrl"):
                stats["skipped"] += 1
                progress.set_postfix_str(
                    f"✔️{stats['downloaded']} ❌{stats['failed']} "
                    f"⏭️{stats['skipped']}"
                )
                progress.update(1)
                continue

            delay = random.uniform(min_delay, max_delay)
            await asyncio.sleep(delay)

            tasks.append(process_recipe(
                session, recipe, images_dir, idx, total, semaphore,
                max_width, max_height, quality, output_format,
            ))

            if idx % SAVE_EVERY == 0:
                with open(json_path, "w", encoding="utf-8") as f:
                    json.dump(recipes, f, ensure_ascii=False, indent=2)
                logger.info(f"💾 Промежуточное сохранение ({idx}/{total})")

        results = await asyncio.gather(*tasks)
        for success in results:
            if success:
                stats["downloaded"] += 1
            else:
                stats["failed"] += 1
            progress.set_postfix_str(
                f"✔️{stats['downloaded']} ❌{stats['failed']} "
                f"⏭️{stats['skipped']}"
            )
            progress.update(1)

    progress.close()

    with open(json_path, "w", encoding="utf-8") as f:
        json.dump(recipes, f, ensure_ascii=False, indent=2)

    logger.info("\n🎉 Готово!")
    logger.info(f"Найдено существующих: {stats['found']}")
    logger.info(f"Скачано новых:       {stats['downloaded']}")
    logger.info(f"Не удалось:          {stats['failed']}")
    logger.info(f"Пропущено (повторы): {stats['skipped']}")
    logger.info(f"JSON обновлён: {json_path}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--json", default=DEFAULT_JSON_PATH)
    parser.add_argument("--images", default=DEFAULT_IMAGES_DIR)
    parser.add_argument("--resume", action="store_true")
    parser.add_argument("--min-delay", type=float, default=0.5)
    parser.add_argument("--max-delay", type=float, default=2.0)

    # --- Сжатие ---
    parser.add_argument("--max-width", type=int, default=DEFAULT_MAX_WIDTH)
    parser.add_argument("--max-height", type=int, default=DEFAULT_MAX_HEIGHT)
    parser.add_argument("--quality", type=int, default=DEFAULT_QUALITY)
    parser.add_argument("--format", choices=("webp", "jpeg", "png"),
                        default=OUTPUT_FORMAT,
                        help="Формат вывода (по умолчанию webp — максимальное сжатие)")
    parser.add_argument("--target-kb", type=int, default=TARGET_MAX_BYTES // 1024,
                        help="Целевой максимум в КБ; качество снижается автоматически")

    parser.add_argument("--compress-existing", action="store_true",
                        help="Сжать уже существующие изображения (без скачивания)")
    parser.add_argument("--ultra-compress", action="store_true",
                        help="Жёсткий режим: 640x640, q=65, webp")
    args = parser.parse_args()

    # Ultra-режим перебивает явные значения, если пользователь их не указал
    if args.ultra_compress:
        args.max_width = 640
        args.max_height = 640
        args.quality = 65
        args.format = "webp"

    global TARGET_MAX_BYTES
    TARGET_MAX_BYTES = args.target_kb * 1024

    if args.compress_existing:
        compress_existing_images(
            args.images, args.max_width, args.max_height,
            args.quality, args.format,
        )
        return

    asyncio.run(main_async(
        args.json, args.images, args.resume,
        args.min_delay, args.max_delay,
        args.max_width, args.max_height,
        args.quality, args.format,
    ))


if __name__ == "__main__":
    main()