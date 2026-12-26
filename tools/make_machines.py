#!/usr/bin/env python3
"""Writes everything about the dwarven machines that is data: pictures, models, recipes, tags, drops and names.

The pictures are drawn here, so none of them is taken from Minecraft. The result is the same on every run. Needs Pillow.
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/dfworlds"
DATA = ROOT / "data"


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t") + "\n")


def save(path, image, frametime=0):
    path = ASSETS / f"textures/{path}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)
    if frametime:
        write(path.with_name(path.name + ".mcmeta"), {"animation": {"frametime": frametime}})


# --- Pictures ----------------------------------------------------------------------------------------------------------

IRON = [(46, 47, 52), (68, 70, 77), (96, 99, 107), (130, 134, 143), (170, 175, 184)]
WOOD = [(56, 38, 22), (78, 54, 32), (98, 69, 42), (118, 85, 53), (138, 102, 66)]
STONE = [(62, 62, 65), (86, 86, 89), (106, 106, 109), (124, 124, 127), (146, 146, 149)]
GOLD = [(122, 82, 22), (176, 126, 38), (222, 172, 66), (250, 220, 120)]
CLOTH = [(168, 158, 136), (190, 180, 156), (208, 199, 176), (222, 214, 194)]
CLEAR = (0, 0, 0, 0)


class Picture:
    def __init__(self, seed, width=16, height=16):
        self.rng = random.Random(seed)
        self.image = Image.new("RGBA", (width, height), CLEAR)
        self.size = width, height

    def dot(self, x, y, color):
        if 0 <= x < self.size[0] and 0 <= y < self.size[1]:
            self.image.putpixel((x, y), color + (255,) if len(color) == 3 else color)

    def grain(self, box, colors, along_y=False, plank=0):
        """Wood, with its grain along x or y, cut into planks."""
        x0, y0, x1, y1 = box
        across = {}
        for y in range(y0, y1):
            for x in range(x0, x1):
                a, b = (x, y) if along_y else (y, x)
                key = a, (b + a * 5) // 6
                shade = across.setdefault(key, self.rng.choice((1, 2, 2, 3)))
                if plank and a % plank == plank - 1:
                    shade = 0
                self.dot(x, y, colors[shade])
        return self

    def stone(self, box=(0, 0, 16, 16)):
        """Dressed stone with a worked edge, the way dwarves leave it."""
        x0, y0, x1, y1 = box
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.dot(x, y, STONE[self.rng.choice((1, 2, 2, 2, 3))])
        return self.bevel(box, STONE)

    def bevel(self, box, colors):
        x0, y0, x1, y1 = box
        for x in range(x0, x1):
            self.dot(x, y0, colors[4])
            self.dot(x, y1 - 1, colors[0])
        for y in range(y0, y1):
            self.dot(x0, y, colors[3])
            self.dot(x1 - 1, y, colors[0])
        return self

    def fill(self, box, color):
        for y in range(box[1], box[3]):
            for x in range(box[0], box[2]):
                self.dot(x, y, color)
        return self

    def plate(self, box, colors=IRON):
        self.fill(box, colors[2])
        return self.bevel(box, colors)

    def rivets(self, *spots, colors=IRON):
        for x, y in spots:
            self.dot(x, y, colors[-1])
            self.dot(x + 1, y + 1, colors[0])
        return self

    def gear(self, cx, cy, radius, teeth, turn, colors, hub=1.6):
        """A toothed wheel with spokes. {@code turn} is the part of a tooth that it has turned."""
        for y in range(self.size[1]):
            for x in range(self.size[0]):
                dx, dy = x + 0.5 - cx, y + 0.5 - cy
                far, way = math.hypot(dx, dy), math.atan2(dy, dx) / (2 * math.pi) * teeth - turn
                tooth = way % 1 < 0.5
                if far > radius + (1.1 if tooth else -0.3):
                    continue
                light = (-dx - dy) / (far + 0.01)
                shade = 3 if light > 0.6 else 1 if light < -0.6 else 2
                if far < hub:
                    shade = 4 if far > hub - 0.9 else 0
                elif radius - 1.7 > far:
                    # Spokes turn along with the teeth.
                    spoke = (way / teeth * 4) % 1
                    if min(spoke, 1 - spoke) * 2 * math.pi / 4 * far > 0.75:
                        shade = 0
                self.dot(x, y, colors[shade])
        return self


def strip(frames):
    width, height = frames[0].size
    image = Image.new("RGBA", (width, height * len(frames)))
    for i, frame in enumerate(frames):
        image.paste(frame, (0, height * i))
    return image


# Axles: a round beam with iron bands. While it turns, light runs over it.
def axle(turn):
    p = Picture(3)
    for y in range(16):
        for x in range(16):
            around = (y + turn * 1.5) % 6
            shade = [1, 2, 3, 3, 2, 1][int(around)]
            if (x * 7 + int((y + turn * 1.5) // 6) * 5) % 11 == 0:
                shade -= 1
            p.dot(x, y, WOOD[shade])
            if x in (1, 2, 13, 14):
                p.dot(x, y, IRON[[1, 2, 4, 3, 2, 1][int(around)]])
    return p.image


save("block/axle", axle(0))
save("block/axle_turning", strip([axle(i) for i in range(4)]), 2)
end = Picture(4).plate((0, 0, 16, 16))
end.gear(8, 8, 7, 8, 0, WOOD, 2.5)
save("block/axle_end", end.image)


# Gear boxes: a wooden frame with iron corners, and through the opening one sees the gears.
def gear_box(turn, engaged=True):
    p = Picture(5).fill((0, 0, 16, 16), (30, 24, 20))
    if engaged:
        p.gear(6, 6.5, 4.4, 8, turn, IRON)
        p.gear(12, 11.5, 2.8, 5, -turn + 0.25, GOLD + [GOLD[3]], 1.2)
    else:
        # The small one is drawn back out of reach.
        p.gear(6, 6.5, 4.4, 8, 0, IRON)
        p.gear(13.5, 13.5, 2.8, 5, 0.25, [(60, 42, 14), (84, 60, 22), (104, 78, 32), (120, 92, 44), (120, 92, 44)], 1.2)
    frame = Picture(6).grain((0, 0, 16, 16), WOOD)
    for y in range(16):
        for x in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            if edge < 2:
                color = frame.image.getpixel((x, y))[:3]
                if edge == 1 and (x == 14 or y == 14) or edge == 0 and (x == 15 or y == 15):
                    color = WOOD[0]
                p.dot(x, y, color)
            if min(x, 15 - x) < 4 and min(y, 15 - y) < 4 and min(x, 15 - x) + min(y, 15 - y) < 4:
                p.dot(x, y, IRON[3 if x + y < 15 else 1])
    return p.rivets((1, 1), (13, 1), (1, 13), (13, 13)).image


save("block/gear_box", gear_box(0))
save("block/gear_box_turning", strip([gear_box(i / 4) for i in range(4)]), 3)
save("block/gear_box_off", gear_box(0, False))


# Pumps: a cast iron body.
def pump(kind):
    p = Picture(8).plate((0, 0, 16, 16))
    for y in range(1, 15):
        for x in range(1, 15):
            if p.rng.random() < 0.18:
                p.dot(x, y, IRON[1])
    p.fill((0, 3, 16, 4), IRON[1]).fill((0, 12, 16, 13), IRON[1])
    p.fill((0, 4, 16, 5), IRON[3]).fill((0, 13, 16, 14), IRON[3])
    p.rivets((2, 1), (7, 1), (12, 1), (2, 14), (7, 14), (12, 14))
    if kind == "front":
        for y in range(16):
            for x in range(16):
                far = math.hypot(x - 7.5, y - 8)
                if far < 5.4:
                    p.dot(x, y, GOLD[2 if x + y < 14 else 0] if far > 4.3 else (18, 18, 22) if y < 10 else (26, 27, 33))
    return p


def pump_turning(kind, turn):
    p = pump(kind)
    return p.gear(8, 8.5, 4.6, 8, turn, GOLD + [GOLD[3]]).image


save("block/pump_front", pump("front").image)
save("block/pump_side", pump_turning("side", 0))
save("block/pump_side_turning", strip([pump_turning("side", i / 4) for i in range(4)]), 3)


def screw(turn):
    p = Picture(9)
    for y in range(16):
        for x in range(16):
            thread = (y + turn * 2 - x * 0.8) % 8
            round_ = 1 - abs(x - 7.5) / 8
            shade = int((3.4 if thread < 2.2 else 1.2 if thread < 6 else 0) * (0.55 + 0.6 * round_))
            p.dot(x, y, IRON[min(4, max(0, shade))])
    return p.image


save("block/pump_screw", screw(0))
save("block/pump_screw_turning", strip([screw(i) for i in range(4)]), 2)


# Millstones: grooves that lead the flour outwards.
def millstone(turn):
    p = Picture(10)
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            far, way = math.hypot(dx, dy), math.atan2(dy, dx) / (2 * math.pi) * 8
            groove = (way + far * 0.12 - turn) % 1 < 0.22
            shade = 1 if groove else 3 + (p.rng.random() < 0.25) if far < 7 else 2
            p.dot(x, y, IRON[0] if far < 1.6 else IRON[3] if far < 2.6 else STONE[shade])
    return p.image


save("block/millstone_top", millstone(0))
save("block/millstone_top_turning", strip([millstone(i / 4) for i in range(4)]), 2)
p = Picture(11).stone()
p.fill((0, 5, 16, 6), STONE[0]).fill((0, 6, 16, 7), STONE[4]).fill((0, 9, 16, 11), IRON[1]).fill((0, 9, 16, 10), IRON[3])
save("block/millstone_side", p.image)

# Winches of gates and bridges: stone, with a slot and chains that run into it.
p = Picture(12).stone()
p.plate((1, 1, 15, 4)).rivets((2, 1), (12, 1)).gear(8, 9.5, 4, 8, 0, IRON)
save("block/winch_side", p.image)


def slot(name, seed, box, colors):
    p = Picture(seed).stone().plate((box[0] - 1, box[1] - 1, box[2] + 1, box[3] + 1))
    p.fill(box, (18, 18, 22))
    for x in range(box[0], box[2]):
        for y in range(box[1], box[3]):
            if colors is IRON and x % 4 in (1, 2):
                p.dot(x, y, IRON[3 if x % 4 == 1 else 1])
            if colors is WOOD and y > box[1]:
                p.dot(x, y, WOOD[2 + (x % 3 == 0)])
    save(f"block/{name}", p.image)


slot("floodgate_bottom", 13, (1, 6, 15, 10), IRON)
slot("drawbridge_front", 14, (1, 2, 15, 6), WOOD)
save("block/winch_plain", Picture(15).stone().image)

p = Picture(16)
for y in range(16):
    for x in range(16):
        bar = x % 4 in (1, 2)
        band = y % 8 in (3, 4)
        if band:
            p.dot(x, y, IRON[3 if y % 8 == 3 else 1])
            if x % 4 == 1 and y % 8 == 3:
                p.dot(x, y, IRON[4])
        elif bar:
            p.dot(x, y, IRON[3 if x % 4 == 1 else 1])
save("block/gate_section", p.image)

p = Picture(17).grain((0, 0, 16, 16), WOOD, along_y=True, plank=4)
for y in (2, 12):
    p.fill((0, y, 16, y + 2), IRON[1]).fill((0, y, 16, y + 1), IRON[3]).rivets((1, y), (5, y), (9, y), (13, y))
save("block/bridge_section", p.image)


# Traps: a stone plate in the floor.
def trap_floor(seed):
    p = Picture(seed).stone().fill((2, 2, 14, 14), STONE[0]).fill((3, 3, 14, 14), STONE[3])
    for y in range(3, 13):
        for x in range(3, 13):
            p.dot(x, y, STONE[p.rng.choice((1, 2, 2, 3))])
    return p.rivets((0, 0), (14, 0), (0, 14), (14, 14))


empty = trap_floor(18)
empty.plate((6, 6, 10, 10))
save("block/trap_empty", empty.image)
stones = trap_floor(18)
for cx, cy, r in ((5.5, 5.5, 2.4), (10.5, 5, 2.2), (6, 10.5, 2.3), (10.5, 10.5, 2.5)):
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            if math.hypot(dx, dy) < r:
                stones.dot(x, y, STONE[4 if dx + dy < -1.4 else 1 if dx + dy > 1.2 else 3])
save("block/stone_fall_trap", stones.image)
blades = trap_floor(19)
for x in (4, 7, 10):
    blades.fill((x, 3, x + 2, 13), (20, 20, 24))
save("block/weapon_trap_floor", blades.image)
p = Picture(20)
for i, (x, tip) in enumerate(((2, 6), (6, 2), (10, 5), (13, 8))):
    for y in range(tip, 16):
        wide = 1 if y < tip + 2 else 2
        for w in range(wide):
            p.dot(x + w, y, IRON[4 if w == 0 else 2])
save("block/trap_blades", p.image)
holes = trap_floor(21)
for x in (4, 8, 12):
    for y in (4, 8, 12):
        holes.fill((x - 1, y - 1, x + 1, y + 1), (20, 20, 24)).dot(x - 1, y - 1, IRON[3])
save("block/floor_spikes", holes.image)
p = Picture(22)
for x, tip in ((1, 3), (5, 0), (9, 2), (13, 1)):
    for y in range(tip, 16):
        p.dot(x, y, IRON[4 if y < tip + 3 else 3])
        if y > tip + 2:
            p.dot(x + 1, y, IRON[1])
save("block/spikes", p.image)

# Pressure plates show in the middle what they feel.
SIGNS = {
    "enemies": ((172, 44, 36), ("X....X", ".X..X.", "..XX..", "..XX..", ".X..X.", "X....X")),
    "anyone": ((222, 172, 66), ("..XX..", ".XXXX.", "XXXXXX", "XXXXXX", ".XXXX.", "..XX..")),
    "water": ((62, 118, 206), ("..X...", "..XX..", ".XXXX.", "XXXXXX", "XXXXXX", ".XXXX.")),
    "lava": ((238, 120, 30), (".X..X.", ".XX.X.", "XX.XX.", "XXXXXX", "XXXXXX", ".XXXX."))}
for name, (color, sign) in SIGNS.items():
    p = Picture(23).stone((1, 1, 15, 15)).plate((3, 3, 13, 13), STONE)
    for y, row in enumerate(sign):
        for x, c in enumerate(row):
            if c == "X":
                p.dot(5 + x, 5 + y, color)
    save(f"block/plate_{name}", p.image)


# Siege alarms: a horn in an iron-bound box. Red light behind the grille while there is an attack.
def alarm(on):
    p = Picture(24).stone().plate((2, 2, 14, 14))
    for y in range(16):
        for x in range(16):
            far = math.hypot(x - 7.5, y - 7.5)
            if far < 5.2:
                color = GOLD[3 if x + y < 11 else 1] if far > 4.1 else GOLD[0] if far > 3.2 else (232, 60, 40) if on else (60, 22, 18)
                if on and far < 1.6:
                    color = (255, 190, 130)
                p.dot(x, y, color)
    return p.image


save("block/siege_alarm", alarm(False))
save("block/siege_alarm_on", alarm(True))


# Hauling stops: a rail with a wooden bumper in the middle, and an arrow in or out.
def rail(loads):
    p = Picture(25)
    for y in (1, 5, 10, 14):
        for x in range(1, 15):
            p.dot(x, y, WOOD[3])
            p.dot(x, y + 1 if y < 14 else 15, WOOD[1])
    for y in range(16):
        for x, shade in ((2, 4), (3, 2), (12, 4), (13, 2)):
            p.dot(x, y, IRON[shade])
    p.plate((4, 4, 12, 12))
    color = (104, 190, 92) if loads else (222, 150, 56)
    for i in range(3):
        for x in range(8 - i - 1, 8 + i + 1):
            p.dot(x, 5 + i if loads else 10 - i, color)
    p.fill((7, 7, 9, 11) if loads else (7, 5, 9, 9), color)
    return p.image


save("block/hauling_stop_loads", rail(True))
save("block/hauling_stop_unloads", rail(False))

# Things in the hand.
p = Picture(26).gear(6, 6.5, 4.6, 8, 0, IRON).gear(11.5, 11.5, 3, 6, 0.3, GOLD + [GOLD[3]], 1.2)
save("item/mechanism", p.image)


def wheel_icon():
    p = Picture(27)
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            far, way = math.hypot(dx, dy), math.atan2(dy, dx) / (2 * math.pi) * 8 % 1
            spoke = min(way, 1 - way) * 2 * math.pi / 8 * far < 0.6
            if 5 < far < 6.6 or far < 6 and spoke:
                p.dot(x, y, WOOD[3 if x + y < 15 else 2])
            elif 6.6 <= far < 8.2 and spoke:
                p.dot(x, y, WOOD[1])
            if far < 1.6:
                p.dot(x, y, IRON[3])
    return p.image


def windmill_icon():
    p = Picture(28)
    for i in range(1, 8):
        for turn in range(4):
            for w in range(0, 3 if i > 1 else 1):
                x, y = [(i, -w), (w, i), (-i, w), (-w, -i)][turn]
                p.dot(8 + x - (turn > 1), 8 + y - (turn in (0, 3)), WOOD[2] if w == 0 else CLOTH[1 + (i + w) % 3])
    return p.plate((6, 6, 10, 10)).image


save("item/water_wheel", wheel_icon())
save("item/windmill", windmill_icon())

# What turns in the world. One sheet for both: rough planks above, sail cloth below.
sheet = Picture(29, 128, 128)
sheet.grain((0, 0, 128, 64), WOOD, plank=8)
for y in range(64, 128):
    for x in range(128):
        shade = sheet.rng.choice((1, 2, 2, 3))
        if y % 16 == 0 or x % 16 == 0:
            shade = 0
        sheet.dot(x, y, CLOTH[shade])
save("entity/machine", sheet.image)

# --- Models ------------------------------------------------------------------------------------------------------------

SIDES = ("north", "south", "west", "east")


def block(path):
    return f"dfworlds:block/{path}"


def model(name, textures, elements=None, parent="minecraft:block/block"):
    value = {"parent": parent, "textures": {k: v if ":" in v else block(v) for k, v in textures.items()}}
    if elements:
        value["elements"] = elements
    write(ASSETS / f"models/block/{name}.json", value)


def box(at, faces, shade=True, **more):
    value = {"from": at[:3], "to": at[3:], **more, "faces": {}}
    if not shade:
        value["shade"] = False
    for sides, face in faces.items():
        for side in sides.split():
            value["faces"][side] = dict(face)
            low = {"down": at[1] == 0, "up": at[4] == 16, "north": at[2] == 0, "south": at[5] == 16, "west": at[0] == 0, "east": at[3] == 16}[side]
            if low:
                value["faces"][side]["cullface"] = side
    return value


def cube(name, up, down, north, south, west, east):
    model(name, {"up": up, "down": down, "north": north, "south": south, "west": west, "east": east, "particle": east}, parent="minecraft:block/cube")


def state(name, variants):
    write(ASSETS / f"blockstates/{name}.json", {"variants": variants})


def item(name, path=None):
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": path or block(name)}})


def flat(name, texture):
    write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": texture}})
    item(name, f"dfworlds:item/{name}")


def use(name, **turn):
    return {"model": block(name), **{k: v for k, v in turn.items() if v}}


FACINGS = {"north": 0, "east": 90, "south": 180, "west": 270}
ON = (("false", ""), ("true", "_turning"))

for _, suffix in ON:
    # The picture runs along x, so the sides of a standing axle turn it.
    model("axle" + suffix, {"side": "axle" + suffix, "end": "axle_end", "particle": "axle"}, [box([5, 0, 5, 11, 16, 11], {
        "north south west east": {"texture": "#side", "uv": [0, 5, 16, 11], "rotation": 90}, "up down": {"texture": "#end", "uv": [4, 4, 12, 12]}})])
state("axle", {f"axis={axis},turning={on}": use("axle" + suffix, **turn) for on, suffix in ON
               for axis, turn in (("x", {"x": 90, "y": 90}), ("y", {}), ("z", {"x": 90}))})
item("axle")

for name in ("gear_box", "gear_box_turning", "gear_box_off"):
    model(name, {"all": name}, parent="minecraft:block/cube_all")
state("gear_box", {f"powered={off},turning={on}": use("gear_box_off" if off == "true" else "gear_box" + suffix) for off in ("false", "true") for on, suffix in ON})
item("gear_box")

# Only the middle of wheels and windmills. What turns is drawn by the mod.
AXLE = {"texture": "#axle", "uv": [0, 5, 16, 11]}
for _, suffix in ON:
    model("water_wheel" + suffix, {"axle": "axle" + suffix, "end": "axle_end", "iron": "pump_screw", "particle": "axle"}, [
        box([5, 5, 0, 11, 11, 16], {"west east": AXLE, "up down": {**AXLE, "rotation": 90}, "north south": {"texture": "#end", "uv": [4, 4, 12, 12]}})])
    model("windmill" + suffix, {"axle": "axle" + suffix, "end": "axle_end", "case": "gear_box" + suffix, "particle": "axle"}, [
        box([1, 1, 4, 15, 15, 16], {"north south west east up down": {"texture": "#case", "uv": [0, 0, 16, 16]}}),
        box([5, 5, 0, 11, 11, 4], {"west east": {"texture": "#axle", "uv": [0, 5, 4, 11]}, "up down": {"texture": "#axle", "uv": [0, 5, 4, 11], "rotation": 90},
                                  "north": {"texture": "#end", "uv": [4, 4, 12, 12]}})])
for name in ("water_wheel", "windmill"):
    state(name, {f"facing={side},turning={on}": use(name + suffix, y=y) for side, y in FACINGS.items() for on, suffix in ON})
    flat(name, f"dfworlds:item/{name}")

for _, suffix in ON:
    side = "pump_side" + suffix
    cube("screw_pump" + suffix, side, "floodgate_bottom", "pump_front", side, side, side)
    model("pump_screw" + suffix, {"side": "pump_screw" + suffix, "particle": "pump_screw"}, [
        box([4, 0, 4, 12, 16, 12], {"north south west east up down": {"texture": "#side", "uv": [0, 0, 16, 16]}})])
    model("millstone" + suffix, {"top": "millstone_top" + suffix, "side": "millstone_side", "under": "winch_plain", "particle": "millstone_side"}, [
        box([0, 0, 0, 16, 7, 16], {"north south west east": {"texture": "#side", "uv": [0, 9, 16, 16]}, "up down": {"texture": "#under"}}),
        box([1, 7, 1, 15, 11, 15], {"north south west east": {"texture": "#side", "uv": [1, 4, 15, 8]}}),
        box([1, 11.5, 1, 15, 16, 15], {"north south west east": {"texture": "#side", "uv": [1, 0, 15, 5]}, "up down": {"texture": "#top"}})])
state("screw_pump", {f"facing={side},powered={off},turning={on}": use("screw_pump" + suffix, y=y)
                     for side, y in FACINGS.items() for off in ("false", "true") for on, suffix in ON})
state("pump_screw", {f"turning={on}": use("pump_screw" + suffix) for on, suffix in ON})
state("millstone", {f"turning={on}": use("millstone" + suffix) for on, suffix in ON})
item("screw_pump")
item("millstone")

cube("floodgate", "winch_plain", "floodgate_bottom", "winch_side", "winch_side", "winch_plain", "winch_plain")
cube("drawbridge", "winch_plain", "winch_plain", "drawbridge_front", "winch_side", "winch_side", "winch_side")
for name in ("floodgate", "drawbridge"):
    state(name, {f"facing={side}": use(name, y=y) for side, y in FACINGS.items()})
    item(name)
GATE = {"texture": "#gate"}
model("gate_section", {"gate": "gate_section", "particle": "gate_section"}, [
    box([0, 0, 6, 16, 16, 10], {"north south": GATE, "west east": {"texture": "#gate", "uv": [1, 0, 3, 16]}, "up down": {"texture": "#gate", "uv": [0, 3, 16, 5]}})])
state("gate_section", {f"facing={side}": use("gate_section", y=y) for side, y in FACINGS.items()})
model("bridge_section", {"top": "bridge_section", "particle": "bridge_section"}, [
    box([0, 12, 0, 16, 16, 16], {"up down": {"texture": "#top"}, "north south": {"texture": "#top", "uv": [0, 5, 16, 9]}, "west east": {"texture": "#top", "uv": [0, 5, 16, 9]}})])
model("bridge_section_upright", {"top": "bridge_section", "particle": "bridge_section"}, [
    box([0, 0, 0, 16, 16, 4], {"north south": {"texture": "#top"}, "up down": {"texture": "#top", "uv": [0, 5, 16, 9]}, "west east": {"texture": "#top", "uv": [4, 0, 8, 16]}})])
state("bridge_section", {f"facing={side},upright={up}": use("bridge_section" + suffix, y=y) for side, y in FACINGS.items() for up, suffix in (("false", ""), ("true", "_upright"))})


def plate(name, top, more=()):
    model(name, {"top": top, "side": "winch_plain", "blade": "trap_blades" if "trap" in name else "spikes", "particle": "winch_plain"}, [
        box([0, 0, 0, 16, 2, 16], {"up": {"texture": "#top"}, "down": {"texture": "#side"}, "north south west east": {"texture": "#side", "uv": [0, 0, 16, 2]}}), *more])


def standing(z, height):
    """A flat picture that stands on the plate, across it."""
    return {"from": [2, 2, z], "to": [14, 2 + height, z], "shade": False, "faces": {
        side: {"texture": "#blade", "uv": [0, 0, 16, 16]} for side in ("north", "south")}}


plate("trap_empty", "trap_empty")
plate("stone_fall_trap", "stone_fall_trap")
plate("weapon_trap", "weapon_trap_floor", [
    {"from": [x, 2, 3], "to": [x, 5, 13], "shade": False, "faces": {side: {"texture": "#blade", "uv": [0, 0, 16, 8]} for side in ("west", "east")}} for x in (5, 8, 11)])
state("stone_fall_trap", {"loaded=false": use("trap_empty"), "loaded=true": use("stone_fall_trap")})
state("weapon_trap", {"loaded=false": use("trap_empty"), "loaded=true": use("weapon_trap")})
plate("floor_spikes", "floor_spikes")
plate("floor_spikes_up", "floor_spikes", [standing(z, 12) for z in (3.5, 7.5, 11.5)])
state("floor_spikes", {"powered=false": use("floor_spikes"), "powered=true": use("floor_spikes_up")})
for name in ("stone_fall_trap", "weapon_trap"):
    item(name)
item("floor_spikes", block("floor_spikes_up"))

for name in SIGNS:
    for pressed, height in (("", 1), ("_down", 0.5)):
        model(f"plate_{name}{pressed}", {"top": f"plate_{name}", "particle": f"plate_{name}"}, [
            box([1, 0, 1, 15, height, 15], {"up down": {"texture": "#top"}, "north south west east": {"texture": "#top", "uv": [1, 1, 15, 2]}})])
state("dwarven_pressure_plate", {f"mode={name},powered={on}": use(f"plate_{name}{suffix}") for name in SIGNS for on, suffix in (("false", ""), ("true", "_down"))})
item("dwarven_pressure_plate", block("plate_enemies"))

for name in ("siege_alarm", "siege_alarm_on"):
    model(name, {"side": name, "end": "winch_plain"}, parent="minecraft:block/cube_column")
state("siege_alarm", {"powered=false": use("siege_alarm"), "powered=true": use("siege_alarm_on")})
item("siege_alarm")

RAILS = {"north_south": ("", 0), "east_west": ("", 90), "ascending_north": ("_raised_ne", 0), "ascending_east": ("_raised_ne", 90),
         "ascending_south": ("_raised_sw", 0), "ascending_west": ("_raised_sw", 90)}
for name in ("hauling_stop_loads", "hauling_stop_unloads"):
    model(name, {"rail": name}, parent="minecraft:block/rail_flat")
    for suffix in ("_raised_ne", "_raised_sw"):
        model(name + suffix, {"rail": name}, parent="minecraft:block/template_rail" + suffix)
state("hauling_stop", {f"loads={loads},shape={shape}": use(name + suffix, y=y) for loads, name in (("true", "hauling_stop_loads"), ("false", "hauling_stop_unloads"))
                       for shape, (suffix, y) in RAILS.items()})
flat("hauling_stop", block("hauling_stop_loads"))
flat("mechanism", "dfworlds:item/mechanism")

# --- Recipes, drops, tags and names --------------------------------------------------------------------------------------

STONES, PLANKS, M, INGOT = "#minecraft:stone_crafting_materials", "#minecraft:planks", "dfworlds:mechanism", "minecraft:iron_ingot"
RECIPES = {
    "mechanism": (4, [" # ", "#I#", " # "], {"#": STONES, "I": INGOT}),
    "axle": (6, ["#", "#", "#"], {"#": "#minecraft:logs"}),
    "gear_box": (1, ["#M#", "MIM", "#M#"], {"#": PLANKS, "M": M, "I": INGOT}),
    "water_wheel": (1, ["###", "#A#", "###"], {"#": PLANKS, "A": "dfworlds:axle"}),
    "windmill": (1, ["W#W", "#M#", "WAW"], {"#": PLANKS, "W": "#minecraft:wool", "M": M, "A": "dfworlds:axle"}),
    "screw_pump": (1, ["IMI", "IBI", "ISI"], {"I": INGOT, "M": M, "B": "minecraft:bucket", "S": "minecraft:iron_bars"}),
    "millstone": (1, [" A ", "###", "#M#"], {"#": "minecraft:smooth_stone", "A": "dfworlds:axle", "M": M}),
    "floodgate": (1, ["#M#", "III", "#C#"], {"#": STONES, "M": M, "I": "minecraft:iron_bars", "C": "minecraft:iron_chain"}),
    "drawbridge": (1, ["CMC", "PPP", "###"], {"#": STONES, "M": M, "P": PLANKS, "C": "minecraft:iron_chain"}),
    "stone_fall_trap": (2, ["#M#", "PPP"], {"#": STONES, "M": M, "P": "minecraft:smooth_stone_slab"}),
    "weapon_trap": (1, ["IMI", "PPP"], {"I": INGOT, "M": M, "P": "minecraft:smooth_stone_slab"}),
    "floor_spikes": (2, ["III", "PMP"], {"I": INGOT, "M": M, "P": "minecraft:smooth_stone_slab"}),
    "dwarven_pressure_plate": (1, ["P", "M"], {"P": "minecraft:stone_pressure_plate", "M": M}),
    "siege_alarm": (1, ["#G#", "GMG", "#G#"], {"#": STONES, "G": "minecraft:gold_ingot", "M": M}),
    "hauling_stop": (4, ["IMI", "ISI", "I I"], {"I": INGOT, "M": M, "S": "minecraft:stick"})}
for name, (count, pattern, key) in RECIPES.items():
    write(DATA / f"dfworlds/recipe/{name}.json", {"type": "minecraft:crafting_shaped", "category": "misc" if name == "mechanism" else "redstone",
        "key": key, "pattern": pattern, "result": {"id": f"dfworlds:{name}", "count": count}})
    first = INGOT if name == "mechanism" else "#minecraft:logs" if name == "axle" else M
    write(DATA / f"dfworlds/advancement/recipes/{name}.json", {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_ingredient": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": first}]}},
            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": f"dfworlds:{name}"}}},
        "requirements": [["has_the_recipe", "has_ingredient"]],
        "rewards": {"recipes": [f"dfworlds:{name}"]}})
    if name != "mechanism":
        write(DATA / f"dfworlds/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{
            "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": f"dfworlds:{name}"}], "rolls": 1}]})


def tag(path, names):
    """Adds to a tag that other parts of the mod may use, too."""
    path = DATA / f"{path}.json"
    values = json.loads(path.read_text())["values"] if path.exists() else []
    write(path, {"values": values + [n for n in names if n not in values]})


WOODEN = ("axle", "gear_box", "water_wheel", "windmill", "bridge_section")
ALL = [name for name in RECIPES if name != "mechanism"] + ["pump_screw", "gate_section", "bridge_section"]
tag("minecraft/tags/block/mineable/pickaxe", [f"dfworlds:{name}" for name in ALL if name not in WOODEN])
tag("minecraft/tags/block/mineable/axe", [f"dfworlds:{name}" for name in WOODEN])
tag("minecraft/tags/block/rails", ["dfworlds:hauling_stop"])
tag("minecraft/tags/item/rails", ["dfworlds:hauling_stop"])
tag("minecraft/tags/damage_type/no_anger", ["dfworlds:trap"])
write(DATA / "dfworlds/damage_type/trap.json", {"exhaustion": 0.1, "message_id": "dfworlds.trap", "scaling": "never"})

NAMES = {name: name.replace("_", " ").title() for name in ALL}
NAMES |= {"stone_fall_trap": "Stone-Fall Trap", "pump_screw": "Pump Screw", "gate_section": "Floodgate", "bridge_section": "Drawbridge"}
lang = ASSETS / "lang/en_us.json"
write(lang, json.loads(lang.read_text()) | {f"block.dfworlds.{name}": title for name, title in NAMES.items()} | {
    "item.dfworlds.mechanism": "Mechanism",
    "death.attack.dfworlds.trap": "%1$s walked into a trap",
    "death.attack.dfworlds.trap.player": "%1$s walked into a trap while fighting %2$s"})
