#!/usr/bin/env python3
"""Writes everything about runes that is data: the runes' own font, pictures, models, recipes, loot, tags and names.

The pictures are drawn here, so none of them is taken from Minecraft. The result is the same on every run. Needs Pillow.
Give it a file name to also get a sheet of all pictures, to look at them.
"""
import json
import random
import sys
from pathlib import Path

from PIL import Image

import icons

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/dfworlds"
DATA = ROOT / "data/dfworlds"

write = icons.write

# --- The signs --------------------------------------------------------------------------------------------------------

# Three staves, which tell what kind of rune it is, and eight marks. Script in core counts them in this order.
STAVES = [
    ["...#...", "...#...", "...#...", "...#...", "...#...", "...#...", "...#...", "...#..."],
    ["#.....#", "#.....#", "#.....#", "#.....#", "#.....#", "#.....#", "#.....#", "#.....#"],
    ["#######", "...#...", "...#...", "...#...", "...#...", "...#...", "...#...", "#######"],
]
# One set of marks for staves in the middle, and one for the wide stave.
MARKS = [
    ["...#...", "....#..", ".....#.", "......#", ".......", ".......", ".......", "......."],
    [".......", ".......", ".......", ".......", "...#...", "..#....", ".#.....", "#......"],
    [".......", "..#.#..", ".#...#.", "#.....#", ".......", ".......", ".......", "......."],
    [".......", ".......", ".#...#.", "..#.#..", "...#...", "..#.#..", ".#...#.", "......."],
    [".......", "....#..", ".....#.", "......#", ".....#.", "....#..", ".......", "......."],
    [".......", ".......", ".......", ".......", "#.....#", ".#...#.", "..#.#..", "......."],
    [".......", ".......", "....##.", ".......", ".......", ".##....", ".......", "......."],
    [".......", ".......", "..###..", ".#...#.", ".#...#.", "..###..", ".......", "......."],
]
INNER = [
    [".......", ".##....", "...##..", ".....#.", ".......", ".......", ".......", "......."],
    [".......", ".......", ".......", ".......", ".....#.", "...##..", ".##....", "......."],
    [".......", "...#...", "..#.#..", ".#...#.", ".......", ".......", ".......", "......."],
    [".......", ".#...#.", "..#.#..", "...#...", "...#...", "..#.#..", ".#...#.", "......."],
    [".......", ".#.....", "..#....", "...#...", "...#...", "..#....", ".#.....", "......."],
    [".......", ".......", ".......", ".......", ".#...#.", "..#.#..", "...#...", "......."],
    [".......", ".......", ".#####.", ".......", ".......", ".#####.", ".......", "......."],
    [".......", ".......", "...#...", "..#.#..", "..#.#..", "...#...", ".......", "......."],
]
SIGNS = [[(x, y) for y in range(8) for x in range(7) if "#" in (stave[y][x], mark[y][x])]
         for number, stave in enumerate(STAVES) for mark in (INNER if number == 1 else MARKS)]
assert len({tuple(sign) for sign in SIGNS}) == 24, "two signs look the same"

