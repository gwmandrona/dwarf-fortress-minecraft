#!/usr/bin/env python3
"""Writes everything about the mod's metals that is data: pictures, models, recipes, loot tables, tags and names.

The pictures are drawn here, so none of them is taken from Minecraft. Worn armor and armor icons have no pictures of their
own: they tint Minecraft's iron armor in the game. The result is the same on every run. Needs Pillow.
"""
import json
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/dfworlds"
DATA = ROOT / "data"

# From dark to light, as red, green and blue.
METALS = {
    "bronze": [(64, 36, 14), (112, 68, 26), (164, 106, 42), (205, 148, 66), (240, 198, 112)],
    "steel": [(30, 34, 42), (62, 70, 84), (104, 116, 134), (150, 163, 181), (208, 219, 232)],
    "adamantine": [(8, 42, 66), (14, 88, 124), (30, 146, 184), (86, 204, 228), (196, 246, 252)],
    "tin": [(66, 70, 72), (116, 122, 124), (164, 171, 172), (202, 208, 207), (240, 244, 242)],
    "silver": [(74, 82, 100), (128, 140, 162), (182, 194, 212), (220, 229, 241), (252, 254, 255)],
    "platinum": [(52, 62, 58), (96, 112, 104), (146, 164, 152), (192, 208, 194), (232, 244, 230)],
    "zinc": [(48, 64, 82), (86, 110, 134), (128, 156, 182), (170, 196, 216), (214, 232, 244)],
    "nickel": [(66, 64, 38), (112, 108, 70), (158, 153, 108), (198, 193, 150), (232, 228, 196)],
    "bismuth": [(70, 34, 86), (128, 70, 140), (178, 118, 186), (120, 190, 200), (240, 206, 130)],
    "lead": [(24, 26, 38), (46, 50, 68), (72, 77, 100), (102, 108, 134), (144, 150, 176)],
    "iron": [(54, 54, 54), (106, 106, 106), (168, 168, 168), (212, 212, 212), (250, 250, 250)],
    # Alloys get their color in the game, so these are only light and shade.
    "alloy": [(74, 74, 74), (128, 128, 128), (180, 180, 180), (222, 222, 222), (255, 255, 255)],
    "pig": [(38, 30, 30), (74, 60, 58), (112, 93, 90), (150, 129, 124), (186, 166, 160)],
}
CHAIN = [(28, 30, 36), (52, 56, 64), (84, 88, 98), (120, 126, 138), (160, 166, 178)]
WOOD = [(40, 28, 12), (73, 52, 23), (104, 78, 38), (137, 104, 55), (160, 126, 70)]
TINT = {"bronze": 0xD49A4E, "steel": 0x8E9DB4, "adamantine": 0x5CD2EA, "silver": 0xE4EAF2, "platinum": 0xBFCDBC}

# --- Pictures ----------------------------------------------------------------------------------------------------------

