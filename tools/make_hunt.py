#!/usr/bin/env python3
"""Writes everything about hunting that is data: pictures, models, recipes, tags and names.

The pictures are drawn here, so none of them is taken from Minecraft. The result is the same on every run. Needs Pillow.
Give it a file name to also get a sheet of all pictures, to look at them.
"""
import json
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/dfworlds"
DATA = ROOT / "data/dfworlds"


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t") + "\n")


def tone(color, by):
    return tuple(max(0, min(255, round(c + (255 - c) * by if by > 0 else c * (1 + by)))) for c in color)


class Icon:
    """Layers of flat shapes. Each gets a dark edge, light from the upper left and a little grain."""

    def __init__(self, name):
        self.image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        self.dice = random.Random(name)

    def shape(self, color, *polygons, grain=0.06, edge=-0.6):
        mask = Image.new("1", (16, 16), 0)
        pen = ImageDraw.Draw(mask)
        for points in polygons:
            if len(points) == 1:
                x, y, r, s = points[0]
                pen.ellipse((x - r, y - s, x + r, y + s), fill=1)
            elif isinstance(points[0], int):
                pen.line(points[1:], fill=1, width=points[0])
            else:
                pen.polygon(points, fill=1)
        inside = {(x, y) for x in range(16) for y in range(16) if mask.getpixel((x, y))}
        rim = {(x, y) for x, y in inside if any((x + a, y + b) not in inside for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))}
        for x, y in inside:
            if (x, y) in rim:
                by = edge + (0.18 if (x - 1, y) not in inside or (x, y - 1) not in inside else 0)
            elif (x - 1, y) in rim and (x, y - 1) in rim or (x - 1, y - 1) in rim and (x, y - 1) in rim:
                by = 0.45
            elif (x + 1, y) in rim or (x, y + 1) in rim:
                by = -0.28
            else:
                by = 0.06
            self.image.putpixel((x, y), tone(color, by + self.dice.uniform(-grain, grain)) + (255,))
        return self

    def line(self, color, *points):
        ImageDraw.Draw(self.image).line(points, fill=color + (255,))
        return self

    def dots(self, color, *points):
        for point in points:
            self.image.putpixel(point, color + (255,))
        return self


