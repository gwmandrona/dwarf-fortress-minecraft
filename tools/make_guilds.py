#!/usr/bin/env python3
"""Writes everything about guilds that is data: pictures, models, recipes and names of their items.

The pictures are drawn here, so none of them is taken from Minecraft. The result is the same on every run. Needs Pillow.
Give it a file name to also get a sheet of all pictures, to look at them.
"""
import json
import sys
from pathlib import Path

from PIL import Image

import icons

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/dfworlds"
DATA = ROOT / "data/dfworlds"

GOLD, STEEL, LEATHER, RED = (224, 180, 72), (176, 184, 196), (122, 78, 46), (188, 44, 52)
pictures = {
    "thieves_tools": lambda i: i.shape(LEATHER, [(1, 9), (14, 7), (15, 14), (2, 15)]).line(STEEL, (4, 12), (4, 2), (6, 1)).line(STEEL, (7, 12), (7, 1)).line(STEEL, (10, 11), (10, 2), (9, 1))
        .line(GOLD, (13, 11), (13, 3)).dots(GOLD, (12, 3), (12, 5)).line((82, 50, 30), (3, 11), (14, 10)),
    "valuable_jewel": lambda i: i.shape(GOLD, [(8, 10, 5, 5)]).shape((60, 40, 22), [(8, 10, 2, 2)], edge=-0.2).shape(RED, [(8, 3, 2.5, 2.5)], edge=-0.35).dots((255, 196, 200), (7, 2)),
    "valuable_cup": lambda i: i.shape(GOLD, [(3, 1), (12, 1), (11, 7), (8, 9), (7, 9), (4, 7)]).shape(GOLD, [2, (8, 9), (8, 13)]).shape(GOLD, [(4, 13), (11, 13), (12, 15), (3, 15)]).dots(RED, (7, 4), (8, 4), (7, 5), (8, 5)),
    "valuable_figure": lambda i: i.shape((92, 176, 132), [(8, 3, 2.5, 2.5)]).shape((92, 176, 132), [(5, 6), (11, 6), (12, 12), (4, 12)]).shape((70, 62, 58), [(3, 12), (13, 12), (13, 15), (3, 15)]).dots((30, 60, 44), (7, 3), (9, 3)),
    "valuable_box": lambda i: i.shape((126, 52, 44), [(1, 7), (14, 7), (14, 14), (1, 14)]).shape((156, 70, 56), [(2, 3), (13, 3), (14, 7), (1, 7)]).shape(GOLD, [(7, 6), (9, 6), (9, 9), (7, 9)], edge=-0.4).dots(GOLD, (2, 13), (13, 13), (2, 8), (13, 8)),
    "guild_ledger": lambda i: i.shape((222, 212, 184), [(4, 3), (14, 3), (14, 14), (4, 14)], edge=-0.35).shape((44, 66, 92), [(2, 1), (12, 1), (12, 13), (2, 13)]).line(GOLD, (4, 3), (10, 3)).line(GOLD, (4, 11), (10, 11))
        .shape(GOLD, [(7, 7, 2, 2)], edge=-0.4).line((26, 40, 58), (3, 2), (3, 12)),
}


def model(name):
    return {"type": "minecraft:model", "model": f"dfworlds:item/{name}"}


for name, make in pictures.items():
    make(icons.Icon(name)).image.save(ASSETS / f"textures/item/{name}.png")
    icons.write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"dfworlds:item/{name}"}})
for name in ("thieves_tools", "guild_ledger"):
    icons.write(ASSETS / f"items/{name}.json", {"model": model(name)})
icons.write(ASSETS / "items/valuable.json", {"model": {"type": "minecraft:select", "property": "minecraft:custom_model_data", "fallback": model("valuable_jewel"),
                                                       "cases": [{"when": shape, "model": model(f"valuable_{shape}")} for shape in ("cup", "figure", "box")]}})

icons.write(DATA / "recipe/thieves_tools.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["NNN", "SLS"],
                                                 "key": {"N": "minecraft:iron_nugget", "S": "minecraft:string", "L": "minecraft:leather"}, "result": {"id": "dfworlds:thieves_tools", "count": 1}})
icons.write(DATA / "advancement/recipes/thieves_tools.json", {
    "parent": "minecraft:recipes/root",
    "criteria": {"has_ingredient": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": "minecraft:iron_nugget"}]}},
                 "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": "dfworlds:thieves_tools"}}},
    "requirements": [["has_the_recipe", "has_ingredient"]], "rewards": {"recipes": ["dfworlds:thieves_tools"]}})

lang = ASSETS / "lang/en_us.json"
icons.write(lang, json.loads(lang.read_text()) | {"item.dfworlds.thieves_tools": "Thieves' Tools", "item.dfworlds.valuable": "Valuable", "item.dfworlds.guild_ledger": "Guild Ledger"})

if len(sys.argv) > 1:
    sheet = Image.new("RGBA", (150 * len(pictures) + 20, 168), (60, 60, 66, 255))
    for n, name in enumerate(pictures):
        picture = Image.open(ASSETS / f"textures/item/{name}.png").resize((128, 128), Image.NEAREST)
        sheet.paste(picture, (20 + n * 150, 20), picture)
    sheet.save(sys.argv[1])