# M is metal, W is wood and C a chain. Light falls from the upper left.
SHAPES = {
    "sword": """
.............MMM
............MMMM
...........MMMM.
..........MMMM..
.........MMMM...
........MMMM....
.......MMMM.....
.MM...MMMM......
.MMM.MMMM.......
..MMMMMM........
...MMMM.........
...WMMMM........
..WWWMMMM.......
MWWW...MM.......
MMW.............
MMM.............""",
    "pickaxe": """
................
....MMMMMM......
...MMMMMMMMMW...
....MM..MMMWWW..
.........WWWMMM.
........WWW.MMM.
.......WWW..MMMM
......WWW....MMM
.....WWW.....MMM
....WWW......MMM
...WWW.......MM.
..WWW...........
.WWW............
WWW.............
WW..............
................""",
    "axe": """
................
......MMM.......
.....MMMMM.WW...
....MMMMMMWWW...
....MMMMMWWW....
....MMMMWWWMM...
.....MMWWWMMM...
......WWWMMMM...
.....WWW.MMM....
....WWW...M.....
...WWW..........
..WWW...........
.WWW............
WWW.............
WW..............
................""",
    "shovel": """
................
..........MMMM..
.........MMMMMM.
........MMMMMMM.
........MMMMMMM.
........MMMMMM..
........WMMMM...
.......WWWM.....
......WWW.......
.....WWW........
....WWW.........
...WWW..........
..WWW...........
.WWW............
WWW.............
WW..............""",
    "hoe": """
................
.....MMMMMM.....
....MMMMMMMMWW..
....MMMM.MMWWW..
.........WWWM...
........WWW.....
.......WWW......
......WWW.......
.....WWW........
....WWW.........
...WWW..........
..WWW...........
.WWW............
WWW.............
WW..............
................""",
    "dagger": """
................
................
................
...........MM...
..........MMM...
.........MMM....
........MMM.....
....M..MMM......
....MMMMM.......
.....MMM........
.....WMMM.......
....WWW.MM......
...WWW..........
...MM...........
................
................""",
    "greatsword": """
............MMMM
...........MMMMM
..........MMMMMM
.........MMMMMM.
........MMMMMM..
.......MMMMMM...
......MMMMMM....
.MM..MMMMMM.....
.MMMMMMMMM......
..MMMMMMM.......
...MMMMM........
...WMMMMM.......
..WWWMMMMM......
.WWW...MMM......
MWW.............
MM..............""",
    "war_hammer": """
................
.......MMM......
......MMMMM.....
.....MMMMMMM....
....MMMMMMMMM...
.....MMMMMMMMM..
......MMMMMMMMM.
.......MMMMMMMM.
......WWWMMMMM..
.....WWW..MMM...
....WWW....M....
...WWW..........
..WWW...........
.WWW............
WWW.............
WW..............""",
    "halberd": """
.............MMM
....MMM.....MMM.
...MMMMM...MMM..
..MMMMMMMWMMM...
..MMMMMMWWWM....
..MMMMMWWWM.....
...MMMWWWMMM....
.....WWWMMMMM...
....WWWM.MMM....
...WWW....M.....
..WWW...........
..WW............
.WWW............
WWW.............
WW..............
................""",
    "flail": """
..........M.M...
.........MMMMM..
....CC..MMMMMMM.
...C..C..MMMMM..
..C....C.MMMMMM.
..C.....CMMMMM..
..CC.....M.MMM..
...W.......M....
..WWW...........
...WWW..........
....WWW.........
.....WWW........
......WWW.......
.......WWW......
........WWW.....
.........WW.....""",
    "spear": """
.............MMM
..........MMMMMM
.........MMMMMMM
........MMMMMMM.
........MMMMMM..
........MMMMM...
.......WMMMM....
......WWWM......
.....WWW........
....WWW.........
...WWW..........
..WWW...........
.WWW............
WWW.............
WW..............
................""",
    "bar": """
................
................
................
..........MMM...
.......MMMMMMM..
....MMMMMMMMMMM.
..MMMMMMMMMMMMMM
.MMMMMMMMMMMMMMM
MMMMMMMMMMMMMMMM
MMMMMMMMMMMMMM..
MMMMMMMMMMM.....
MMMMMMMM........
.MMMMM..........
..MM............
................
................""",
    "wafer": """
................
................
................
........MM......
......MMMMMM....
....MMMMMMMMMM..
..MMMMMMMMMMMMMM
MMMMMMMMMMMMMMMM
MMMMMMMMMMMMMM..
..MMMMMMMMMM....
....MMMMMM......
......MM........
................
................
................
................""",
    "lump": """
................
................
.....MMMM.......
...MMMMMMMM.....
..MMMMMMMMMM....
..MMMMMMMMMMMM..
.MMMMMMMMMMMMMM.
.MMMMMMMMMMMMMM.
..MMMMMMMMMMMMMM
.MMMMMMMMMMMMMMM
.MMMMMMMMMMMMMM.
..MMMMMMMMMMMM..
....MMMMMMMM....
......MMMM......
................
................""",
    "strand": """
................
...........MM...
..MM.....MMM....
...MM...MM...M..
....MM.MM...MM..
.....MMM...MM...
..M...MM..MM....
..MM..MMMMM.....
...MMMMMM.......
.....MMMM..MM...
....MM.MMMMM....
...MM...MMM.....
..MM.....MMM....
.MM........MM...
................
................""",
}


def shape(name):
    return SHAPES[name].strip().split("\n")


def draw(rows, metal, seed, rough=0.12, lighter=0, only="MWC"):
    """Shades a shape: light on its upper left edge, dark on its lower right edge. Can leave out some of what it is made of."""
    rng = random.Random(seed)
    size = len(rows)
    image = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    def at(x, y):
        return rows[y][x] if 0 <= x < size and 0 <= y < size else "."
    for y in range(size):
        for x in range(size):
            kind = at(x, y)
            if kind == ".":
                continue
            below, above = (at(x, y + 1) == ".") + (at(x + 1, y) == "."), (at(x, y - 1) == ".") + (at(x - 1, y) == ".")
            tone = 2
            if below:
                tone = 0 if below == 2 or kind == "W" else 1
            elif above:
                tone = 4 if above == 2 else 3
            elif rng.random() < rough:
                tone = 3
            if kind not in only:
                continue
            image.putpixel((x, y), ({"W": WOOD, "C": CHAIN}.get(kind) or METALS[metal])[min(4, tone + lighter)] + (255,))
    return image