BONE, HORN, RED, GOLD = (226, 214, 180), (150, 118, 78), (178, 44, 48), (220, 178, 70)
icons = {
    "sinew": lambda i: i.shape((226, 196, 176), [3, (2, 13), (6, 9), (7, 5), (13, 2)]).shape((206, 160, 146), [2, (5, 14), (9, 10), (10, 7), (14, 5)]).line((250, 232, 214), (4, 10), (6, 8), (7, 5)),
    "fang": lambda i: i.shape(BONE, [(4, 1), (11, 1), (12, 5), (9, 11), (4, 15), (6, 10), (5, 6)]).shape((176, 92, 84), [(3, 0), (12, 0), (12, 3), (4, 4)]).line((250, 244, 224), (7, 5), (7, 9)),
    "claw": lambda i: i.shape((66, 60, 66), [(3, 2), (8, 1), (13, 5), (14, 10), (11, 14), (10, 9), (7, 7), (3, 7)]).line((168, 160, 166), (5, 3), (9, 4), (12, 8)).shape((150, 108, 78), [(1, 2), (5, 1), (6, 7), (2, 8)]),
    "horn": lambda i: i.shape(HORN, [(1, 9), (5, 14), (10, 12), (13, 7), (13, 1), (10, 5), (7, 8), (4, 7)]).line((92, 68, 44), (4, 8), (7, 12)).line((92, 68, 44), (7, 8), (10, 11)).line((92, 68, 44), (10, 6), (12, 8)),
    "venom_sac": lambda i: i.shape((96, 158, 62), [(8, 9.5, 5.4, 5)]).shape((128, 104, 88), [(6, 1), (10, 1), (10, 5), (6, 5)]).dots((210, 244, 140), (5, 8), (6, 7), (5, 9)).dots((58, 104, 40), (10, 11), (9, 12), (11, 9), (8, 10)),
    "great_bone": lambda i: i.shape(BONE, [4, (4, 11), (11, 4)], [(3, 10, 2, 2)], [(5, 12, 2, 2)], [(10, 3, 2, 2)], [(12, 5, 2, 2)]),
    "thick_hide": lambda i: i.shape((128, 88, 56), [(1, 3), (5, 2), (8, 3), (11, 1), (14, 4), (12, 8), (14, 13), (10, 12), (7, 14), (3, 12), (1, 13), (3, 8)], grain=0.14).line((84, 54, 34), (6, 5), (6, 9)).line((84, 54, 34), (9, 6), (10, 10)),
    "chitin": lambda i: i.shape((84, 62, 92), [(8, 1), (13, 4), (14, 10), (8, 15), (2, 10), (3, 4)]).line((46, 32, 54), (3, 6), (8, 8), (13, 6)).line((46, 32, 54), (3, 10), (8, 12), (13, 10)).line((178, 150, 188), (5, 4), (8, 3)),
    "wyrm_scale": lambda i: i.shape((44, 122, 92), [(8, 0), (13, 4), (13, 9), (8, 15), (3, 9), (3, 4)]).line((22, 70, 56), (8, 3), (8, 13)).line((120, 206, 160), (5, 5), (5, 8)).dots(GOLD, (8, 2), (8, 13)),
    "grave_wax": lambda i: i.shape((196, 200, 168), [(2, 9), (5, 5), (10, 4), (14, 8), (13, 13), (3, 13)], grain=0.1).line((146, 150, 120), (5, 9), (9, 8)).dots((98, 118, 84), (6, 11), (10, 10), (11, 11)),
    "great_feather": lambda i: i.shape((92, 116, 158), [(14, 1), (14, 5), (10, 10), (5, 12), (4, 10), (7, 5), (11, 2)]).line((232, 226, 208), (2, 14), (13, 2)).line((52, 66, 98), (10, 9), (8, 8)).line((52, 66, 98), (12, 6), (10, 6)),
    "shadow_wisp": lambda i: i.shape((70, 48, 110), [(7, 1), (9, 4), (13, 7), (12, 12), (8, 14), (3, 12), (3, 8), (6, 6)], grain=0.15, edge=-0.45).dots((206, 176, 250), (6, 9), (10, 9), (7, 4)).dots((120, 92, 176), (12, 3), (2, 5), (14, 12)),
    "pale_eye": lambda i: i.shape((232, 230, 222), [(8, 8, 6, 6)]).shape((146, 186, 176), [(9, 8, 3, 3)]).dots((20, 20, 26), (9, 7), (9, 8), (9, 9), (8, 8)).dots((255, 255, 255), (7, 6)).line((196, 90, 84), (2, 9), (4, 10)).line((196, 90, 84), (5, 13), (6, 11)),
    "great_heart": lambda i: i.shape((176, 30, 52), [(5, 7, 4, 3.6)], [(11, 7, 4, 3.6)], [(1, 8), (15, 8), (8, 15)]).shape((214, 150, 142), [(6, 0), (9, 0), (9, 5), (7, 5)]).dots((255, 170, 160), (4, 6), (5, 5)).line((112, 12, 32), (9, 8), (8, 12)),
    "musk": lambda i: i.shape((150, 96, 66), [(8, 9, 5.4, 4.6)], grain=0.12).shape((190, 140, 100), [(8, 4, 2, 2)]).dots((236, 214, 120), (3, 3), (12, 2), (13, 5), (2, 6)),
    "marrow": lambda i: i.shape(BONE, [(3, 2), (10, 2), (12, 5), (12, 14), (4, 14), (3, 10)]).shape((38, 26, 34), [(7.5, 4.5, 3, 2)]).line((38, 26, 34), (6, 6), (6, 10)).dots((38, 26, 34), (9, 7), (9, 8), (6, 11)).dots((120, 74, 100), (7, 4)),
    "ember_gland": lambda i: i.shape((156, 42, 26), [(8, 9, 6, 5)]).shape((246, 142, 40), [(8, 9, 3.6, 2.8)], edge=-0.1).dots((255, 232, 140), (7, 8), (8, 8), (8, 9), (7, 9)).dots((250, 180, 70), (6, 2), (10, 1), (12, 3)),
    "slime_core": lambda i: i.shape((104, 186, 96), [(3, 4), (12, 3), (14, 7), (13, 13), (3, 13), (1, 8)], edge=-0.35).shape((44, 104, 62), [(8, 8.5, 2.6, 2.6)]).dots((222, 252, 206), (4, 5), (5, 5), (4, 6)),
    "skinning_knife": lambda i: i.shape((198, 204, 212), [(6, 9), (13, 0), (15, 3), (14, 7), (9, 11)], edge=-0.5).shape((116, 74, 42), [4, (2, 14), (6, 10)]).dots(GOLD, (7, 10), (6, 8), (8, 11)).dots((240, 206, 110), (3, 13)),
    "meat_bait": lambda i: i.shape((170, 56, 50), [(8, 9, 6, 4.4)], grain=0.12).line((232, 176, 160), (4, 8), (8, 7)).line((232, 176, 160), (7, 11), (11, 10)).line((214, 190, 140), (8, 5), (8, 13)).dots((238, 216, 122), (4, 2), (8, 1), (12, 3)),
    "green_bait": lambda i: i.shape((94, 142, 56), [(8, 9, 6, 4.4)], grain=0.16).dots((222, 196, 92), (5, 8), (10, 7), (7, 11), (11, 10)).line((214, 190, 140), (8, 5), (8, 13)).dots((238, 216, 122), (4, 2), (8, 1), (12, 3)),
    "hunters_page": lambda i: i.shape((206, 180, 130), [(2, 1), (13, 1), (12, 7), (14, 15), (3, 15), (3, 8)], edge=-0.5).shape((104, 58, 38), [(8, 9.5, 2, 1.7)], edge=-0.1).dots((104, 58, 38), (5, 6), (7, 5), (9, 5), (11, 6), (5, 7), (11, 7), (7, 6), (9, 6)).line((150, 110, 74), (5, 13), (11, 13)),
}
titles = {name: name.replace("_", " ").title() for name in icons} | {"fang": "Great Fang", "claw": "Hooked Claw", "horn": "Beast Horn", "chitin": "Chitin Plate", "musk": "Musk Gland", "marrow": "Black Marrow", "hunters_page": "Hunter's Page"}
PARTS = list(icons)[:18]

