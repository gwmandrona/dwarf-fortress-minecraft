#!/usr/bin/env python3
"""Draws the frames of the mod's own screens. Needs Pillow. The result is the same on every run.

The sheet is 512 x 512: the panel at 0,0 (316 x 204), the conversation box at 0,208 (316 x 122), the spine at 320,64
(12 x 204), and the tabs at 320,0 and 352,0 (28 x 28), unselected first.
"""
import pathlib
import random

from PIL import Image

OUT = pathlib.Path(__file__).parent.parent / "src/client/resources/assets/dfworlds/textures/gui"
PANEL, TALK, TAB = (316, 204), (316, 122), (28, 28)


def rgb(value):
    return value >> 16 & 255, value >> 8 & 255, value & 255, 255


def speckle(image, box, tones, seed, cell=2):
    """Fills a box with soft patches made of a few tones, like Minecraft's own textures."""
    rng = random.Random(seed)
    x0, y0, x1, y1 = box
    columns, rows = (x1 - x0) // cell + 2, (y1 - y0) // cell + 2
    field = [[rng.random() for _ in range(columns)] for _ in range(rows)]
    for y in range(y0, y1):
        for x in range(x0, x1):
            cx, cy = (x - x0) // cell, (y - y0) // cell
            near = (field[cy][cx] * 2 + field[cy][min(cx + 1, columns - 1)] + field[min(cy + 1, rows - 1)][cx]) / 4
            tone = min(len(tones) - 1, max(0, int((near - 0.25) * 2 * len(tones))))
            image.putpixel((x, y), rgb(tones[tone]))


def outline(image, box, top_left, bottom_right=None):
    x0, y0, x1, y1 = box
    bottom_right = top_left if bottom_right is None else bottom_right
    for x in range(x0, x1):
        image.putpixel((x, y0), rgb(top_left))
        image.putpixel((x, y1 - 1), rgb(bottom_right))
    for y in range(y0, y1):
        image.putpixel((x0, y), rgb(top_left))
        image.putpixel((x1 - 1, y), rgb(bottom_right))


def clip_corners(image, box, size=2):
    x0, y0, x1, y1 = box
    for i in range(size):
        for j in range(size - i):
            for x, y in ((x0 + i, y0 + j), (x1 - 1 - i, y0 + j), (x0 + i, y1 - 1 - j), (x1 - 1 - i, y1 - 1 - j)):
                image.putpixel((x, y), (0, 0, 0, 0))


def inset(box, by):
    return box[0] + by, box[1] + by, box[2] - by, box[3] - by


def slab(image, at, size, seed):
    """Smoothed dark stone with an engraved band of gold, as a dwarf would carve it."""
    box = (at[0], at[1], at[0] + size[0], at[1] + size[1])
    speckle(image, box, (0x4a4a50, 0x505057, 0x56565e, 0x5c5c64), seed)
    outline(image, box, 0x141418)
    outline(image, inset(box, 1), 0x85858f, 0x2c2c32)
    clip_corners(image, box)
    x0, y0, x1, y1 = box
    for x in range(x0 + 6, x1 - 6):
        step = (x - x0) % 8
        for y in (y0 + 3 + (step in (2, 3, 4, 5)), y1 - 4 - (step in (2, 3, 4, 5))):
            image.putpixel((x, y), rgb(0xc9a040 if step % 4 else 0xf0cf6a))
    for y in range(y0 + 6, y1 - 6):
        step = (y - y0) % 8
        for x in (x0 + 3 + (step in (2, 3, 4, 5)), x1 - 4 - (step in (2, 3, 4, 5))):
            image.putpixel((x, y), rgb(0xc9a040 if step % 4 else 0xf0cf6a))
    outline(image, inset(box, 6), 0x18181c, 0x6c6c76)
    speckle(image, inset(box, 7), (0x26262b, 0x29292f, 0x2c2c32, 0x2f2f36), seed + 1, 3)


def tab(image, at, selected, frame, fill, light, dark):
    box = (at[0], at[1], at[0] + TAB[0], at[1] + TAB[1])
    speckle(image, box, fill, 7 + selected)
    outline(image, box, frame)
    outline(image, inset(box, 1), light, dark)
    clip_corners(image, (box[0], box[1], box[2], box[3] + 4))


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    stone = Image.new("RGBA", (512, 512))
    slab(stone, (0, 0), PANEL, 21)
    slab(stone, (0, 208), TALK, 31)
    for y in range(PANEL[1] - 14):
        for x, tone in ((5, 0x18181c), (6, 0x4a4a52)):
            stone.putpixel((320 + x, 64 + y), rgb(tone))
    tab(stone, (320, 0), False, 0x141418, (0x36363c, 0x3a3a40, 0x3e3e45), 0x5a5a62, 0x242428)
    tab(stone, (352, 0), True, 0x141418, (0x5c5c64, 0x62626b, 0x686871), 0x9a9aa4, 0x3c3c44)
    stone.save(OUT / "slab.png")


if __name__ == "__main__":
    main()