def grid(size):
    return [["."] * size for _ in range(size)]


def across(rows, start, end, half, kind):
    """A diagonal bar from the lower left. Both ends are counted in steps from there."""
    size = len(rows)
    for y in range(size):
        for x in range(size):
            along, off = (x + size - 1 - y) / 2, x - (size - 1 - y)
            if start <= along <= end and abs(off) <= half(along):
                rows[y][x] = kind


def in_hand(tool):
    """The large weapons as they are seen in the hand: twice as fine."""
    size = 32
    rows = grid(size)

    def at(along, off, kind):
        x, y = round(along + off / 2), round(size - 1 - along + off / 2)
        if 0 <= x < size and 0 <= y < size:
            rows[y][x] = kind
    if tool == "greatsword":
        across(rows, 1, 9, lambda a: 1, "W")
        across(rows, 9, 31, lambda a: 4 if a < 27 else (31 - a) * 1.1, "M")
        across(rows, 9, 10.5, lambda a: 13, "M")
        across(rows, 0, 1.5, lambda a: 2, "M")
    elif tool == "halberd":
        across(rows, 0, 27, lambda a: 1, "W")
        across(rows, 25, 31, lambda a: (31 - a) * 0.6, "M")
        for a in range(17 * 2, 26 * 2):
            step = a / 2
            reach = 13 - abs(step - 21.5) * 1.0
            for off in range(2, int(reach) + 1):
                at(step, -off, "M")
            for off in range(2, int(8 - abs(step - 21.5) * 3) + 1):
                at(step, off, "M")
    elif tool == "war_hammer":
        across(rows, 0, 26, lambda a: 1, "W")
        across(rows, 18, 25, lambda a: 15, "M")
        across(rows, 25, 27, lambda a: 2, "M")
    else:
        # The ball hangs from the upper end of the handle.
        across(rows, 0, 19, lambda a: 1, "W")
        across(rows, 18, 20, lambda a: 2, "M")
        for x, y in ((20, 10), (21, 10), (22, 11), (23, 11), (24, 12), (24, 13), (25, 14), (25, 15)):
            rows[y][x] = "C"
        for y in range(size):
            for x in range(size):
                dx, dy = x - 25, y - 20
                if dx * dx + dy * dy <= 17 or (abs(dx) + abs(dy) <= 7 and (dx == 0 or dy == 0 or abs(dx) == abs(dy) == 3)):
                    rows[y][x] = "M"
    return ["".join(row) for row in rows]


def long_spear():
    """What is seen in the hand: twice as fine, pointing the other way."""
    size = 32
    rows = grid(size)
    for t in range(8, size):
        for d in (-1, 0, 1):
            if 0 <= t + d < size:
                rows[t][t + d] = "W"
    for y, line in enumerate(["MMM", "MMMMMM", "MMMMMMMM", ".MMMMMMM", ".MMMMMMM", ".MMMMMMMM", "..MMMMMMM", "...MMMMMM", ".....MMMM"]):
        for x, kind in enumerate(line):
            if kind == "M":
                rows[y][x] = "M"
    return ["".join(row) for row in rows]


def ore(metal, seed, veins):
    """Specks of metal on nothing, to be laid over a rock."""
    rng = random.Random(seed)
    cells = set()
    while len(cells) < veins:
        x, y = rng.randrange(1, 14), rng.randrange(1, 15)
        for _ in range(rng.randrange(3, 7)):
            cells.add((x, y))
            x, y = max(1, min(14, x + rng.choice((-1, 0, 1)))), max(1, min(14, y + rng.choice((-1, 0, 1))))
    return draw(["".join("M" if (x, y) in cells else "." for x in range(16)) for y in range(16)], metal, seed, 0.4, 1)


