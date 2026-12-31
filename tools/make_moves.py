#!/usr/bin/env python3
"""Draws the pictures of all fighting moves and stances, and of the manual. They are drawn here, none is taken from Minecraft.

Each picture is a few strokes: lines (l), arcs (a), arrows (v), dots (d) and boxes (b), on a grid of 16. Letters stand for
colors: s steel, g gold, w wood, r red, b blue, p pale, k dark. The result is the same on every run. Needs Pillow.
"""
import math
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src"
COLORS = {"s": (206, 214, 226), "g": (232, 184, 72), "w": (150, 108, 62), "r": (226, 82, 58), "b": (104, 190, 240), "p": (244, 240, 226), "k": (92, 96, 108)}
OUTLINE = (24, 22, 26, 255)

MOVES = {
    "lunge": "l w 1 14 4 11;l g 2 10 5 13;l s 4 11 12 3;v g 10 12 14 8",
    "riposte": "l s 2 13 12 3;l k 3 3 13 13;a g 8 8 7 200 330",
    "hamstring": "l s 2 4 12 12;l w 1 2 3 5;a r 9 11 5 20 160;d r 13 9;d r 11 14",
    "whirl": "a s 8 8 6 20 160;a s 8 8 6 200 340;v g 12 11 14 6;v g 4 5 2 10;d p 8 8",
    "cleave": "l w 8 15 8 5;b s 4 2 11 6;v r 3 8 3 14;v r 13 8 13 14",
    "disarm": "l s 9 2 14 7;l w 12 1 15 4;a g 7 9 5 60 250;v g 6 13 11 14",
    "step": "d p 11 3;l p 11 5 11 9;l p 11 9 9 13;l p 11 9 13 13;l k 7 4 7 9;l k 4 5 4 9;v g 8 14 2 14",
    "vanish": "a k 5 11 3 0 360;a k 10 11 3 0 360;a k 8 7 3 0 360;d p 7 6;d p 10 6;l b 3 2 3 4;l b 13 2 13 4",
    "flurry": "l p 2 3 7 3;l p 2 6 10 6;l p 2 9 8 9;l p 2 12 11 12;d g 9 3;d g 12 6;d g 10 9;d g 13 12",
    "brace": "l w 1 14 10 5;l s 10 5 14 1;l g 2 15 9 15;l g 5 12 5 15;d r 14 6;d r 10 1",
    "vault": "l w 3 15 7 5;a g 9 9 6 180 330;v g 13 8 14 13;d p 9 2",
    "sweep": "a s 2 8 9 300 420;l w 1 8 6 8;v g 11 4 15 2;v g 12 8 15 8;v g 11 12 15 14",
    "hook": "l w 1 14 9 6;a s 10 5 4 180 400;v g 14 13 8 13",
    "roar": "b r 1 6 4 10;a p 4 8 4 300 420;a p 4 8 7 305 415;a p 4 8 10 310 410",
    "quake": "l g 1 9 15 9;l r 8 9 6 13;l r 8 9 11 14;l r 4 9 2 13;l r 12 9 14 12;b s 5 2 11 5;l w 8 5 8 8",
    "sunder": "b s 3 4 12 13;l r 8 2 6 7;l r 6 7 10 9;l r 10 9 7 15",
    "toss": "d p 8 2;l p 8 4 8 7;l p 8 5 5 3;l p 8 5 11 3;v g 3 14 3 7;v g 13 14 13 7;b s 6 11 10 14",
    "chains": "a k 8 8 6 0 360;d s 14 8;d s 2 8;d s 8 2;d s 8 14;b w 7 7 9 9;v g 11 13 13 11",
    "tangle": "l p 6 1 5 14;l p 10 1 11 14;a k 8 6 4 0 360;a k 8 10 4 0 360;d s 13 10",
    "throw": "l p 4 14 6 8;l p 6 8 4 4;d p 4 2;a g 8 9 6 210 350;d b 13 6;l b 13 8 14 12;v g 13 11 14 15",
    "palm": "b p 5 6 10 12;l p 5 2 5 6;l p 7 1 7 6;l p 9 2 9 6;l p 11 4 10 7;l p 3 8 5 10;a g 7 8 7 300 420",
    "spread": "l w 2 8 13 8;l w 2 8 12 3;l w 2 8 12 13;d s 14 8;d s 13 2;d s 13 14",
    "pin": "l w 8 1 8 11;l s 8 11 8 14;l p 6 1 6 4;l p 10 1 10 4;l g 3 14 6 14;l g 10 14 13 14;l r 5 11 5 13;l r 11 11 11 13",
    "long_shot": "l w 1 8 12 8;d s 14 8;l s 12 6 14 8;l s 12 10 14 8;a k 5 8 3 0 360;a k 10 8 3 0 360",
    "parting": "l w 6 5 14 5;l s 12 3 14 5;l s 12 7 14 5;v g 9 12 2 12;d p 4 4;l p 4 6 4 9",
    "rain": "l w 3 1 3 6;l w 8 3 8 8;l w 13 1 13 6;d s 3 8;d s 8 10;d s 13 8;a g 8 14 6 180 360",
    "bash": "b w 2 3 8 12;l s 2 3 8 3;l s 2 12 8 12;l s 5 5 5 10;l r 11 4 14 2;l r 11 8 15 8;l r 11 11 14 13",
    "parry": "b w 6 4 12 13;l s 6 4 12 4;l s 9 6 9 11;l s 1 2 6 7;l g 5 2 4 5;l g 2 7 5 8;d g 6 8",
    "charge": "b w 8 3 13 12;l s 13 3 13 12;l g 1 5 6 5;l g 0 8 6 8;l g 2 11 6 11",
    "wall": "b w 1 4 5 13;b w 6 3 10 13;b w 11 4 15 13;l s 3 6 3 11;l s 8 5 8 11;l s 13 6 13 11",
}
STANCES = {
    "duelist": "l s 3 13 13 3;l s 3 3 13 13;d g 8 8",
    "tide": "a b 4 9 4 180 360;a b 12 9 4 180 360;a p 8 13 4 180 360",
    "rooted": "l w 8 1 8 9;l g 8 9 3 14;l g 8 9 13 14;l g 8 9 8 15;l w 5 4 8 6;l w 11 3 8 5",
    "flowing": "a b 5 6 4 180 360;a b 11 6 3 0 180;l b 1 11 8 11;v b 7 11 14 11",
    "answering": "v s 2 4 8 7;v g 8 11 14 8;l p 8 2 8 14",
    "grim": "b p 4 2 12 9;d k 6 5;d k 10 5;l p 6 9 6 13;l p 8 9 8 13;l p 10 9 10 13",
    "opening": "d r 8 3;l r 8 4 5 9;l r 8 4 11 9;a r 8 10 4 330 570",
    "finishing": "l r 2 4 9 4;l k 9 4 14 4;l s 6 7 13 14;v s 6 7 14 15",
    "breaker": "a s 8 8 6 0 360;l r 8 1 6 6;l r 6 6 10 9;l r 10 9 8 15",
    "far_eye": "a p 8 10 7 215 325;a p 8 6 7 35 145;b b 7 7 9 9;v g 8 1 14 1",
    "close_eye": "a p 8 10 7 215 325;a p 8 6 7 35 145;b r 6 6 10 10",
    "bulwark": "b w 3 2 13 9;l w 4 10 8 14;l w 12 10 8 14;l s 3 2 13 2;l s 8 4 8 11;l s 5 6 11 6",
    "thorns": "b w 5 5 11 11;l s 8 1 8 4;l s 8 12 8 15;l s 1 8 4 8;l s 12 8 15 8;l s 3 3 5 5;l s 13 3 11 5;l s 3 13 5 11;l s 13 13 11 11",
}


