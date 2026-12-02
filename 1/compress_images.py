#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Максимальное сжатие уже скачанных картинок:
  • WebP 480×480 q60
  • Автоснижение качества до 30 КБ
  • Удаление метаданных

Запуск:
    py compress_images.py
    py compress_images.py --dry-run
"""
import os
import sys
from PIL import Image
from tqdm import tqdm

IMAGES_DIR = "app/src/main/assets/images"
MAX_SIZE = 480
QUALITY = 60
TARGET_BYTES = 30 * 1024
MIN_QUALITY = 40


def compress_one(path: str, dry_run: bool = False) -> tuple:
    """Возвращает (before, after). При ошибке — (0, 0)."""
    try:
        before = os.path.getsize(path)
    except OSError:
        return 0, 0

    try:
        img = Image.open(path)

        # Всегда в RGB (без alpha)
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

        # Ресайз
        w, h = img.size
        if w > MAX_SIZE or h > MAX_SIZE:
            r = min(MAX_SIZE / w, MAX_SIZE / h)
            img = img.resize(
                (max(1, int(w * r)), max(1, int(h * r))),
                Image.LANCZOS
            )

        if dry_run:
            return before, before  # без записи

        # Первое сохранение
        q = QUALITY
        img.save(path, "WEBP", quality=q, method=6, optimize=True)

        # Циклическое снижение качества
        while os.path.getsize(path) > TARGET_BYTES and q > MIN_QUALITY:
            q = max(MIN_QUALITY, q - 7)
            img.save(path, "WEBP", quality=q, method=6, optimize=True)

        # Если всё ещё большое — уменьшаем размеры
        attempts = 0
        while os.path.getsize(path) > TARGET_BYTES and attempts < 3:
            w, h = img.size
            img = img.resize((int(w * 0.85), int(h * 0.85)), Image.LANCZOS)
            img.save(path, "WEBP", quality=max(MIN_QUALITY, q - 3),
                     method=6, optimize=True)
            attempts += 1

        after = os.path.getsize(path)
        return before, after

    except Exception as e:
        print(f"\n[!] {os.path.basename(path)}: {e}")
        return 0, 0


def main():
    if not os.path.isdir(IMAGES_DIR):
        print(f"[!] Нет папки: {IMAGES_DIR}")
        return

    dry_run = "--dry-run" in sys.argv

    files = [
        os.path.join(IMAGES_DIR, f)
        for f in os.listdir(IMAGES_DIR)
        if f.lower().endswith(".webp")
    ]

    if not files:
        print("Нет .webp для сжатия")
        return

    print(f"Найдено файлов: {len(files)}")
    print(f"Настройки: WebP {MAX_SIZE}×{MAX_SIZE}, q={QUALITY}, ≤{TARGET_BYTES // 1024} КБ")
    if dry_run:
        print("(dry-run: файлы не изменяются)")

    total_before = 0
    total_after = 0

    for path in tqdm(files, desc="Сжатие"):
        before, after = compress_one(path, dry_run)
        total_before += before
        total_after += after

    saved_mb = (total_before - total_after) / 1024 / 1024
    before_mb = total_before / 1024 / 1024
    after_mb = total_after / 1024 / 1024

    print()
    print("=" * 60)
    print(f"Было:      {before_mb:.1f} МБ")
    print(f"Стало:     {after_mb:.1f} МБ")
    print(f"Экономия:  {saved_mb:.1f} МБ ({100 * saved_mb / max(1, before_mb):.0f}%)")
    print("=" * 60)


if __name__ == "__main__":
    main()