def plate(metal, seed):
    """A block of beaten plates with rivets."""
    rng = random.Random(seed)
    colors = METALS[metal]
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            row = y % 8
            seam = (x + (4 if y >= 8 else 0)) % 8 == 7 or row == 7
            light = row == 0 or (x + (4 if y >= 8 else 0)) % 8 == 0
            tone = 1 if seam else 4 if light and row == 0 else 3 if light or rng.random() < 0.16 else 2
            low, high = colors[tone], colors[min(4, tone + 1)]
            image.putpixel((x, y), tuple((a * 3 + b) // 4 for a, b in zip(low, high)) + (255,))
    return image


def picture(kind, name, image):
    path = ASSETS / "textures" / kind / (name + ".png")
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


# --- Data --------------------------------------------------------------------------------------------------------------

names = {}
tags = {}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t") + "\n")


def tag(which, *values):
    """Adds to a tag such as "minecraft:item/swords"."""
    tags.setdefault(which, []).extend(values)


def item(name, title, model, tint=None, texture=None):
    names["item.dfworlds." + name] = title
    if texture:
        write(ASSETS / f"models/item/{name}.json", {"parent": model, "textures": {"layer0": texture}})
        model = "dfworlds:item/" + name
    shown = {"type": "minecraft:model", "model": model}
    if tint is not None:
        shown["tints"] = [{"type": "minecraft:constant", "value": tint}]
    write(ASSETS / f"items/{name}.json", {"model": shown})


def block(name, title, model, loot, level):
    names["block.dfworlds." + name] = title
    write(ASSETS / f"blockstates/{name}.json", {"variants": {"": {"model": "dfworlds:block/" + name}}})
    write(ASSETS / f"models/block/{name}.json", model)
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": "dfworlds:block/" + name}})
    itself = {"type": "minecraft:item", "name": "dfworlds:" + name}
    if loot:
        # As for Minecraft's own ores: itself with silk touch, else raw metal, and more of it with fortune.
        entry = {"type": "minecraft:alternatives", "children": [
            itself | {"condition": "minecraft:tool/can_silk_touch"},
            {"type": "minecraft:item", "name": loot, "modifier": [
                {"type": "minecraft:apply_bonus", "enchantment": "minecraft:fortune", "formula": "minecraft:ore_drops"},
                {"type": "minecraft:explosion_decay"}]}]}
        pool = {"rolls": 1, "entries": [entry]}
    else:
        pool = {"rolls": 1, "entries": [itself], "condition": {"type": "minecraft:survives_explosion"}}
    write(DATA / f"dfworlds/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [pool]})
    tag("minecraft:block/mineable/pickaxe", "dfworlds:" + name)
    tag(f"minecraft:block/needs_{level}_tool", "dfworlds:" + name)


def over(rock, specks):
    """The model of an ore: a rock, and specks on top of it."""
    sides = ["down", "up", "north", "south", "west", "east"]

    def cube(texture):
        return {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {side: {"texture": texture, "cullface": side} for side in sides}}
    return {"parent": "minecraft:block/block", "textures": {"particle": rock, "rock": rock, "specks": specks}, "elements": [cube("#rock"), cube("#specks")]}


def recipe(name, unlocked_by, value):
    """A recipe, and what shows it in the recipe book: having one of its ingredients."""
    write(DATA / f"dfworlds/recipe/{name}.json", value)
    write(DATA / f"dfworlds/advancement/recipes/{name}.json", {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_ingredient": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": unlocked_by}]}},
            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": "dfworlds:" + name}}},
        "requirements": [["has_the_recipe", "has_ingredient"]],
        "rewards": {"recipes": ["dfworlds:" + name]}})


def held(size):
    """How a large weapon is held: like a tool, but bigger, with the hand near the end of the handle."""
    up = 3.2 + (size - 1) * 7
    # In front of the eyes it is only a little bigger and further away, or it would hide half of what is there.
    near, far = round(0.68 * size ** 0.5, 3), [1.13, 3.2 + (size - 1) * 1.5, round(1.13 - (size - 1) * 4, 2)]
    return {"parent": "minecraft:item/generated", "display": {
        "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, up + 1, 0.5 + size], "scale": [size, size, 1]},
        "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, up + 1, 0.5 + size], "scale": [size, size, 1]},
        "firstperson_righthand": {"rotation": [0, -90, 25], "translation": far, "scale": [near, near, 0.68]},
        "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": far, "scale": [near, near, 0.68]}}}


def result(name, count=1):
    return {"id": name} | ({"count": count} if count > 1 else {})