def picture(strokes):
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))

    def dot(x, y, color):
        x, y = round(x), round(y)
        if 0 <= x < 16 and 0 <= y < 16:
            shade = 1 if (x + y) % 5 else 0.86
            image.putpixel((x, y), tuple(int(c * shade) for c in COLORS[color]) + (255,))

    def line(x0, y0, x1, y1, color):
        steps = int(max(abs(x1 - x0), abs(y1 - y0), 1))
        for i in range(steps + 1):
            dot(x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps, color)

    for stroke in strokes.split(";"):
        kind, color, *rest = stroke.split()
        n = [float(v) for v in rest]
        if kind == "l":
            line(*n, color)
        elif kind == "d":
            for dx in (0, 1):
                for dy in (0, 1):
                    dot(n[0] + dx, n[1] + dy, color)
        elif kind == "b":
            for y in range(int(n[1]), int(n[3]) + 1):
                line(n[0], y, n[2], y, color)
        elif kind == "a":
            x, y, r, start, stop = n
            for i in range(120):
                angle = math.radians(start + (stop - start) * i / 119)
                dot(x + math.cos(angle) * r, y + math.sin(angle) * r, color)
        elif kind == "v":
            line(*n, color)
            back = math.atan2(n[1] - n[3], n[0] - n[2])
            for turn in (-0.7, 0.7):
                line(n[2], n[3], n[2] + math.cos(back + turn) * 3, n[3] + math.sin(back + turn) * 3, color)
    drawn = image.copy()
    for y in range(16):
        for x in range(16):
            if not drawn.getpixel((x, y))[3] and any(0 <= x + a < 16 and 0 <= y + b < 16 and drawn.getpixel((x + a, y + b))[3] for a, b in ((0, 1), (1, 0), (0, -1), (-1, 0))):
                image.putpixel((x, y), OUTLINE)
    return image


def manual():
    """A worn book with two crossed blades on it."""
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    cover, light, dark, page = (112, 44, 40, 255), (150, 66, 56, 255), (66, 24, 26, 255), (226, 212, 176, 255)
    for y in range(1, 15):
        for x in range(2, 14):
            edge = x == 2 or y in (1, 14) or x == 13
            image.putpixel((x, y), dark if edge else light if x == 4 or y == 2 else cover)
    for y in range(3, 14):
        image.putpixel((12, y), page if y % 2 else (196, 180, 142, 255))
    for i in range(7):
        image.putpixel((5 + i - (i == 6), 4 + i), COLORS["s"] + (255,))
        image.putpixel((11 - i, 4 + i), COLORS["s"] + (255,))
    for x, y in ((5, 11), (11, 11), (6, 10), (10, 10)):
        image.putpixel((x, y), COLORS["g"] + (255,))
    return image


def main():
    client = ROOT / "client/resources/assets/dfworlds/textures/gui/moves"
    client.mkdir(parents=True, exist_ok=True)
    every = {**MOVES, **{"stance_" + name: strokes for name, strokes in STANCES.items()}}
    for name, strokes in every.items():
        picture(strokes).save(client / f"{name}.png")
    manual().save(ROOT / "main/resources/assets/dfworlds/textures/item/fighting_manual.png")
    if len(sys.argv) > 1:
        # All of them side by side, to look at.
        sheet = Image.new("RGBA", (12 * 72, 4 * 72), (52, 52, 58, 255))
        for i, picked in enumerate([picture(s) for s in every.values()] + [manual()]):
            sheet.alpha_composite(picked.resize((64, 64), Image.NEAREST), (i % 12 * 72 + 4, i // 12 * 72 + 4))
        sheet.save(sys.argv[1])


if __name__ == "__main__":
    main()
