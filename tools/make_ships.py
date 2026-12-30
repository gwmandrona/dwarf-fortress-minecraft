#!/usr/bin/env python3
"""Writes everything about ships that is data: the helm and the ballista with their models, recipes, drops and names.

The result is the same on every run. Needs Pillow.
"""
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/dfworlds"
DATA = ROOT / "data"


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t") + "\n")


def box(x0, y0, z0, x1, y1, z1, texture, axis=None, angle=0, origin=(8, 8, 8)):
    """A cuboid whose picture is cut from the block it comes from, as large as its sides."""
    def uv(w, h):
        return [0, 0, min(16, max(1, abs(w))), min(16, max(1, abs(h)))]
    x, y, z = x1 - x0, y1 - y0, z1 - z0
    faces = {side: {"uv": uv(*size), "texture": "#" + texture} for side, size in
             {"north": (x, y), "south": (x, y), "east": (z, y), "west": (z, y), "up": (x, z), "down": (x, z)}.items()}
    result = {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces}
    if axis:
        result["rotation"] = {"origin": list(origin), "axis": axis, "angle": angle}
    return result


def model(name, elements, **textures):
    write(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/block", "textures": {k: "minecraft:block/" + v for k, v in textures.items()}, "elements": elements})


def turned(name):
    return {"model": f"dfworlds:block/{name}"}


SIDES = {"north": 0, "east": 90, "south": 180, "west": 270}

# --- The helm: a post with a wheel that the helmsman, on the south side, holds ----------------------------------------

HUB = (8, 10, 11)
wheel = [box(7, 9, 9, 9, 11, 12.5, "iron")]
for angle in (0, 45, 90, 135):
    # Minecraft turns by 45 degrees at most, so two spokes stand up and two lie down.
    if angle in (0, 45):
        wheel.append(box(7.25, 2.5, 10.25, 8.75, 17.5, 11.75, "wood", "z", angle, HUB))
    else:
        wheel.append(box(0.5, 9.25, 10.25, 15.5, 10.75, 11.75, "wood", "z", angle - 90, HUB))
for angle in (0, 45):
    for sign in (-1, 1):
        wheel.append(box(5.6, 10 + sign * 5.75 - 0.75, 10, 10.4, 10 + sign * 5.75 + 0.75, 12, "rim", "z", angle, HUB))
        wheel.append(box(8 + sign * 5.75 - 0.75, 7.6, 10, 8 + sign * 5.75 + 0.75, 12.4, 12, "rim", "z", angle, HUB))
model("ship_helm", [box(4, 0, 5, 12, 2, 12, "rim"), box(6, 2, 6, 10, 12, 9.5, "wood"), box(5.5, 12, 5.5, 10.5, 13, 10, "rim")] + wheel,
      particle="spruce_planks", wood="stripped_spruce_log", rim="dark_oak_planks", iron="gold_block")
write(ASSETS / "blockstates/ship_helm.json", {"variants": {f"facing={side}": turned("ship_helm") | ({"y": y} if y else {}) for side, y in SIDES.items()}})

# --- The ballista ------------------------------------------------------------------------------------------------------


def ballista(wound):
    string, pull = ("rope", 12) if wound else ("rope", 6)
    parts = [
        box(4, 0, 4, 12, 2, 12, "dark"), box(6.5, 2, 6.5, 9.5, 8, 9.5, "wood"),
        # The stock lies along the shot, and its front end is raised a little.
        box(6.5, 8, -2, 9.5, 10, 16, "wood"), box(7.25, 10, -2, 8.75, 10.4, 15, "iron"),
        box(5.5, 7.5, 0, 10.5, 12, 2.5, "dark"),
        box(-3, 9, 0.5, 6, 10.5, 2, "dark", "y", -22.5, (6, 9, 1.25)), box(10, 9, 0.5, 19, 10.5, 2, "dark", "y", 22.5, (10, 9, 1.25)),
        box(3, 8, 13, 13, 9, 14, "iron"),
    ]
    if wound:
        parts += [box(-1, 9.6, 8, 7.5, 10, 8.4, string, "y", 45, (7.5, 9.6, pull)), box(8.5, 9.6, 8, 17, 10, 8.4, string, "y", -45, (8.5, 9.6, pull)),
                  box(7.6, 10.2, -5, 8.4, 11, 12, "bolt"), box(7.2, 9.9, -7, 8.8, 11.3, -5, "iron")]
    else:
        parts.append(box(-2, 9.6, 4.6, 18, 10, 5, string))
    return parts


for name, wound in (("ballista", True), ("ballista_loose", False)):
    model(name, ballista(wound), particle="spruce_planks", wood="stripped_spruce_log", dark="dark_oak_planks", iron="iron_block", rope="white_wool", bolt="stripped_oak_log")
write(ASSETS / "blockstates/ballista.json", {"variants": {
    f"facing={side},wound={str(wound).lower()}": turned("ballista" if wound else "ballista_loose") | ({"y": y} if y else {})
    for side, y in SIDES.items() for wound in (True, False)}})

for name in ("ship_helm", "ballista"):
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"dfworlds:block/{name}"}})
    write(DATA / f"dfworlds/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [
        {"condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": f"dfworlds:{name}"}], "rolls": 1}]})