def mix(name, unlocked_by, ingredients, made, count=1):
    recipe(name, unlocked_by, {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": ingredients, "result": result(made, count)})


def smelt(source, made, experience):
    short = made.split(":")[1]
    for kind, ticks in ("smelting", 200), ("blasting", 100):
        recipe(f"{short}_from_{kind}", source, {"type": "minecraft:" + kind, "category": "misc", "ingredient": source, "result": result(made),
            "cookingtime": ticks, "experience": experience})


def shaped(name, bar, pattern, made, category="equipment"):
    key = {"X": bar} | {sign: what for sign, what in (("#", "minecraft:stick"), ("C", "minecraft:iron_chain")) if any(sign in row for row in pattern)}
    recipe(name, bar, {"type": "minecraft:crafting_shaped", "category": category, "key": key, "pattern": pattern, "result": result(made)})


GENERATED, HANDHELD = "minecraft:item/generated", "minecraft:item/handheld"
BARS = {"bronze": "bronze_ingot", "silver": "silver_ingot", "platinum": "platinum_ingot", "steel": "steel_ingot", "adamantine": "adamantine_wafer"}
TOOLS = {"sword": ["X", "X", "#"], "pickaxe": ["XXX", " # ", " # "], "axe": ["XX", "X#", " #"], "shovel": ["X", "#", "#"], "hoe": ["XX", " #", " #"],
    "spear": ["  X", " # ", "#  "]}
# Those that the mod adds, also for iron. C is a chain.
WEAPONS = {"dagger": ["X", "#"], "greatsword": [" X ", " X ", "X#X"], "war_hammer": ["XXX", "X#X", " # "], "halberd": [" XX", " #X", "#  "], "flail": ["#CX", "# X"]}
LARGE = {"greatsword": 1.5, "halberd": 1.75, "war_hammer": 1.25, "flail": 1.25}
ARMOR = {"helmet": (["XXX", "X X"], "head"), "chestplate": (["X X", "XXX", "XXX"], "chest"), "leggings": (["XXX", "X X", "X X"], "leg"),
    "boots": (["X X", "X X"], "foot")}

for number, (name, title, metal, form) in enumerate([
        ("raw_tin", "Raw Tin", "tin", "lump"), ("tin_ingot", "Tin Ingot", "tin", "bar"), ("bronze_ingot", "Bronze Ingot", "bronze", "bar"),
        ("pig_iron", "Pig Iron", "pig", "bar"), ("steel_ingot", "Steel Ingot", "steel", "bar"), ("raw_adamantine", "Raw Adamantine", "adamantine", "lump"),
        ("adamantine_strand", "Adamantine Strand", "adamantine", "strand"), ("adamantine_wafer", "Adamantine Wafer", "adamantine", "wafer"),
        ("raw_zinc", "Raw Zinc", "zinc", "lump"), ("zinc_ingot", "Zinc Ingot", "zinc", "bar"), ("raw_nickel", "Raw Nickel", "nickel", "lump"), ("nickel_ingot", "Nickel Ingot", "nickel", "bar"),
        ("raw_bismuth", "Raw Bismuth", "bismuth", "lump"), ("bismuth_ingot", "Bismuth Ingot", "bismuth", "bar"), ("raw_silver", "Raw Silver", "silver", "lump"), ("silver_ingot", "Silver Ingot", "silver", "bar"),
        ("raw_lead", "Raw Lead", "lead", "lump"), ("lead_ingot", "Lead Ingot", "lead", "bar"), ("raw_platinum", "Raw Platinum", "platinum", "lump"), ("platinum_ingot", "Platinum Ingot", "platinum", "bar")]):
    picture("item", name, draw(shape(form), metal, number))
    item(name, title, GENERATED, texture="dfworlds:item/" + name)

picture("block", "tin_specks", ore("tin", 11, 34))
picture("block", "adamantine_specks", ore("adamantine", 7, 52))
block("tin_ore", "Tin Ore", over("minecraft:block/stone", "dfworlds:block/tin_specks"), "dfworlds:raw_tin", "stone")
block("deepslate_tin_ore", "Deepslate Tin Ore", over("minecraft:block/deepslate", "dfworlds:block/tin_specks"), "dfworlds:raw_tin", "stone")
block("adamantine_ore", "Adamantine Ore", over("minecraft:block/obsidian", "dfworlds:block/adamantine_specks"), "dfworlds:raw_adamantine", "diamond")

# Metal, blocks of ore in a picture, and the pick that it takes.
LATE = {"zinc": (30, "stone"), "nickel": (32, "stone"), "bismuth": (34, "iron"), "silver": (30, "iron"), "lead": (38, "stone"), "platinum": (24, "iron")}
for number, (metal, (veins, level)) in enumerate(LATE.items()):
    picture("block", metal + "_specks", ore(metal, 21 + number, veins))
    block(metal + "_ore", metal.capitalize() + " Ore", over("minecraft:block/stone", f"dfworlds:block/{metal}_specks"), f"dfworlds:raw_{metal}", level)
    block(f"deepslate_{metal}_ore", f"Deepslate {metal.capitalize()} Ore", over("minecraft:block/deepslate", f"dfworlds:block/{metal}_specks"), f"dfworlds:raw_{metal}", level)
    smelt(f"dfworlds:raw_{metal}", f"dfworlds:{metal}_ingot", 1 if level == "iron" else 0.7)
    tag("c:item/raw_materials", f"dfworlds:raw_{metal}")
    for kind in "item", "block":
        tag(f"c:{kind}/ores", f"dfworlds:{metal}_ore", f"dfworlds:deepslate_{metal}_ore")
    if metal not in BARS:
        tag("c:item/ingots", f"dfworlds:{metal}_ingot")

mix("bronze_ingot", "dfworlds:tin_ingot", ["minecraft:copper_ingot", "dfworlds:tin_ingot"], "dfworlds:bronze_ingot", 2)
mix("pig_iron", "#dfworlds:flux", ["minecraft:iron_ingot", "#minecraft:coals", "#dfworlds:flux"], "dfworlds:pig_iron")
mix("adamantine_wafer", "dfworlds:adamantine_strand", ["dfworlds:adamantine_strand"] * 3, "dfworlds:adamantine_wafer")
smelt("dfworlds:raw_tin", "dfworlds:tin_ingot", 0.7)
smelt("dfworlds:pig_iron", "dfworlds:steel_ingot", 0.7)
smelt("dfworlds:raw_adamantine", "dfworlds:adamantine_strand", 2)
# The stones that Dwarf Fortress calls flux: chalk and marble, and limestone and dolomite.
tag("dfworlds:item/flux", "minecraft:calcite", "minecraft:dripstone_block")

metalwork = []


def in_hand_or_not(name, tints=None):
    """An item that looks different in the hand than in a slot."""
    extra = {"tints": tints} if tints else {}
    return {"type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": {"type": "minecraft:model", "model": "dfworlds:item/" + name} | extra}],
        "fallback": {"type": "minecraft:model", "model": f"dfworlds:item/{name}_in_hand"} | extra}