for name, make in icons.items():
    image = make(Icon(name)).image
    image.save(ASSETS / f"textures/item/{name}.png")
    write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/" + ("handheld" if name == "skinning_knife" else "generated"), "textures": {"layer0": f"dfworlds:item/{name}"}})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"dfworlds:item/{name}"}})

# --- Recipes ------------------------------------------------------------------------------------------------------------


def recipe(name, ingredients, count, unlocked_by):
    write(DATA / f"recipe/{name}.json", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": ingredients, "result": {"id": f"dfworlds:{name}", "count": count}})
    write(DATA / f"advancement/recipes/{name}.json", {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_ingredient": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": unlocked_by}]}},
            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": f"dfworlds:{name}"}}},
        "requirements": [["has_the_recipe", "has_ingredient"]],
        "rewards": {"recipes": [f"dfworlds:{name}"]}})


recipe("skinning_knife", ["minecraft:flint", "minecraft:iron_ingot", "minecraft:stick"], 1, "minecraft:iron_ingot")
recipe("meat_bait", ["#minecraft:meat", "#minecraft:meat", "dfworlds:musk"], 4, "dfworlds:musk")
recipe("green_bait", ["minecraft:wheat", "minecraft:apple", "dfworlds:musk"], 4, "dfworlds:musk")

# --- Tags ---------------------------------------------------------------------------------------------------------------

write(DATA / "tags/item/beast_parts.json", {"values": [f"dfworlds:{name}" for name in PARTS]})
write(DATA / "tags/item/cutting.json", {"values": ["#minecraft:swords", "#minecraft:axes"]})
write(DATA / "tags/item/piercing.json", {"values": ["#minecraft:spears", "minecraft:trident"]})
write(DATA / "tags/item/crushing.json", {"values": ["minecraft:mace"]})

lang = ASSETS / "lang/en_us.json"
write(lang, json.loads(lang.read_text()) | {f"item.dfworlds.{name}": title for name, title in titles.items()})

if len(sys.argv) > 1:
    sheet = Image.new("RGBA", (8 * 80, 3 * 80), (90, 90, 90, 255))
    for n, name in enumerate(icons):
        picture = Image.open(ASSETS / f"textures/item/{name}.png").resize((64, 64), Image.NEAREST)
        sheet.paste(picture, (n % 8 * 80 + 8, n // 8 * 80 + 8), picture)
    sheet.save(sys.argv[1])
