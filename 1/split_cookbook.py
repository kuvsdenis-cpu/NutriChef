#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Разбивает cookbook.json на чанки + создаёт индекс имён.

Создаёт:
  cookbook_index.json       — общая информация (total, chunk_size, chunks_count)
  cookbook_name_index.json  — { "имя рецепта": номер_чанка }
  cookbook/chunk_NNNN.json  — чанки по 200 рецептов

Запуск:
    py split_cookbook.py
"""
import json
import os
import shutil

JSON_FILE = "app/src/main/assets/cookbook.json"
OUT_INDEX = "app/src/main/assets/cookbook_index.json"
OUT_NAME_INDEX = "app/src/main/assets/cookbook_name_index.json"
OUT_DIR = "app/src/main/assets/cookbook"
CHUNK_SIZE = 200


def main():
    if not os.path.exists(JSON_FILE):
        print(f"[!] Нет файла: {JSON_FILE}")
        return

    with open(JSON_FILE, "r", encoding="utf-8") as f:
        data = json.load(f)

    total = len(data)
    chunks_count = (total + CHUNK_SIZE - 1) // CHUNK_SIZE

    if os.path.exists(OUT_DIR):
        shutil.rmtree(OUT_DIR)
    os.makedirs(OUT_DIR, exist_ok=True)

    print(f"Всего рецептов: {total}, чанков: {chunks_count}")

    name_index = {}
    total_size = 0

    for i in range(chunks_count):
        chunk = data[i * CHUNK_SIZE:(i + 1) * CHUNK_SIZE]
        path = os.path.join(OUT_DIR, f"chunk_{i:04d}.json")
        with open(path, "w", encoding="utf-8") as f:
            json.dump(chunk, f, ensure_ascii=False, separators=(",", ":"))
        total_size += os.path.getsize(path)

        for rec in chunk:
            name = rec.get("name")
            if name:
                name_index[name] = i

    with open(OUT_INDEX, "w", encoding="utf-8") as f:
        json.dump({
            "total": total,
            "chunk_size": CHUNK_SIZE,
            "chunks_count": chunks_count,
        }, f, ensure_ascii=False, indent=2)

    with open(OUT_NAME_INDEX, "w", encoding="utf-8") as f:
        json.dump(name_index, f, ensure_ascii=False, separators=(",", ":"))

    print(f"✅ Чанков: {chunks_count}")
    print(f"💾 Размер чанков: {total_size / 1024 / 1024:.1f} МБ")
    print(f"📄 {OUT_INDEX}")
    print(f"📄 {OUT_NAME_INDEX} ({len(name_index)} имён)")


if __name__ == "__main__":
    main()