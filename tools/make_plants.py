#!/usr/bin/env python3
"""Writes everything about the cavern plants that is data: pictures, models, recipes, loot tables, tags and names. It also
draws the skins of the animal peoples.

The pictures are drawn here, so none of them is taken from Minecraft. The result is the same on every run. Needs Pillow.
"""
import json
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/dfworlds"
DATA = ROOT / "data"
SKINS = ROOT.parent.parent / "client/resources/assets/dfworlds/textures/entity/tribe"


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t") + "\n")


def save(path, image):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


# --- Plants ------------------------------------------------------------------------------------------------------------

# Letters are colors of the plant, from its palette.
PLANTS = {
    "plump_helmet": ("Plump Helmet", {"a": (74, 26, 92), "b": (112, 44, 136), "c": (150, 76, 176), "d": (190, 128, 208), "s": (206, 192, 170), "t": (160, 144, 124)}, """
................
................
................
................
................
......bccb......
....bbcddccb....
...abccddcccb...
...abbccccccb...
...aabbbbbbba...
....aaattsaa....
......tss.......
......tss..bcb..
......tss.abbba.
.....ttsss..s...
.....ttsss..s..."""),
    "cave_wheat": ("Cave Wheat", {"a": (92, 88, 74), "b": (140, 134, 108), "c": (188, 180, 142), "d": (226, 220, 190)}, """
................
......d.........
..d..dcd....d...
.dcd.dcb...dcd..
.dcb.cdc.d.dcb..
.cdc.dcb.cdcdc..
.dcb..b.dcbdcb..
..b...b.cdc.b...
..b...b.dcb.b...
..a...b..b..b...
...b..b..b.b....
...b..a..b.b....
...a..b.b..a....
....b.b.b.b.....
....a.a.b.a.....
.....aaaaa......"""),
    "sweet_pod": ("Sweet Pod", {"a": (110, 34, 26), "b": (170, 58, 40), "c": (216, 104, 72), "d": (244, 168, 128), "s": (74, 92, 60), "t": (106, 128, 82)}, """
................
................
................
.......t........
......tst.......
..t..st.st..t...
.st..s...s..st..
.s..bcb..bcb.s..
bcb.bdcb.bdcbbb.
bdcbbccb.bccbdcb
bccbabba.abbaccb
abba.aa...aa.bba
.aa...s...s..aa.
..s...st.ts..s..
..st...sss..ts..
...sssssssss...."""),
    "pig_tail": ("Pig Tail", {"a": (118, 98, 92), "b": (166, 142, 130), "c": (208, 186, 170), "d": (236, 220, 206)}, """
................
...cdc..........
..cb.bd...cdc...
..c...c..cb.bd..
..bc.dc..c...c..
....bcb..bcc.c..
...cb......bcb..
..cb......cb....
..cb..cd..cb....
...bc.b.c..bc...
....bc.cb...bc..
.....cb.....cb..
.....cb....cb...
......bc..cb....
......abccba....
.......aaaa....."""),
    "dimple_cup": ("Dimple Cup", {"a": (18, 38, 104), "b": (32, 66, 158), "c": (62, 112, 208), "d": (128, 176, 240), "s": (190, 196, 206), "t": (140, 148, 164)}, """
................
................
................
................
..bccccb........
.bddccddb.......
.abcaacba.bccb..
..abbbba.bdccdb.
...atta..abaaba.
....ts....abba..
....ts.....ts...
.bcbts.....ts...
bdcdb.s...ts....
.aba.ts...ts....
..t..ts..ts.....
..s..tss.tss...."""),
    "quarry_bush": ("Quarry Bush", {"a": (52, 58, 54), "b": (82, 92, 82), "c": (118, 132, 112), "d": (164, 176, 148), "s": (70, 54, 44), "n": (150, 122, 84)}, """
................
................
......cd........
...cd.bc.cd.....
..cdcbcdcdbcd...
..bccdbccbcdc...
.cdbbcanbcbbcd..
.bcncbbcdcbcnb..
..bbcdcbcbbdcb..
.cdcbcbbcncbbcd.
.abcbbacbbbacba.
..aabbsabbasaa..
....asas.ass....
......ssss......
.......ss.......
......ssss......"""),
}

