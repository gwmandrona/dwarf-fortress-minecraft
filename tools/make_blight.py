#!/usr/bin/env python3
"""Writes everything about cursed lands that is data: pictures, models, recipes, the loot table and names.

The pictures are drawn here, so none of them is taken from Minecraft. The result is the same on every run. Needs Pillow.
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/dfworlds"
DATA = ROOT / "data/dfworlds"


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t") + "\n")


def save(path, image):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


def draw(palette, rows):
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    lines = rows.strip().split("\n")
    assert len(lines) == 16 and all(len(line) == 16 for line in lines), [len(line) for line in lines]
    for y, line in enumerate(lines):
        for x, letter in enumerate(line):
            if letter != ".":
                image.putpixel((x, y), palette[letter] + (255,))
    return image


# --- Things ------------------------------------------------------------------------------------------------------------

BARB = draw({"a": (38, 32, 46), "b": (66, 56, 78), "c": (112, 102, 124), "d": (206, 212, 222), "e": (150, 160, 176), "r": (150, 24, 34)}, """
................
.......d........
.......dd.......
..d....eb....d..
..de...cb...de..
...eb..cb..be...
...cb..rb..bc...
....cb.cb.bc..d.
.d..rb.cb.br.de.
.de..cbcbbc.be..
..eb.abcbba.bc..
...cb.abba.bc...
...rcbaabbbcr...
.....abaab......
......aaba......
.......aa.......""")
CRUOR = draw({"g": (196, 214, 220), "h": (236, 246, 250), "k": (112, 82, 52), "l": (150, 112, 72), "a": (52, 8, 18), "b": (92, 14, 28), "c": (138, 26, 38), "d": (190, 62, 70)}, """
................
......llk.......
......lkk.......
.....gghgg......
......g.g.......
......g.g.......
.....gg.gg......
....gh...gg.....
...ghccccccg....
...gcddccbbg....
...gcdccbbbg....
...gcccbbbag....
...gccbbbaag....
....gbbbaag.....
.....gggggg.....
................""")
HOOD = draw({"a": (74, 58, 30), "b": (112, 90, 46), "c": (150, 124, 66), "d": (190, 164, 98), "k": (62, 46, 28), "s": (56, 42, 22)}, """
................
................
.....abbba......
....abcddcba....
...abcdddccba...
...bcddccccba...
..abcdcccccbba..
..bcdckkkkccba..
..bccakkkkabba..
..bccakkkkabba..
..bcbakkkkabba..
..abcbakkabbaa..
...abccsscbba...
..abbcccscbbba..
..aabbbbsbbbaa..
....aaaaaaaa....""")

save(ASSETS / "textures/block/sliver_barb.png", BARB)
save(ASSETS / "textures/item/gutter_cruor.png", CRUOR)
save(ASSETS / "textures/item/waxed_hood.png", HOOD)
write(ASSETS / "blockstates/sliver_barb.json", {"variants": {"": {"model": "dfworlds:block/sliver_barb"}}})
write(ASSETS / "models/block/sliver_barb.json", {"parent": "minecraft:block/cross", "textures": {"cross": "dfworlds:block/sliver_barb"}})
for name, picture in (("sliver_barb", "block"), ("gutter_cruor", "item"), ("waxed_hood", "item")):
    write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"dfworlds:{picture}/{name}"}})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": "dfworlds:item/" + name}})
write(DATA / "loot_table/blocks/sliver_barb.json", {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "dfworlds:sliver_barb"}], "condition": {"type": "minecraft:survives_explosion"}}]})

# The hood on a head. It uses the outer layer of the head, 32 by 16 pixels at the right, and leaves the face open.
worn = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
dice = random.Random("hood")
for y in range(16):
    for x in range(32):
        top = y < 8 and 8 <= x < 16
        side = y >= 8
        face = side and 9 <= x < 15 and 10 <= y < 15
        if not (top or side) or face:
            continue
        light = (1.1 if top else 1.05 - 0.03 * (y - 8)) * dice.choice((0.9, 1, 1, 1.08)) * (0.75 if side and (x in (8, 15) or y == 9 and 8 <= x < 16) else 1)
        worn.putpixel((x, y), tuple(min(255, round(c * light)) for c in (142, 116, 62)) + (255,))
save(ASSETS / "textures/entity/equipment/humanoid/waxed.png", worn)
save(ASSETS / "textures/entity/equipment/humanoid_baby/waxed.png", worn)
write(ASSETS / "equipment/waxed.json", {"layers": {"humanoid": [{"texture": "dfworlds:waxed"}], "humanoid_baby": [{"texture": "dfworlds:waxed"}]}})

# --- The sky -----------------------------------------------------------------------------------------------------------

dice = random.Random("rain")
rain = Image.new("RGBA", (64, 256), (0, 0, 0, 0))
for _ in range(80):
    x, y, length, strong = dice.randrange(64), dice.randrange(256), dice.randrange(10, 26), dice.randrange(120, 230)
    shade = dice.randrange(170, 256)
    for i in range(length):
        rain.putpixel((x, (y + i) % 256), (shade, shade, shade, round(strong * (0.3 + 0.7 * i / length))))
save(ASSETS / "textures/environment/cursed_rain.png", rain)

for number in range(3):
    dice = random.Random(f"puff {number}")
    blobs = [(16 + dice.uniform(-6, 6), 16 + dice.uniform(-6, 6), dice.uniform(6, 9)) for _ in range(7)]
    puff = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    for y in range(32):
        for x in range(32):
            thick = sum(max(0, 1 - math.hypot(x - bx, y - by) / size) ** 1.3 for bx, by, size in blobs)
            edge = max(0, 1 - (math.hypot(x - 15.5, y - 15.5) / 15.5) ** 3)
            light = round(255 * (0.8 + 0.2 * (1 - y / 31)))
            puff.putpixel((x, y), (light, light, light, round(255 * min(1, thick * 0.75) * edge)))
    save(ASSETS / f"textures/particle/murk_{number}.png", puff)
write(ASSETS / "particles/murk.json", {"textures": [f"dfworlds:murk_{number}" for number in range(3)]})


# --- Recipes, names and death ------------------------------------------------------------------------------------------

def recipe(name, ingredients, needs):
    write(DATA / f"recipe/{name}.json", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": ingredients, "result": {"id": "dfworlds:" + name}})
    write(DATA / f"advancement/recipes/{name}.json", {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_ingredient": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": needs}]}},
            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": "dfworlds:" + name}}},
        "requirements": [["has_the_recipe", "has_ingredient"]],
        "rewards": {"recipes": ["dfworlds:" + name]}})


recipe("gutter_cruor", ["dfworlds:sliver_barb"] * 3 + ["minecraft:glass_bottle"], "dfworlds:sliver_barb")
recipe("waxed_hood", ["minecraft:leather"] * 3 + ["minecraft:honeycomb"] * 2 + ["minecraft:string"], "minecraft:honeycomb")
write(DATA / "damage_type/husked.json", {"exhaustion": 0.1, "message_id": "dfworlds.husked", "scaling": "never"})
for tag in ("bypasses_armor", "no_knockback"):
    write(DATA.parent / f"minecraft/tags/damage_type/{tag}.json", {"values": ["dfworlds:husked"]})

lang = ASSETS / "lang/en_us.json"
write(lang, json.loads(lang.read_text()) | {
    "block.dfworlds.sliver_barb": "Sliver Barb",
    "item.dfworlds.gutter_cruor": "Gutter Cruor",
    "item.dfworlds.waxed_hood": "Waxed Hood",
    "death.attack.dfworlds.husked": "%1$s was lost to cursed land",
    "death.attack.dfworlds.husked.player": "%1$s was lost to cursed land while fighting %2$s",
    "gamerule.dfworlds.cursed_lands": "Cursed lands",
    "gamerule.dfworlds.cursed_lands.description": "Evil lands have foul rain, clouds that turn the living, or dead who get up again.",
    "gamerule.dfworlds.cursed_land_strength": "How often cursed lands show what they can do",
    "gamerule.dfworlds.cursed_land_strength.low": "Low",
    "gamerule.dfworlds.cursed_land_strength.usual": "Usual",
    "gamerule.dfworlds.cursed_land_strength.high": "High",
})
