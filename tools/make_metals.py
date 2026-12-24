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
    "pig": [(38, 30, 30), (74, 60, 58), (112, 93, 90), (150, 129, 124), (186, 166, 160)],
}
WOOD = [(40, 28, 12), (73, 52, 23), (104, 78, 38), (137, 104, 55), (160, 126, 70)]
TINT = {"bronze": 0xD49A4E, "steel": 0x8E9DB4, "adamantine": 0x5CD2EA}

# --- Pictures ----------------------------------------------------------------------------------------------------------

# M is metal and W is wood. Light falls from the upper left.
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


def draw(rows, metal, seed, rough=0.12, lighter=0):
    """Shades a shape: light on its upper left edge, dark on its lower right edge."""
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
            image.putpixel((x, y), (WOOD if kind == "W" else METALS[metal])[min(4, tone + lighter)] + (255,))
    return image


def long_spear(metal):
    """What is seen in the hand: twice as fine, pointing the other way."""
    size = 32
    rows = [["."] * size for _ in range(size)]
    for t in range(8, size):
        for d in (-1, 0, 1):
            if 0 <= t + d < size:
                rows[t][t + d] = "W"
    for y, line in enumerate(["MMM", "MMMMMM", "MMMMMMMM", ".MMMMMMM", ".MMMMMMM", ".MMMMMMMM", "..MMMMMMM", "...MMMMMM", ".....MMMM"]):
        for x, kind in enumerate(line):
            if kind == "M":
                rows[y][x] = "M"
    return draw(["".join(row) for row in rows], metal, 3)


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
    key = {"X": bar} | ({"#": "minecraft:stick"} if any("#" in row for row in pattern) else {})
    recipe(name, bar, {"type": "minecraft:crafting_shaped", "category": category, "key": key, "pattern": pattern, "result": result(made)})


GENERATED, HANDHELD = "minecraft:item/generated", "minecraft:item/handheld"
BARS = {"bronze": "bronze_ingot", "steel": "steel_ingot", "adamantine": "adamantine_wafer"}
TOOLS = {"sword": ["X", "X", "#"], "pickaxe": ["XXX", " # ", " # "], "axe": ["XX", "X#", " #"], "shovel": ["X", "#", "#"], "hoe": ["XX", " #", " #"],
    "spear": ["  X", " # ", "#  "]}
ARMOR = {"helmet": (["XXX", "X X"], "head"), "chestplate": (["X X", "XXX", "XXX"], "chest"), "leggings": (["XXX", "X X", "X X"], "leg"),
    "boots": (["X X", "X X"], "foot")}

for number, (name, title, metal, form) in enumerate([
        ("raw_tin", "Raw Tin", "tin", "lump"), ("tin_ingot", "Tin Ingot", "tin", "bar"), ("bronze_ingot", "Bronze Ingot", "bronze", "bar"),
        ("pig_iron", "Pig Iron", "pig", "bar"), ("steel_ingot", "Steel Ingot", "steel", "bar"), ("raw_adamantine", "Raw Adamantine", "adamantine", "lump"),
        ("adamantine_strand", "Adamantine Strand", "adamantine", "strand"), ("adamantine_wafer", "Adamantine Wafer", "adamantine", "wafer")]):
    picture("item", name, draw(shape(form), metal, number))
    item(name, title, GENERATED, texture="dfworlds:item/" + name)

picture("block", "tin_specks", ore("tin", 11, 34))
picture("block", "adamantine_specks", ore("adamantine", 7, 52))
block("tin_ore", "Tin Ore", over("minecraft:block/stone", "dfworlds:block/tin_specks"), "dfworlds:raw_tin", "stone")
block("deepslate_tin_ore", "Deepslate Tin Ore", over("minecraft:block/deepslate", "dfworlds:block/tin_specks"), "dfworlds:raw_tin", "stone")
block("adamantine_ore", "Adamantine Ore", over("minecraft:block/obsidian", "dfworlds:block/adamantine_specks"), "dfworlds:raw_adamantine", "diamond")

