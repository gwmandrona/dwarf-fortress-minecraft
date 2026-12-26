#!/usr/bin/env python3
"""Draws the mod's logo: a gate in a mountain, with the gold border of the mod's screens. Needs Pillow.

Writes the icon for the list of mods, and the 400 x 400 picture that CurseForge asks for. The result is the same on every
run, and uses nothing from Minecraft or Dwarf Fortress.
"""
import math
import pathlib
import random

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).parent.parent
SIZE = 100
rng = random.Random(7)
image = Image.new("RGB", (SIZE, SIZE))
draw = ImageDraw.Draw(image)


def mix(a, b, share):
    return tuple(round(p * (1 - share) + q * share) for p, q in zip(a, b))


# A sky at dusk, in bands.
for y in range(SIZE):
    draw.line((0, y, SIZE, y), mix((24, 26, 52), (196, 104, 66), (y // 5 * 5 / 72) ** 1.6 if y < 72 else 1))
for _ in range(34):
    x, y = rng.randrange(6, 94), rng.randrange(6, 34)
    image.putpixel((x, y), (214, 208, 190) if rng.random() < 0.4 else (122, 122, 146))
draw.ellipse((71, 13, 82, 24), (232, 222, 190))
draw.ellipse((68, 11, 78, 21), image.getpixel((66, 16)))


def mountain(peak_x, peak_y, slope, light, dark, snow, seed):
    """A mountain with a ragged ridge, lit from the left."""
    rough = random.Random(seed)
    left = right = peak_x
    for y in range(peak_y, SIZE):
        left -= slope * rough.uniform(0.4, 1.6)
        right += slope * rough.uniform(0.4, 1.6)
        middle = peak_x + 3 * math.sin(y / 5) + (y - peak_y) * 0.12
        for x in range(max(0, round(left)), min(SIZE, round(right) + 1)):
            color = light if x < middle else dark
            if y < peak_y + snow + 3 * math.sin(x * 1.7):
                color = (226, 228, 236) if x < middle else (150, 156, 182)
            elif rough.random() < 0.13:
                color = mix(color, (0, 0, 0), 0.16)
            image.putpixel((x, y), color)


mountain(16, 42, 0.9, (74, 66, 86), (56, 50, 70), 6, 3)
mountain(86, 38, 0.9, (74, 66, 86), (56, 50, 70), 7, 4)
mountain(50, 15, 0.82, (112, 110, 122), (72, 70, 84), 13, 5)

# The gate: carved blocks around a doorway full of light.
for y in range(50, 90):
    for x in range(30, 71):
        arch = math.hypot(x - 50, min(0, y - 66) * 1.05)
        if arch <= 19:
            seam = y % 6 == 0 or (x + (y // 6 % 2) * 4) % 8 == 0
            image.putpixel((x, y), (92, 90, 100) if seam else (150, 146, 150) if x < 50 else (128, 124, 132))
        if 13 < arch <= 14.2 or 18.4 < arch <= 19:
            image.putpixel((x, y), (216, 172, 68))
        if arch <= 13:
            glow = max(0.0, 1 - math.hypot(x - 50, (y - 82) * 0.75) / 24)
            image.putpixel((x, y), mix((58, 24, 20), (255, 206, 104), round(glow * 6) / 6))
# Halls inside, one pillar after another.
for near, far in ((39, 61), (43, 57)):
    for x in (near, far):
        draw.line((x, 62 if near == 39 else 64, x, 86), (84, 42, 30))
# Steps, and ground in front of them.
for step in range(4):
    draw.rectangle((33 - step * 3, 86 + step * 2, 67 + step * 3, 87 + step * 2), mix((168, 162, 160), (96, 92, 102), step / 4))
for x in range(SIZE):
    for y in range(89 + round(1.5 * math.sin(x / 6)), SIZE):
        if not 24 <= x <= 76 or y > 93:
            image.putpixel((x, y), (58, 74, 46) if rng.random() < 0.7 else (48, 62, 40))
# Someone small on the steps.
draw.rectangle((48, 78, 51, 84), (40, 30, 34))
draw.rectangle((48, 75, 51, 77), (122, 84, 60))
draw.rectangle((48, 77, 51, 80), (150, 84, 42))
draw.line((53, 74, 53, 85), (92, 60, 36))
draw.rectangle((52, 73, 55, 75), (196, 200, 208))

# The border of carved stone with a gold chain.
for ring, color in enumerate(((22, 22, 26), (84, 84, 94), (58, 58, 66), (58, 58, 66), (30, 30, 36))):
    draw.rectangle((ring, ring, SIZE - 1 - ring, SIZE - 1 - ring), outline=color)
for i in range(4, SIZE - 4):
    if i % 6 != 3:
        for p in ((i, 2 + i % 2), (i, SIZE - 3 - i % 2), (2 + i % 2, i), (SIZE - 3 - i % 2, i)):
            image.putpixel(p, (216, 172, 68))

big = image.resize((400, 400), Image.NEAREST)
(ROOT / "docs/images").mkdir(exist_ok=True)
big.save(ROOT / "docs/images/logo.png")
image.resize((200, 200), Image.NEAREST).save(ROOT / "src/main/resources/assets/dfworlds/icon.png")
