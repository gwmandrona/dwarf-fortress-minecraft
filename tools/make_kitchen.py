#!/usr/bin/env python3
"""Writes everything about cooking and brewing that is data: pictures, models, recipes, loot, tags and names.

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
WOOD, CLAY, PALE, GREEN, GLASS, CRUST = (128, 84, 48), (150, 98, 70), (226, 222, 210), (110, 170, 70), (188, 214, 220), (206, 150, 84)
# What the game colors by what is in it.
FOOD = (214, 214, 214)

# --- Dishes: a plate or a bowl, and on it what the game colors --------------------------------------------------------


def bowl(i, color=CLAY):
    return i.shape(color, [(1, 7), (14, 7), (12, 12), (10, 14), (5, 14), (3, 12)])


def plate(i):
    return i.shape(PALE, [(7.5, 11.5, 7, 2.5)], edge=-0.4)


def nothing(i):
    return i


DISHES = {
    "stew": (bowl, lambda i: i.shape(FOOD, [(7.5, 7, 5.5, 2)]).shape((236, 236, 236), [(5, 5.5, 1.5, 1.5)]).shape((190, 190, 190), [(10, 6, 1.5, 1.5)])),
    "soup": (lambda i: bowl(i, (92, 104, 128)), lambda i: i.shape(FOOD, [(7.5, 7.5, 5.5, 1.5)], edge=-0.3)),
    "roast": (plate, lambda i: i.shape(FOOD, [(8.5, 7.5, 5, 4)]).shape((180, 180, 180), [2, (6, 6), (7, 9)], edge=-0.35)),
    "pie": (plate, lambda i: i.shape(FOOD, [(2, 9), (4, 5), (11, 5), (13, 9), (11, 12), (4, 12)])),
    "dumplings": (plate, lambda i: i.shape(FOOD, [(4.5, 9, 2.5, 2.5)]).shape(FOOD, [(10.5, 9, 2.5, 2.5)]).shape((232, 232, 232), [(7.5, 6, 2.5, 2.5)])),
    "salad": (lambda i: bowl(i, WOOD), lambda i: i.shape(FOOD, [(5, 6, 2.5, 2)]).shape((236, 236, 236), [(10, 6, 2.5, 2)])),
    "compote": (lambda i: i.shape(GLASS, [(2, 6), (13, 6), (11, 11), (4, 11)], edge=-0.35).shape(GLASS, [(6, 11), (9, 11), (11, 14), (4, 14)], edge=-0.35), lambda i: i.shape(FOOD, [(7.5, 6, 4.5, 2.5)])),
    "cake": (plate, lambda i: i.shape(FOOD, [(2, 6), (8, 3), (13, 5), (13, 11), (3, 11)])),
    "biscuits": (plate, lambda i: i.shape(FOOD, [(4.5, 9, 3, 2.5)]).shape(FOOD, [(10.5, 9, 3, 2.5)]).shape((234, 234, 234), [(7.5, 6, 3, 2.5)])),
}
# Bits on top that keep their own color.
TOPS = {
    "stew": lambda i: i.dots(GREEN, (7, 6), (12, 7), (3, 7)),
    "soup": lambda i: i.dots(GREEN, (6, 7), (9, 7), (10, 8)).line((150, 152, 160), (11, 6), (14, 2)),
    "roast": lambda i: i.shape(PALE, [2, (12, 5), (14, 3)], edge=-0.3).dots(GREEN, (3, 11), (4, 12), (12, 12)),
    "pie": lambda i: i.line(CRUST, (4, 7), (11, 7)).line(CRUST, (4, 10), (11, 10)).line(CRUST, (6, 6), (6, 11)).line(CRUST, (9, 6), (9, 11)),
    "dumplings": lambda i: i.dots(GREEN, (7, 5), (5, 8), (11, 8)),
    "salad": lambda i: i.shape(GREEN, [(7.5, 5, 1.5, 2)]).dots(GREEN, (3, 5), (12, 5), (13, 6)),
    "compote": lambda i: i.shape((250, 248, 240), [(7.5, 3.5, 1.5, 1.5)], edge=-0.2),
    "cake": lambda i: i.line((250, 246, 236), (3, 8), (12, 8)).dots((214, 60, 60), (8, 4), (8, 3)),
    "biscuits": lambda i: i.dots((90, 56, 36), (7, 5), (8, 6), (4, 9), (10, 9), (11, 8)),
}


def layered(name, layers, tinted):
    for n, layer in enumerate(layers):
        layer.save(ASSETS / f"textures/item/{name}_{n}.png")
    write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {f"layer{n}": f"dfworlds:item/{name}_{n}" for n in range(len(layers))}})
    return {"type": "minecraft:model", "model": f"dfworlds:item/{name}", "tints": [{"type": "minecraft:custom_model_data", "index": 0, "default": 0xC89058} if n == tinted else {"type": "minecraft:constant", "value": 0xFFFFFF} for n in range(len(layers))]}


sheet = []
cases = []
for name, (under, food) in DISHES.items():
    layers = [make(icons.Icon(name + str(n))).image for n, make in enumerate((under, food, TOPS[name]))]
    sheet.append(layers)
    cases.append({"when": name, "model": layered("meal_" + name, layers, 1)})
write(ASSETS / "items/meal.json", {"model": {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0, "cases": cases, "fallback": cases[0]["model"]}})

bottle = [icons.Icon("bottle").shape(GLASS, [(6, 2), (9, 2), (9, 6), (12, 9), (12, 14), (3, 14), (3, 9), (6, 6)], edge=-0.45).shape((150, 104, 62), [(6, 0), (9, 0), (9, 2), (6, 2)]).image,
          icons.Icon("liquid").shape(FOOD, [(5, 8), (10, 8), (11, 10), (11, 13), (4, 13), (4, 10)], edge=-0.25).image,
          icons.Icon("label").shape((224, 208, 168), [(5, 10), (10, 10), (10, 12), (5, 12)], edge=-0.3).image]
sheet.append(bottle)
write(ASSETS / "items/cask_drink.json", {"model": layered("cask_drink", bottle, 1)})

page = icons.Icon("cooks_page").shape((222, 206, 164), [(3, 1), (13, 2), (12, 14), (2, 13)], edge=-0.45, grain=0.09).line((110, 70, 50), (5, 4), (10, 4)).line((110, 70, 50), (5, 6), (8, 6)).shape((150, 90, 60), [(8, 10, 3, 1.6)], edge=-0.4).dots((176, 120, 90), (5, 12), (4, 11), (11, 7)).image
page.save(ASSETS / "textures/item/cooks_page.png")
write(ASSETS / "models/item/cooks_page.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "dfworlds:item/cooks_page"}})
write(ASSETS / "items/cooks_page.json", {"model": {"type": "minecraft:model", "model": "dfworlds:item/cooks_page"}})
sheet.append([page])

# --- Boons ------------------------------------------------------------------------------------------------------------

RED, GOLD, STEEL, BLUE = (206, 66, 58), (226, 184, 80), (186, 194, 204), (84, 150, 214)
BOONS = {
    "road": lambda i: i.shape((150, 98, 56), [(4, 1), (9, 1), (9, 9), (14, 11), (14, 14), (4, 14)]).line(GOLD, (5, 4), (8, 4)),
    "delve": lambda i: i.shape(WOOD, [3, (3, 14), (10, 5)]).shape(STEEL, [(4, 2), (10, 2), (14, 6), (14, 11), (11, 6), (4, 4)]),
    "chase": lambda i: i.shape(WOOD, [3, (4, 1), (10, 4), (12, 8), (10, 12), (4, 15)]).line((230, 226, 210), (4, 1), (4, 14)).line(STEEL, (2, 8), (14, 8)),
    "wall": lambda i: i.shape(RED, [(2, 4), (5, 2), (7, 4), (8, 4), (10, 2), (13, 4), (13, 8), (8, 14), (7, 14), (2, 8)]).dots((250, 220, 214), (4, 5), (5, 4)),
    "waves": lambda i: i.shape(BLUE, [(1, 9), (4, 4), (9, 3), (13, 6), (10, 6), (9, 9), (14, 10), (14, 14), (1, 14)]).line((224, 240, 250), (4, 6), (8, 4)),
    "watch": lambda i: i.shape((220, 216, 180), [(8, 8, 6.5, 6.5)]).shape((54, 58, 96), [(11, 6, 5, 5)]).dots((250, 250, 230), (11, 6), (13, 9)),
    "craft": lambda i: i.shape((244, 214, 110), [(7.5, 6, 5, 5)]).shape((150, 150, 160), [(5, 11), (10, 11), (9, 14), (6, 14)]),
    "hearth": lambda i: i.shape((226, 104, 44), [(8, 1), (12, 7), (13, 11), (10, 14), (5, 14), (2, 11), (4, 6), (6, 7)]).shape((250, 210, 96), [(8, 8), (10, 11), (9, 13), (6, 13), (6, 10)], edge=-0.1),
}
(ASSETS / "textures/mob_effect").mkdir(exist_ok=True)
for name, make in BOONS.items():
    small, image = make(icons.Icon("boon" + name)).image, Image.new("RGBA", (18, 18), (0, 0, 0, 0))
    image.paste(small, (1, 1))
    image.save(ASSETS / f"textures/mob_effect/boon_{name}.png")
    sheet.append([small])

# --- Blocks -----------------------------------------------------------------------------------------------------------


def surface(name, color, paint):
    dice, image = random.Random(name), Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            image.putpixel((x, y), icons.tone(color, paint(x, y) + dice.uniform(-0.06, 0.06)) + (255,))
    image.save(ASSETS / f"textures/block/{name}.png")
    sheet.append([image])
    return image


COPPER = (196, 112, 74)
surface("cooking_pot", COPPER, lambda x, y: -0.35 if y in (3, 15) else 0.3 if y == 4 else 0.22 - abs(x - 6) * 0.05 + ((x * 5 + y * 3) % 11 == 0) * -0.15)
surface("cooking_pot_inside", (92, 52, 40), lambda x, y: -0.2 * (y / 16))
surface("cooking_pot_food", (176, 112, 58), lambda x, y: 0.35 if (x * 7 + y * 5) % 13 == 0 else -0.25 if (x * 3 + y * 11) % 17 == 0 else 0)
staves = surface("cask_side", (142, 94, 52), lambda x, y: -0.4 if y % 4 == 3 else 0.08 - (y % 4) * 0.06)
for x in (2, 3, 12, 13):
    for y in range(16):
        staves.putpixel((x, y), icons.tone(COPPER, 0.15 if x in (2, 12) else -0.25) + (255,))
staves.save(ASSETS / "textures/block/cask_side.png")
surface("cask_end", (158, 108, 62), lambda x, y: -0.4 if x % 4 == 3 else 0.05 + (x % 4) * 0.04)
cloth = surface("feast_table_top", (232, 224, 206), lambda x, y: -0.08 if (x + y) % 2 else 0)
for n in range(16):
    for at in (6, 9):
        cloth.putpixel((n, at), (176, 52, 48, 255))
    for at in (7, 8):
        cloth.putpixel((n, at), (206, 74, 64, 255) if n % 4 != 1 else (232, 196, 96, 255))
cloth.save(ASSETS / "textures/block/feast_table_top.png")
surface("feast_table_side", (232, 224, 206), lambda x, y: -0.35 if y == 3 else -0.05 * (x % 3))


def box(low, high, texture, only=None, **special):
    """The part of a texture follows from where the box is, as Minecraft does it."""
    faces = {f: {"texture": "#" + special.get(f, texture)} for f in ("north", "south", "east", "west", "up", "down") if only is None or f in only}
    return {"from": list(low), "to": list(high), "faces": faces}


def model(name, textures, elements, **more):
    write(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/block"} | more | {"textures": {k: v if ":" in v else f"dfworlds:block/{v}" for k, v in textures.items()}, "elements": elements})


SIDES = ("north", "south", "east", "west")
logs = [box((1, 0, 3), (15, 3, 6), "log"), box((1, 0, 10), (15, 3, 13), "log"), box((3, 0.5, 1), (6, 3.5, 15), "log"), box((10, 0.5, 1), (13, 3.5, 15), "log")]
pot = [box((3, 5, 3), (13, 6, 13), "pot"),
       box((2, 6, 2), (14, 12, 4), "pot", south="inside"), box((2, 6, 12), (14, 12, 14), "pot", north="inside"), box((2, 6, 4), (4, 12, 12), "pot", ("east", "west", "up"), east="inside"), box((12, 6, 4), (14, 12, 12), "pot", ("east", "west", "up"), west="inside"),
       box((1, 12, 1), (15, 14, 3), "pot"), box((1, 12, 13), (15, 14, 15), "pot"), box((1, 12, 3), (3, 14, 13), "pot"), box((13, 12, 3), (15, 14, 13), "pot"),
       box((3, 3, 3), (4, 5, 4), "pot"), box((12, 3, 3), (13, 5, 4), "pot"), box((3, 3, 12), (4, 5, 13), "pot"), box((12, 3, 12), (13, 5, 13), "pot"),
       box((0, 9, 6), (2, 11, 10), "pot"), box((14, 9, 6), (16, 11, 10), "pot")]
food = [box((3, 10.5, 3), (13, 11, 13), "food", ("up",))]
flame = lambda axis: {"from": [2.5, 1, 8], "to": [13.5, 9, 8], "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": axis}, "shade": False, "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#fire"} for f in ("north", "south")}}
skin = {"pot": "cooking_pot", "inside": "cooking_pot_inside", "food": "cooking_pot_food", "particle": "cooking_pot"}
model("cooking_pot", skin | {"log": "minecraft:block/campfire_log"}, logs + pot)
model("cooking_pot_lit", skin | {"log": "minecraft:block/campfire_log_lit", "fire": "minecraft:block/campfire_fire"}, logs + pot + food + [flame(45), flame(-45)])
write(ASSETS / "blockstates/cooking_pot.json", {"variants": {"lit=false": {"model": "dfworlds:block/cooking_pot"}, "lit=true": {"model": "dfworlds:block/cooking_pot_lit"}}})

ends = {"north": "end", "south": "end"}


def round_side(low, high):
    """Lying along z, so the staves run along it."""
    element = box(low, high, "side", **ends)
    (x, y, z), (X, Y, Z) = low, high
    for f, a, b in (("east", y, Y), ("west", y, Y), ("up", x, X), ("down", x, X)):
        element["faces"][f]["uv"] = [z, a, Z, b]
        if f in ("up", "down"):
            element["faces"][f]["rotation"] = 90
    return element


cask = [round_side((1, 4, 1), (15, 12, 15)), round_side((4, 1.5, 1), (12, 15, 15)), round_side((2.4, 2.6, 1.02), (13.6, 13.6, 14.98)),
        box((2, 0, 3), (14, 3, 5), "wood"), box((2, 0, 11), (14, 3, 13), "wood"), box((7, 4, 0), (9, 6, 1), "copper")]
barrel = {"side": "cask_side", "end": "cask_end", "wood": "minecraft:block/spruce_planks", "copper": "cooking_pot", "particle": "cask_side"}
model("cask", barrel, cask)
model("cask_sealed", barrel, cask + [box((7, 15, 7), (9, 15.8, 9), "wood"), box((7.5, 6, 0.2), (8.5, 7.5, 0.8), "copper")])
write(ASSETS / "blockstates/cask.json", {"variants": {f"facing={side},sealed={sealed}": {"model": "dfworlds:block/cask" + ("_sealed" if sealed == "true" else "")} | ({"y": turn} if turn else {})
                                                      for side, turn in (("north", 0), ("east", 90), ("south", 180), ("west", 270)) for sealed in ("false", "true")}})
legs = [box((x, 0, z), (x + 2, 12, z + 2), "wood", SIDES + ("down",)) for x in (1, 13) for z in (1, 13)]
model("feast_table", {"top": "feast_table_top", "side": "feast_table_side", "wood": "minecraft:block/spruce_planks", "particle": "feast_table_top"}, legs + [box((0, 12, 0), (16, 14, 16), "side", up="top", down="wood")])
write(ASSETS / "blockstates/feast_table.json", {"variants": {"": {"model": "dfworlds:block/feast_table"}}})
for name in ("cooking_pot", "cask", "feast_table"):
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"dfworlds:block/{name}"}})
    entry = {"type": "minecraft:item", "name": f"dfworlds:{name}"}
    if name == "cask":
        # Whoever moves a cask takes along what is in it.
        entry["modifier"] = {"type": "minecraft:copy_components", "include": ["dfworlds:cask", "minecraft:custom_name"], "source": "block_entity"}
    write(DATA / f"loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [entry], "condition": {"type": "minecraft:survives_explosion"}}]})
for tool, blocks in {"pickaxe": ["cooking_pot"], "axe": ["cask", "feast_table"]}.items():
    path = ROOT / f"data/minecraft/tags/block/mineable/{tool}.json"
    tag = json.loads(path.read_text())
    tag["values"] += [v for v in ("dfworlds:" + b for b in blocks) if v not in tag["values"]]
    write(path, tag)

# --- Recipes ----------------------------------------------------------------------------------------------------------


def recipe(name, unlocked_by, value):
    write(DATA / f"recipe/{name}.json", value | {"category": "misc", "result": {"id": f"dfworlds:{name}", "count": 1}})
    write(DATA / f"advancement/recipes/{name}.json", {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_ingredient": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": unlocked_by}]}},
            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": f"dfworlds:{name}"}}},
        "requirements": [["has_the_recipe", "has_ingredient"]],
        "rewards": {"recipes": [f"dfworlds:{name}"]}})


SHAPED, SHAPELESS = {"type": "minecraft:crafting_shaped"}, {"type": "minecraft:crafting_shapeless"}
recipe("cooking_pot", "minecraft:copper_ingot", SHAPED | {"pattern": ["C C", "CCC", " F "], "key": {"C": "minecraft:copper_ingot", "F": "minecraft:campfire"}})
recipe("cask", "minecraft:barrel", SHAPELESS | {"ingredients": ["minecraft:barrel", "minecraft:copper_ingot", "minecraft:copper_ingot"]})
recipe("feast_table", "dfworlds:cooking_pot", SHAPED | {"pattern": ["WWW", "PPP", "S S"], "key": {"W": "#minecraft:wool_carpets", "P": "#minecraft:planks", "S": "minecraft:stick"}})

lang = ASSETS / "lang/en_us.json"
write(lang, json.loads(lang.read_text()) | {
    "block.dfworlds.cooking_pot": "Cooking Pot", "block.dfworlds.cask": "Cask", "block.dfworlds.feast_table": "Feast Table",
    "item.dfworlds.meal": "Meal", "item.dfworlds.cask_drink": "Drink from a Cask", "item.dfworlds.cooks_page": "Cook's Page",
    "effect.dfworlds.boon_road": "Traveler's Legs", "effect.dfworlds.boon_delve": "Miner's Arms", "effect.dfworlds.boon_chase": "Hunter's Calm", "effect.dfworlds.boon_wall": "Full Heart",
    "effect.dfworlds.boon_waves": "Sea Legs", "effect.dfworlds.boon_watch": "Night Watch", "effect.dfworlds.boon_craft": "Clear Head", "effect.dfworlds.boon_hearth": "Warm Belly"})

if len(sys.argv) > 1:
    big = Image.new("RGBA", (8 * 110, 5 * 110), (60, 60, 66, 255))
    colors = [(200, 110, 60), (216, 160, 136), (170, 100, 70), (216, 180, 106), (232, 200, 150), (200, 74, 74), (216, 90, 110), (232, 190, 110), (216, 170, 90), (150, 60, 120)]
    for n, layers in enumerate(sheet):
        for k, layer in enumerate(layers):
            if len(layers) > 1 and k == 1:
                layer = Image.merge("RGBA", [c.point(lambda v, m=m: v * m // 255) for c, m in zip(layer.split()[:3], colors[n % 10])] + [layer.split()[3]])
            picture = layer.resize((96, 96), Image.NEAREST)
            big.paste(picture, (n % 8 * 110 + 7, n // 8 * 110 + 7), picture)
    big.save(sys.argv[1])