def weapons(metal, title, bar):
    """The weapons that the mod adds, of one metal."""
    for tool, pattern in WEAPONS.items():
        name = f"{metal}_{tool}"
        picture("item", name, draw(shape(tool), metal, 1))
        item(name, f"{title} {tool.replace('_', ' ').title()}", HANDHELD, texture="dfworlds:item/" + name)
        shaped(name, bar, pattern, "dfworlds:" + name)
        # Everything that is good for a sword. The game takes what is in the tag of swords for something that sweeps.
        tag("minecraft:item/swords" if tool == "greatsword" else "minecraft:item/enchantable/melee_weapon", "dfworlds:" + name)
        if tool != "greatsword":
            tag("minecraft:item/enchantable/durability", "dfworlds:" + name)
        tag(f"dfworlds:item/{tool}s", "dfworlds:" + name)
        metalwork.append("dfworlds:" + name)
        if tool in LARGE:
            picture("item", name + "_in_hand", draw(in_hand(tool), metal, 3, 0.05))
            write(ASSETS / f"models/item/{name}_in_hand.json", {"parent": "dfworlds:item/large_" + tool, "textures": {"layer0": f"dfworlds:item/{name}_in_hand"}})
            write(ASSETS / f"items/{name}.json", {"model": in_hand_or_not(name)})


for tool, size in LARGE.items():
    write(ASSETS / f"models/item/large_{tool}.json", held(size))
weapons("iron", "Iron", "minecraft:iron_ingot")
for metal, bar in BARS.items():
    title, bar = metal.capitalize(), "dfworlds:" + bar
    materials = f"{metal}_tool_materials"
    tag("dfworlds:item/" + materials, bar)
    tag("c:item/ingots", bar)
    picture("block", metal + "_block", plate(metal, 5))
    block(metal + "_block", f"Block of {title}", {"parent": "minecraft:block/cube_all", "textures": {"all": f"dfworlds:block/{metal}_block"}}, None,
        "diamond" if metal == "adamantine" else "iron" if metal == "platinum" else "stone")
    tag("minecraft:block/beacon_base_blocks", f"dfworlds:{metal}_block")
    shaped(metal + "_block", bar, ["XXX"] * 3, f"dfworlds:{metal}_block", "building")
    mix(bar.split(":")[1] + "_from_block", f"dfworlds:{metal}_block", [f"dfworlds:{metal}_block"], bar, 9)
    for tool, pattern in TOOLS.items():
        name = f"{metal}_{tool}"
        picture("item", name, draw(shape(tool), metal, 1))
        item(name, f"{title} {tool.capitalize()}", GENERATED if tool == "spear" else HANDHELD, texture="dfworlds:item/" + name)
        shaped(name, "#dfworlds:" + materials, pattern, "dfworlds:" + name)
        tag(f"minecraft:item/{tool}s", "dfworlds:" + name)
        metalwork.append("dfworlds:" + name)
    weapons(metal, title, "#dfworlds:" + materials)
    spear = f"{metal}_spear"
    picture("item", spear + "_in_hand", draw(long_spear(), metal, 3))
    write(ASSETS / f"models/item/{spear}_in_hand.json", {"parent": "minecraft:item/spear_in_hand", "textures": {"layer0": f"dfworlds:item/{spear}_in_hand"}})
    write(ASSETS / f"items/{spear}.json", {"model": in_hand_or_not(spear), "swap_animation_scale": 1.95})
    for piece, (pattern, where) in ARMOR.items():
        name = f"{metal}_{piece}"
        item(name, f"{title} {piece.capitalize()}", "minecraft:item/iron_" + piece, tint=TINT[metal] - (1 << 24))
        shaped(name, "#dfworlds:" + materials, pattern, "dfworlds:" + name)
        tag(f"minecraft:item/{where}_armor", "dfworlds:" + name)
        metalwork.append("dfworlds:" + name)
    layer = [{"texture": "minecraft:iron", "dyeable": {"color_when_undyed": TINT[metal] - (1 << 24)}}]
    write(ASSETS / f"equipment/{metal}.json", {"layers": {"humanoid": layer, "humanoid_baby": layer, "humanoid_leggings": layer}})

