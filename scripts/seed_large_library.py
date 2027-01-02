#!/usr/bin/env python3
"""Fill a rooted emulator with a large recipe library for scroll measurements.

Usage:
  python3 scripts/seed_large_library.py [--count 500] [--serial emulator-5554]

Replaces ALL recipes of the installed app with generated ones, each with its
own 1280x720 JPEG thumbnail stored in the app's files directory, so no network
is involved. Needs Pillow, `adb root` (an emulator image without Play Store)
and an app that has been launched once so that its database exists.
"""
import argparse
import os
import random
import sqlite3
import subprocess
import tarfile
import tempfile

from PIL import Image, ImageDraw

PACKAGE = "io.github.shashanks1011.annapurna"
DATA = f"/data/data/{PACKAGE}"
CATEGORIES = ["Main Course", "Breakfast", "Snacks", "Sweets", "Beverages", "Side Dish"]


def thumbnail(path, index):
    """A unique, detailed image; flat colours would decode unrealistically fast."""
    rng = random.Random(index)
    noise = Image.frombytes("RGB", (160, 90), rng.randbytes(160 * 90 * 3))
    image = noise.resize((1280, 720), Image.BICUBIC)
    draw = ImageDraw.Draw(image)
    for _ in range(30):
        x, y = rng.randrange(1200), rng.randrange(640)
        draw.ellipse((x, y, x + 80, y + 80), fill=tuple(rng.randbytes(3)))
    draw.text((40, 40), f"Recipe {index}", fill=(255, 255, 255))
    image.save(path, quality=85)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--count", type=int, default=500)
    parser.add_argument("--serial")
    args = parser.parse_args()
    adb = ["adb"] + (["-s", args.serial] if args.serial else [])

    def run(*command):
        return subprocess.run(adb + list(command), check=True, capture_output=True, text=True).stdout

    run("root")
    run("wait-for-device")
    run("shell", "am", "force-stop", PACKAGE)
    owner = run("shell", "stat", "-c", "%u:%g", DATA).strip()

    with tempfile.TemporaryDirectory() as tmp:
        db_path = os.path.join(tmp, "annapurna_database")
        for suffix in ("", "-wal"):
            subprocess.run(adb + ["pull", f"{DATA}/databases/annapurna_database{suffix}", db_path + suffix],
                           check=not suffix, capture_output=True)

        thumbs = os.path.join(tmp, "seed_thumbs")
        os.mkdir(thumbs)
        db = sqlite3.connect(db_path)
        db.execute("DELETE FROM recipes")
        columns = [(row[1], row[2]) for row in db.execute("PRAGMA table_info(recipes)") if row[1] != "id"]
        for i in range(1, args.count + 1):
            thumbnail(os.path.join(thumbs, f"{i}.jpg"), i)
            values = {name: (0 if kind == "INTEGER" else None) for name, kind in columns}
            values.update(
                name=f"Sample recipe {i:04d}",
                chef=f"Chef {i % 7}",
                category=CATEGORIES[i % len(CATEGORIES)],
                isFavorite=int(i % 10 == 0),
                videoSource="LOCAL",
                thumbnailUrl=f"file://{DATA}/files/seed_thumbs/{i}.jpg",
                ingredients="\n".join(f"{n} cup ingredient {n}" for n in range(1, 13)),
                instructions="\n".join(f"Step {n}: cook and stir for a few minutes." for n in range(1, 9)),
                prepTimeMinutes=10,
                cookTimeMinutes=20,
                difficulty=["Easy", "Medium", "Hard"][i % 3],
                servings=4,
            )
            db.execute(f"INSERT INTO recipes ({','.join(values)}) VALUES ({','.join('?' * len(values))})",
                       list(values.values()))
        db.commit()
        db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
        db.close()

        archive = os.path.join(tmp, "thumbs.tar")
        with tarfile.open(archive, "w") as tar:
            tar.add(thumbs, arcname="seed_thumbs")

        run("shell", "rm", "-rf", f"{DATA}/databases/annapurna_database-wal",
            f"{DATA}/databases/annapurna_database-shm", f"{DATA}/files/seed_thumbs", f"{DATA}/cache")
        run("push", db_path, f"{DATA}/databases/annapurna_database")
        run("push", archive, "/data/local/tmp/thumbs.tar")
        run("shell", f"mkdir -p {DATA}/files && tar -xf /data/local/tmp/thumbs.tar -C {DATA}/files"
            f" && rm /data/local/tmp/thumbs.tar && chown -R {owner} {DATA}/files {DATA}/databases"
            f" && restorecon -R {DATA}")
    print(f"Seeded {args.count} recipes with thumbnails.")


if __name__ == "__main__":
    main()