# --- Pictures of the items ---------------------------------------------------------------------------------------------

WOOD, DARK, IRON, PALE = (138, 102, 66), (88, 62, 38), (150, 154, 163), (214, 218, 226)


def flat(name, dots):
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for (x, y), color in dots.items():
        image.putpixel((x, y), color + (255,))
    path = ASSETS / f"textures/item/{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)
    write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"dfworlds:item/{name}"}})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"dfworlds:item/{name}"}})


bolt = {}
for i in range(2, 12):
    bolt[i, 15 - i] = WOOD
    bolt[i + 1, 15 - i] = DARK
for x, y in ((12, 3), (13, 3), (12, 2), (13, 2), (14, 1), (11, 2), (13, 4)):
    bolt[x, y] = IRON if (x + y) % 2 else PALE
for x, y in ((1, 12), (2, 11), (3, 10), (4, 14), (5, 13), (3, 14), (1, 11)):
    bolt[x, y] = (196, 60, 46)
flat("ballista_bolt", bolt)

crate = {}
for x in range(2, 14):
    for y in range(3, 14):
        edge = x in (2, 13) or y in (3, 13)
        crate[x, y] = DARK if edge else (118, 85, 53) if y % 3 == 0 else WOOD
for i in range(3, 13):
    crate[i, 8] = crate[8, i + 1] = (190, 180, 156)
for x, y in ((7, 7), (8, 7), (9, 8), (7, 9), (9, 9), (8, 8)):
    crate[x, y] = (176, 40, 36)
flat("freight", crate)

# --- Recipes and names -------------------------------------------------------------------------------------------------


def recipe(name, pattern, key, count=1):
    write(DATA / f"dfworlds/recipe/{name}.json", {"type": "minecraft:crafting_shaped", "category": "misc", "key": key, "pattern": pattern,
                                                  "result": {"id": f"dfworlds:{name}", "count": count}})


recipe("ship_helm", ["/P/", "PIP", "/L/"], {"/": "minecraft:stick", "P": "#minecraft:planks", "I": "minecraft:iron_ingot", "L": "#minecraft:logs"})
recipe("ballista", ["SCS", "LIL", " L "], {"S": "minecraft:string", "C": "minecraft:crossbow", "L": "#minecraft:logs", "I": "minecraft:iron_ingot"})
recipe("ballista_bolt", ["  I", " / ", "F  "], {"I": "minecraft:iron_ingot", "/": "#minecraft:planks", "F": "minecraft:feather"}, 4)

axe = DATA / "minecraft/tags/block/mineable/axe.json"
values = json.loads(axe.read_text())["values"]
write(axe, {"values": values + [f"dfworlds:{name}" for name in ("ship_helm", "ballista") if f"dfworlds:{name}" not in values]})

lang = ASSETS / "lang/en_us.json"
write(lang, json.loads(lang.read_text()) | {
    "block.dfworlds.ship_helm": "Ship's Helm",
    "block.dfworlds.ballista": "Ballista",
    "item.dfworlds.ballista_bolt": "Ballista Bolt",
    "item.dfworlds.freight": "Sealed Freight",
    "entity.dfworlds.ship": "Ship",
    "entity.dfworlds.ballista_bolt": "Ballista Bolt",
})