names = {}
for name, (title, palette, rows) in PLANTS.items():
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    lines = rows.strip().split("\n")
    assert len(lines) == 16 and all(len(line) == 16 for line in lines), name
    for y, line in enumerate(lines):
        for x, letter in enumerate(line):
            if letter != ".":
                image.putpixel((x, y), palette[letter] + (255,))
    save(ASSETS / f"textures/block/{name}.png", image)
    names["block.dfworlds." + name] = title
    write(ASSETS / f"blockstates/{name}.json", {"variants": {"": {"model": "dfworlds:block/" + name}}})
    write(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/cross", "textures": {"cross": "dfworlds:block/" + name}})
    write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "dfworlds:block/" + name}})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": "dfworlds:item/" + name}})
    write(DATA / f"dfworlds/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "dfworlds:" + name}], "condition": {"type": "minecraft:survives_explosion"}}]})


def mix(name, plant, amount, made, count):
    """What a plant is good for, and what shows it in the recipe book: having one."""
    write(DATA / f"dfworlds/recipe/{name}.json", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": ["dfworlds:" + plant] * amount,
        "result": {"id": made} | ({"count": count} if count > 1 else {})})
    write(DATA / f"dfworlds/advancement/recipes/{name}.json", {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_ingredient": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": "dfworlds:" + plant}]}},
            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": "dfworlds:" + name}}},
        "requirements": [["has_the_recipe", "has_ingredient"]],
        "rewards": {"recipes": ["dfworlds:" + name]}})


mix("bread_from_cave_wheat", "cave_wheat", 3, "minecraft:bread", 1)
mix("sugar_from_sweet_pod", "sweet_pod", 1, "minecraft:sugar", 2)
mix("string_from_pig_tail", "pig_tail", 1, "minecraft:string", 1)
mix("blue_dye_from_dimple_cup", "dimple_cup", 1, "minecraft:blue_dye", 1)
write(DATA / "dfworlds/tags/block/cavern_soil.json", {"values": ["#minecraft:dirt", "minecraft:moss_block", "minecraft:mycelium", "minecraft:podzol", "minecraft:mud",
    "minecraft:farmland", "minecraft:crimson_nylium", "minecraft:warped_nylium", "minecraft:grass_block"]})

lang = ASSETS / "lang/en_us.json"
write(lang, json.loads(lang.read_text()) | names)


# --- Skins of the animal peoples -----------------------------------------------------------------------------------------

# Laid out for Minecraft's illagers. Each box is where its texture begins, and its width, height and depth.
BOXES = {
    "head": (0, 0, 8, 10, 8), "nose": (24, 0, 2, 4, 2), "body": (16, 20, 8, 12, 6), "leg": (0, 22, 4, 12, 4),
    "arm": (40, 46, 4, 12, 4), "sleeve": (44, 22, 4, 8, 4), "folded": (40, 38, 8, 4, 4),
}
CLOTH = (0, 38, 8, 20, 6)


def sides(box):
    """Where the sides of a box are, as x, y, width and height."""
    u, v, w, h, d = box
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
            "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}


def shade(color, by):
    return tuple(max(0, min(255, round(c * by))) for c in color)