font = Image.new("RGBA", (8 * 8, 3 * 9), (0, 0, 0, 0))
for number, sign in enumerate(SIGNS):
    for x, y in sign:
        font.putpixel((number % 8 * 8 + x, number // 8 * 9 + y), (255, 255, 255, 255))
(ASSETS / "textures/font").mkdir(parents=True, exist_ok=True)
font.save(ASSETS / "textures/font/runes.png")
write(ASSETS / "font/runes.json", {"providers": [
    {"type": "space", "advances": {" ": 3}},
    {"type": "bitmap", "file": "dfworlds:font/runes.png", "height": 9, "ascent": 8, "chars": ["".join(chr(0xE000 + row * 8 + i) for i in range(8)) for row in range(3)]}]})

# --- Items ------------------------------------------------------------------------------------------------------------

GOLD, STONE, GLOW = (220, 178, 70), (112, 116, 126), (120, 214, 240)
pictures = {
    "rune_chisel": lambda i: i.shape((198, 204, 212), [(1, 13), (2, 15), (9, 9), (7, 6)], edge=-0.5).shape(GOLD, [3, (7, 7), (9, 9)]).shape((116, 74, 42), [4, (9, 6), (13, 2)]).dots((240, 246, 250), (3, 12), (5, 10)),
    "rune_rubbing": lambda i: i.shape((214, 204, 178), [(2, 2), (13, 1), (14, 14), (3, 15)], edge=-0.5, grain=0.1).line((60, 62, 74), (5, 4), (5, 12)).line((60, 62, 74), (5, 5), (7, 7)).line((60, 62, 74), (10, 4), (10, 12)).line((60, 62, 74), (10, 9), (12, 7)).line((60, 62, 74), (8, 12), (10, 10)),
}
for name, make in pictures.items():
    image = make(icons.Icon(name)).image
    image.save(ASSETS / f"textures/item/{name}.png")
    write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/" + ("handheld" if name == "rune_chisel" else "generated"), "textures": {"layer0": f"dfworlds:item/{name}"}})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"dfworlds:item/{name}"}})

# --- The stone --------------------------------------------------------------------------------------------------------

dice = random.Random("runestone")
rock = Image.new("RGBA", (16, 16))
rough = [[dice.uniform(-0.16, 0.1) for _ in range(16)] for _ in range(16)]
for y in range(16):
    for x in range(16):
        smooth = sum(rough[(y + b) % 16][(x + a) % 16] for a, b in ((0, 0), (1, 0), (0, 1), (-1, 0), (0, -1))) / 5
        rock.putpixel((x, y), icons.tone((92, 96, 108), smooth * 2.2 + rough[y][x] * 0.4) + (255,))
for x, y in ((3, 4), (4, 5), (4, 6), (5, 7), (12, 10), (11, 11), (11, 12)):
    rock.putpixel((x, y), (58, 60, 70, 255))
for x, y in ((1, 14), (2, 14), (2, 15), (3, 15), (13, 13), (14, 14), (14, 15), (15, 14), (0, 15), (6, 15)):
    rock.putpixel((x, y), (84, 112, 70, 255))
rock.save(ASSETS / "textures/block/runestone.png")


def box(low, high):
    (x, y, z), (X, Y, Z) = low, high
    side = [0, max(0, 16 - (Y - y)), 16, 16]
    faces = {f: {"uv": [x if f in ("north", "south") else z, side[1], X if f in ("north", "south") else Z, 16], "texture": "#rock"} for f in ("north", "south", "east", "west")}
    faces |= {f: {"uv": [x, z, X, Z], "texture": "#rock"} for f in ("up", "down")}
    if y == 0:
        faces["down"]["cullface"] = "down"
    return {"from": list(low), "to": list(high), "faces": faces}


write(ASSETS / "models/block/runestone.json", {
    "parent": "minecraft:block/block", "textures": {"rock": "dfworlds:block/runestone", "particle": "dfworlds:block/runestone"},
    "elements": [box((1, 0, 3), (15, 3, 13)), box((3, 3, 5), (13, 16, 11)), box((3.5, 16, 5.5), (12.5, 22, 10.5)), box((5, 22, 6), (12, 25, 10))]})
write(ASSETS / "blockstates/runestone.json", {"variants": {f"facing={side}": {"model": "dfworlds:block/runestone"} | ({"y": turn} if turn else {})
                                                          for side, turn in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
write(ASSETS / "items/runestone.json", {"model": {"type": "minecraft:model", "model": "dfworlds:block/runestone"}})
write(DATA / "loot_table/blocks/runestone.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "dfworlds:runestone"}], "condition": {"type": "minecraft:survives_explosion"}}]})
mineable = ROOT / "data/minecraft/tags/block/mineable/pickaxe.json"
tag = json.loads(mineable.read_text())
tag["values"] = tag["values"] + [v for v in ["dfworlds:runestone"] if v not in tag["values"]]
write(mineable, tag)

# --- Recipes ----------------------------------------------------------------------------------------------------------


def recipe(name, pattern, key, unlocked_by):
    write(DATA / f"recipe/{name}.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pattern, "key": key, "result": {"id": f"dfworlds:{name}", "count": 1}})
    write(DATA / f"advancement/recipes/{name}.json", {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_ingredient": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": unlocked_by}]}},
            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": f"dfworlds:{name}"}}},
        "requirements": [["has_the_recipe", "has_ingredient"]],
        "rewards": {"recipes": [f"dfworlds:{name}"]}})


recipe("rune_chisel", ["  I", " G ", "S  "], {"I": "minecraft:iron_ingot", "G": "minecraft:gold_ingot", "S": "minecraft:stick"}, "minecraft:gold_ingot")
recipe("runestone", ["S", "S", "B"], {"S": "minecraft:stone", "B": "minecraft:polished_andesite"}, "dfworlds:rune_chisel")

lang = ASSETS / "lang/en_us.json"
write(lang, json.loads(lang.read_text()) | {"item.dfworlds.rune_chisel": "Rune Chisel", "item.dfworlds.rune_rubbing": "Rune Rubbing", "block.dfworlds.runestone": "Runestone"})

if len(sys.argv) > 1:
    sheet = Image.new("RGBA", (680, 420), (60, 60, 66, 255))
    big = font.resize((font.width * 9, font.height * 9), Image.NEAREST)
    sheet.paste(big, (20, 10), big)
    for n, name in enumerate(["item/rune_chisel", "item/rune_rubbing", "block/runestone"]):
        picture = Image.open(ASSETS / f"textures/{name}.png").resize((128, 128), Image.NEAREST)
        sheet.paste(picture, (20 + n * 150, 270), picture)
    sheet.save(sys.argv[1])