mix("bronze_ingot", "dfworlds:tin_ingot", ["minecraft:copper_ingot", "dfworlds:tin_ingot"], "dfworlds:bronze_ingot", 2)
mix("pig_iron", "#dfworlds:flux", ["minecraft:iron_ingot", "#minecraft:coals", "#dfworlds:flux"], "dfworlds:pig_iron")
mix("adamantine_wafer", "dfworlds:adamantine_strand", ["dfworlds:adamantine_strand"] * 3, "dfworlds:adamantine_wafer")
smelt("dfworlds:raw_tin", "dfworlds:tin_ingot", 0.7)
smelt("dfworlds:pig_iron", "dfworlds:steel_ingot", 0.7)
smelt("dfworlds:raw_adamantine", "dfworlds:adamantine_strand", 2)
# The stones that Dwarf Fortress calls flux: chalk and marble, and limestone and dolomite.
tag("dfworlds:item/flux", "minecraft:calcite", "minecraft:dripstone_block")

metalwork = []
for metal, bar in BARS.items():
    title, bar = metal.capitalize(), "dfworlds:" + bar
    materials = f"{metal}_tool_materials"
    tag("dfworlds:item/" + materials, bar)
    tag("c:item/ingots", bar)
    picture("block", metal + "_block", plate(metal, 5))
    block(metal + "_block", f"Block of {title}", {"parent": "minecraft:block/cube_all", "textures": {"all": f"dfworlds:block/{metal}_block"}}, None,
        "diamond" if metal == "adamantine" else "stone")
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
    spear = f"{metal}_spear"
    picture("item", spear + "_in_hand", long_spear(metal))
    write(ASSETS / f"models/item/{spear}_in_hand.json", {"parent": "minecraft:item/spear_in_hand", "textures": {"layer0": f"dfworlds:item/{spear}_in_hand"}})
    write(ASSETS / f"items/{spear}.json", {"model": {"type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": {"type": "minecraft:model", "model": "dfworlds:item/" + spear}}],
        "fallback": {"type": "minecraft:model", "model": f"dfworlds:item/{spear}_in_hand"}}, "swap_animation_scale": 1.95})
    for piece, (pattern, where) in ARMOR.items():
        name = f"{metal}_{piece}"
        item(name, f"{title} {piece.capitalize()}", "minecraft:item/iron_" + piece, tint=TINT[metal] - (1 << 24))
        shaped(name, "#dfworlds:" + materials, pattern, "dfworlds:" + name)
        tag(f"minecraft:item/{where}_armor", "dfworlds:" + name)
        metalwork.append("dfworlds:" + name)
    layer = [{"texture": "minecraft:iron", "dyeable": {"color_when_undyed": TINT[metal] - (1 << 24)}}]
    write(ASSETS / f"equipment/{metal}.json", {"layers": {"humanoid": layer, "humanoid_baby": layer, "humanoid_leggings": layer}})

tag("c:item/ingots", "dfworlds:tin_ingot")
tag("c:item/raw_materials", "dfworlds:raw_tin", "dfworlds:raw_adamantine")
for kind in "item", "block":
    tag(f"c:{kind}/ores", "dfworlds:tin_ore", "dfworlds:deepslate_tin_ore", "dfworlds:adamantine_ore")
# Whatever a metalsmith makes better or worse.
for metal in "copper", "iron", "golden", "diamond", "netherite":
    metalwork += [f"minecraft:{metal}_{thing}" for thing in list(TOOLS) + list(ARMOR)]
tag("dfworlds:item/metalwork", *metalwork, "minecraft:mace", "minecraft:shield", "minecraft:shears", "minecraft:crossbow")

for which, values in tags.items():
    space, path = which.split(":")
    write(DATA / space / "tags" / (path + ".json"), {"values": values})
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
others = {key: text for key, text in json.loads(lang.read_text()).items() if not key.startswith(("item.dfworlds.", "block.dfworlds."))}
write(lang, others | names)