# --- Alloys. The things stay what they are, and only look different: one picture for the metal, which takes the color, and one for the rest.
DYE = [{"type": "minecraft:dye", "default": -1}]


def alloy(thing, rows, parent, name=None):
    name = name or "alloy_" + thing
    layers = {"layer0": f"dfworlds:item/{name}"}
    picture("item", name, draw(rows, "alloy", 3 if len(rows) == 32 else 1, 0.05 if len(rows) == 32 else 0.12, only="M"))
    if any(kind in row for row in rows for kind in "WC"):
        picture("item", name + "_grip", draw(rows, "alloy", 1, only="WC"))
        layers["layer1"] = f"dfworlds:item/{name}_grip"
    write(ASSETS / f"models/item/{name}.json", {"parent": parent, "textures": layers})


alloy("bar", shape("bar"), GENERATED)
write(ASSETS / "items/alloy_bar.json", {"model": {"type": "minecraft:model", "model": "dfworlds:item/alloy_bar", "tints": DYE}})
for tool in list(TOOLS) + list(WEAPONS):
    alloy(tool, shape(tool), GENERATED if tool == "spear" else HANDHELD)
    if tool == "spear" or tool in LARGE:
        alloy(tool, long_spear() if tool == "spear" else in_hand(tool), "minecraft:item/spear_in_hand" if tool == "spear" else "dfworlds:item/large_" + tool, f"alloy_{tool}_in_hand")
        write(ASSETS / f"items/alloy_{tool}.json", {"model": in_hand_or_not("alloy_" + tool, DYE)} | ({"swap_animation_scale": 1.95} if tool == "spear" else {}))
    else:
        write(ASSETS / f"items/alloy_{tool}.json", {"model": {"type": "minecraft:model", "model": "dfworlds:item/alloy_" + tool, "tints": DYE}})
for piece in ARMOR:
    write(ASSETS / f"items/alloy_{piece}.json", {"model": {"type": "minecraft:model", "model": "minecraft:item/iron_" + piece, "tints": DYE}})
layer = [{"texture": "minecraft:iron", "dyeable": {"color_when_undyed": -1}}]
write(ASSETS / "equipment/alloy.json", {"layers": {"humanoid": layer, "humanoid_baby": layer, "humanoid_leggings": layer}})

# --- The crucible ------------------------------------------------------------------------------------------------------


def clay(seed, dark):
    """Burnt clay with an iron band."""
    rng = random.Random(seed)
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            band = not dark and y in (4, 5)
            tones = CHAIN if band else [(52, 32, 28), (74, 46, 38), (96, 60, 48), (116, 74, 58), (134, 90, 70)]
            tone = (3 if y == 4 else 1) if band else (0 if dark and rng.random() < 0.6 else 1) if dark or rng.random() < 0.2 else 3 if rng.random() < 0.18 else 2
            image.putpixel((x, y), tones[tone] + (255,))
    return image


def melt(hot):
    rng = random.Random(9)
    image = Image.new("RGBA", (16, 16))
    tones = [(196, 70, 16), (236, 116, 24), (252, 170, 48), (255, 216, 104)] if hot else METALS["steel"][1:]
    for y in range(16):
        for x in range(16):
            wave = (x * 3 + y * 5 + rng.randrange(6)) % 11
            image.putpixel((x, y), tones[0 if wave < 2 else 1 if wave < 6 else 2 if wave < 9 else 3] + (255,))
    return image


picture("block", "crucible", clay(4, False))
picture("block", "crucible_inside", clay(5, True))
picture("block", "crucible_molten", melt(True))
picture("block", "crucible_bars", melt(False))
names["block.dfworlds.crucible"] = "Crucible"