def skin(name, hide, belly, cloth, snout, coat, eyes, extra):
    """coat is one of fur, scales, feathers, plates and smooth. eyes is a color, or None for the blind."""
    rng = random.Random(name)
    image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))

    def put(x, y, color):
        image.putpixel((x, y), (*color, 255))

    def texture(x, y, color):
        if coat == "fur":
            return shade(color, rng.choice((0.82, 0.92, 1, 1, 1.1)))
        if coat == "scales":
            return shade(color, 0.78 if (x + y * 2) % 4 == 0 else rng.choice((0.95, 1, 1.08)))
        if coat == "feathers":
            return shade(color, 0.76 if y % 3 == 2 and x % 2 == y // 3 % 2 else rng.choice((0.94, 1, 1.06)))
        if coat == "plates":
            return shade(color, 0.6 if y % 4 == 3 else 1.25 if y % 4 == 0 and x % 4 == 1 else 1)
        return shade(color, rng.choice((0.95, 1, 1, 1.05)))

    for part, box in BOXES.items():
        for side, (x0, y0, w, h) in sides(box).items():
            for y in range(h):
                for x in range(w):
                    color = hide
                    if part == "nose":
                        color = snout
                    elif part == "body" and side == "front" and 1 <= x <= w - 2:
                        color = belly
                    elif part == "head" and side == "front" and y >= 7:
                        color = belly
                    elif part == "leg" and h == 12 and y >= 10 or part == "arm" and h == 12 and y >= 10:
                        color = shade(hide, 0.6)
                    # Darker towards the feet and the back.
                    put(x0 + x, y0 + y, shade(texture(x, y, color), (1.05 - 0.02 * y) * (0.88 if side in ("back", "bottom") else 1)))
    # A cloth around the hips, with a belt.
    for side, (x0, y0, w, h) in sides(CLOTH).items():
        if side in ("top", "bottom"):
            continue
        for y in range(9, 16 if side in ("front", "back") else 13):
            for x in range(w):
                if y == 15 and x % 3 == 1:
                    continue
                put(x0 + x, y0 + y, shade((96, 72, 48) if y == 9 else cloth, rng.choice((0.85, 0.95, 1, 1.05))))
    x0, y0, w, h = sides(BOXES["head"])["front"]
    if eyes:
        for x in (1, 6):
            for y in (4, 5):
                put(x0 + x, y0 + y, eyes)
                put(x0 + (x + 1 if x == 1 else x - 1), y0 + y, (14, 12, 14))
    else:
        # Where eyes would be there is only a dent in the skin.
        for x in (1, 2, 5, 6):
            put(x0 + x, y0 + 5, shade(hide, 0.75))
    extra(put, {part: sides(box) for part, box in BOXES.items()}, rng)
    save(SKINS / f"{name}.png", image)


def whiskers_and_ears(put, at, rng):
    for side, x in (("right", 5), ("left", 2)):
        x0, y0, _, _ = at["head"][side]
        for dx in range(-1, 2):
            for y in range(1, 4):
                put(x0 + x + dx, y0 + y, (214, 150, 150) if dx == 0 and y > 1 else (84, 66, 52))
    x0, y0, _, _ = at["head"]["front"]
    for x in (0, 7):
        put(x0 + x, y0 + 7, (236, 232, 224))
        put(x0 + x, y0 + 9, (236, 232, 224))
    for x in (3, 4):
        put(x0 + x, y0 + 9, (240, 232, 190))


def big_ears_and_wings(put, at, rng):
    for side in ("right", "left"):
        x0, y0, w, _ = at["head"][side]
        for y in range(0, 6):
            for x in range(2, 6):
                put(x0 + x, y0 + y, (176, 116, 112) if 2 < x < 5 and y > 0 else (38, 32, 38))
    for part in ("arm", "sleeve"):
        for side in ("back", "right"):
            x0, y0, w, h = at[part][side]
            for y in range(h):
                for x in range(w):
                    put(x0 + x, y0 + y, (112, 70, 74) if x % 3 else (58, 44, 50))


def beak_and_throat(put, at, rng):
    x0, y0, w, _ = at["head"]["front"]
    for x in range(w):
        for y in (7, 8, 9):
            put(x0 + x, y0 + y, shade((186, 92, 54), 1 - 0.08 * (y - 7)))
    for part in ("arm", "sleeve"):
        for x0, y0, w, h in at[part].values():
            for x in range(w):
                put(x0 + x, y0 + h - 1, (24, 26, 48))
                put(x0 + x, y0 + h - 3, (24, 26, 48))


def wide_mouth_and_spots(put, at, rng):
    x0, y0, w, _ = at["head"]["front"]
    for x in range(w):
        put(x0 + x, y0 + 7, (42, 58, 30))
    for part in ("head", "body", "arm", "leg"):
        for side in ("back", "left", "right"):
            x0, y0, w, h = at[part][side]
            for _ in range(w * h // 14):
                x, y = rng.randrange(w - 1), rng.randrange(h - 1)
                for dx, dy in ((0, 0), (1, 0), (0, 1)):
                    put(x0 + x + dx, y0 + y + dy, (50, 78, 40))


def feelers_and_eyes(put, at, rng):
    x0, y0, w, _ = at["head"]["front"]
    for x in (0, 1, 6, 7):
        for y in range(3, 7):
            put(x0 + x, y0 + y, (18, 14, 18) if (x + y) % 3 else (108, 96, 120))
    for x in (2, 5):
        put(x0 + x, y0 + 8, (28, 16, 12))
        put(x0 + x, y0 + 9, (28, 16, 12))
    x0, y0, _, d = at["head"]["top"]
    for y in range(3, d):
        put(x0 + 2, y0 + y, (30, 18, 14))
        put(x0 + 5, y0 + y, (30, 18, 14))


def gills_and_fin(put, at, rng):
    for side, first in (("right", 1), ("left", 3)):
        x0, y0, _, _ = at["head"][side]
        for x in (first, first + 2, first + 4):
            for y in range(4, 9):
                put(x0 + x, y0 + y, (196, 92, 104))
    for part in ("head", "body"):
        x0, y0, w, h = at[part]["back"]
        for y in range(h):
            for x in (w // 2 - 1, w // 2):
                put(x0 + x, y0 + y, (150, 172, 190) if y % 2 else (112, 138, 164))


def frills(put, at, rng):
    for side in ("right", "left"):
        x0, y0, w, _ = at["head"][side]
        for y in range(2, 10):
            for x in range(1, w - 1):
                if (x + y) % 3 == 0 or y in (3, 6, 9) and x % 2:
                    put(x0 + x, y0 + y, (206, 70, 84))


def crest_and_teeth(put, at, rng):
    x0, y0, w, _ = at["head"]["front"]
    for x in range(w):
        put(x0 + x, y0 + 8, (236, 228, 200) if x % 2 else (60, 24, 20))
    for part in ("head", "body"):
        x0, y0, w, h = at[part]["back"]
        for y in range(h):
            put(x0 + w // 2, y0 + y, (178, 96, 40))
            if y % 3 == 0:
                put(x0 + w // 2 - 1, y0 + y, (178, 96, 40))
    x0, y0, w, h = at["head"]["top"]
    for y in range(h):
        put(x0 + w // 2, y0 + y, (178, 96, 40))


def bands_and_tongue(put, at, rng):
    for part in ("head", "body", "arm", "leg", "sleeve"):
        for side in ("back", "left", "right"):
            x0, y0, w, h = at[part][side]
            for y in range(h):
                if y % 5 in (1, 2):
                    for x in range(w):
                        if (x + y) % 7:
                            put(x0 + x, y0 + y, (178, 52, 40) if y % 5 == 1 else (30, 24, 28))
    x0, y0, _, _ = at["head"]["front"]
    for x, y in ((3, 9), (4, 9)):
        put(x0 + x, y0 + y, (216, 40, 60))


skin("rodent", (122, 92, 66), (186, 156, 124), (92, 104, 60), (206, 140, 136), "fur", (230, 60, 50), whiskers_and_ears)
skin("bat", (62, 52, 60), (104, 86, 90), (120, 92, 56), (150, 96, 96), "fur", (240, 200, 80), big_ears_and_wings)
skin("cave_swallow", (44, 58, 104), (224, 204, 176), (150, 70, 46), (40, 38, 44), "feathers", (240, 236, 220), beak_and_throat)
skin("amphibian", (92, 128, 66), (206, 200, 138), (92, 72, 52), (108, 144, 78), "smooth", (236, 186, 50), wide_mouth_and_spots)
skin("ant", (112, 52, 34), (92, 40, 28), (176, 156, 112), (70, 32, 24), "plates", None, feelers_and_eyes)
skin("cave_fish", (200, 178, 182), (232, 214, 212), (60, 104, 112), (220, 192, 194), "scales", None, gills_and_fin)
skin("olm", (232, 206, 196), (244, 226, 216), (84, 92, 104), (238, 212, 202), "smooth", None, frills)
skin("reptile", (74, 104, 58), (170, 164, 108), (112, 48, 38), (90, 120, 66), "scales", (246, 214, 40), crest_and_teeth)
skin("serpent", (70, 78, 56), (196, 178, 122), (64, 50, 84), (84, 94, 64), "scales", (244, 236, 90), bands_and_tongue)
