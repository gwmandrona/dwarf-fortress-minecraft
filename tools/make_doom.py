#!/usr/bin/env python3
"""Draws what belongs to the great threat of a world, and writes its models. The result is the same on every run. Needs Pillow."""
import random
from pathlib import Path

from PIL import Image

from icons import Icon, write

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/dfworlds"
icons = {
    "doom_shard": lambda i: i.shape((150, 26, 60), [(9, 0), (13, 5), (10, 15), (5, 12), (4, 5)], edge=-0.4).shape((230, 70, 90), [(9, 2), (11, 6), (8, 11), (7, 6)], edge=-0.1).dots((255, 214, 200), (9, 4), (8, 5), (9, 5)).dots((90, 12, 44), (2, 12), (3, 14), (13, 12)),
    "doom_token": lambda i: i.shape((214, 176, 84), [(8, 9, 6, 5.6)]).shape((74, 48, 92), [(8, 9, 3.6, 3.2)], edge=-0.2).line((240, 214, 130), (8, 0), (8, 4)).dots((250, 236, 180), (5, 6), (4, 8)).dots((222, 196, 250), (8, 8), (7, 9), (9, 9), (8, 10)),
    "doom_page": lambda i: i.shape((120, 102, 92), [(3, 1), (13, 0), (14, 8), (12, 15), (2, 14), (3, 8)], grain=0.12, edge=-0.5).shape((150, 24, 36), [(8, 6, 2.4, 2.4)], edge=-0.1).dots((30, 10, 16), (8, 6)).line((50, 36, 36), (5, 11), (11, 11)).line((50, 36, 36), (5, 13), (9, 13)),
}
for name, make in icons.items():
    make(Icon(name)).image.save(ASSETS / f"textures/item/{name}.png")
    write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"dfworlds:item/{name}"}})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"dfworlds:item/{name}"}})

# The heart: dark crystal with veins that glow.
dice = random.Random(7)
heart = Image.new("RGBA", (16, 16))
for x in range(16):
    for y in range(16):
        shade = 0.75 + dice.random() * 0.35 + (0.25 if (x + y) % 7 == 0 else 0)
        heart.putpixel((x, y), (int(84 * shade), int(14 * shade), int(34 * shade), 255))
for start in ((0, 4), (5, 15), (15, 9), (9, 0)):
    x, y = start
    while max(abs(x - 7.5), abs(y - 7.5)) > 1:
        heart.putpixel((x, y), (240, 74, 70, 255))
        if dice.random() < 0.55:
            x += (x < 7.5) - (x > 7.5)
        else:
            y += (y < 7.5) - (y > 7.5)
for x in range(6, 10):
    for y in range(6, 10):
        heart.putpixel((x, y), (255, 190, 130, 255) if x in (7, 8) and y in (7, 8) else (250, 110, 84, 255))
heart.save(ASSETS / "textures/block/doom_heart.png")


def turned(size, at, angle):
    faces = {side: {"uv": [0, 0, 16, 16], "texture": "#all"} for side in ("north", "south", "east", "west", "up", "down")}
    return {"from": at, "to": [a + size for a in at], "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": angle}, "shade": False, "faces": faces}


write(ASSETS / "models/block/doom_heart.json", {"ambientocclusion": False, "textures": {"all": "dfworlds:block/doom_heart", "particle": "dfworlds:block/doom_heart"}, "elements": [turned(10, [3, 3, 3], 0), turned(10, [3, 2, 3], 45), turned(5, [5.5, 11, 5.5], 22.5), turned(5, [5.5, 0, 5.5], -22.5)]})
write(ASSETS / "blockstates/doom_heart.json", {"variants": {"": {"model": "dfworlds:block/doom_heart"}}})