def box(a, b, texture, inside=None):
    return {"from": a, "to": b, "faces": {side: {"texture": inside if inside and side in ("up",) else texture} for side in ("down", "up", "north", "south", "west", "east")}}


pot = [box([3, 0, 3], [13, 2, 13], "#clay", "#inside"), box([2, 2, 2], [14, 12, 4], "#clay"), box([2, 2, 12], [14, 12, 14], "#clay"), box([2, 2, 4], [4, 12, 12], "#clay"), box([12, 2, 4], [14, 12, 12], "#clay"),
    box([0, 8, 6], [2, 10, 10], "#clay"), box([14, 8, 6], [16, 10, 10], "#clay")]
textures = {"particle": "dfworlds:block/crucible", "clay": "dfworlds:block/crucible", "inside": "dfworlds:block/crucible_inside"}
write(ASSETS / "models/block/crucible.json", {"parent": "minecraft:block/block", "textures": textures, "elements": pot})
for state in "bars", "molten":
    surface = {"from": [4, 2, 4], "to": [12, 9, 12], "faces": {"up": {"texture": "#melt"}}} | ({"light_emission": 13} if state == "molten" else {})
    write(ASSETS / f"models/block/crucible_{state}.json", {"parent": "minecraft:block/block", "textures": textures | {"melt": "dfworlds:block/crucible_" + state}, "elements": pot + [surface]})
write(ASSETS / "blockstates/crucible.json", {"variants": {
    "contents=" + state: {"model": "dfworlds:block/crucible" + ("" if state == "empty" else "_" + state)} for state in ("empty", "bars", "molten")}})
write(ASSETS / "items/crucible.json", {"model": {"type": "minecraft:model", "model": "dfworlds:block/crucible"}})
write(DATA / "dfworlds/loot_table/blocks/crucible.json", {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "dfworlds:crucible"}], "condition": {"type": "minecraft:survives_explosion"}}]})
tag("minecraft:block/mineable/pickaxe", "dfworlds:crucible")
shaped("crucible", "minecraft:brick", ["X X", "X X", "XXX"], "dfworlds:crucible", "misc")
# What is hot enough to melt metal, below it.
tag("dfworlds:block/melts_metal", "minecraft:lava", "minecraft:magma_block", "minecraft:fire", "minecraft:soul_fire", "#minecraft:campfires", "minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker")

tag("c:item/ingots", "dfworlds:tin_ingot")
tag("c:item/raw_materials", "dfworlds:raw_tin", "dfworlds:raw_adamantine")
for kind in "item", "block":
    tag(f"c:{kind}/ores", "dfworlds:tin_ore", "dfworlds:deepslate_tin_ore", "dfworlds:adamantine_ore")
# Whatever a metalsmith makes better or worse.
for metal in "copper", "iron", "golden", "diamond", "netherite":
    metalwork += [f"minecraft:{metal}_{thing}" for thing in list(TOOLS) + list(ARMOR)]
tag("dfworlds:item/metalwork", *metalwork, "minecraft:mace", "minecraft:shield", "minecraft:shears", "minecraft:crossbow")

# How weapons strike, for whatever is weak against one of the three.
tag("dfworlds:item/cutting", "#minecraft:swords", "#minecraft:axes", "#dfworlds:halberds")
tag("dfworlds:item/piercing", "#minecraft:spears", "minecraft:trident", "#dfworlds:daggers")
tag("dfworlds:item/crushing", "minecraft:mace", "#dfworlds:war_hammers", "#dfworlds:flails")

for which, values in tags.items():
    space, path = which.split(":")
    path = DATA / space / "tags" / (path + ".json")
    # Other tools write to some of the same tags.
    before = json.loads(path.read_text())["values"] if path.exists() else []
    write(path, {"values": before + [value for value in dict.fromkeys(values) if value not in before]})
# Dwarf Fortress's mark for a masterwork. Minecraft only has it in its thin fallback font. Fonts of all packs are put together.
SUN = ["...#...", ".#...#.", "..###..", "#.#.#.#", "..###..", ".#...#.", "...#..."]
glyph = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
for y, row in enumerate(SUN):
    for x, dot in enumerate(row):
        if dot == "#":
            glyph.putpixel((x, y), (255, 255, 255, 255))
picture("font", "marks", glyph)
write(ROOT / "assets/minecraft/font/default.json", {"providers": [
    {"type": "bitmap", "file": "dfworlds:font/marks.png", "ascent": 7, "height": 8, "chars": ["\u263c"], "filter": {"uniform": False}}]})
lang = ASSETS / "lang/en_us.json"
write(lang, json.loads(lang.read_text()) | names)
