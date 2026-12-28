#!/usr/bin/env python3
"""Draws the coins and the pouch, and writes their models and names. The result is the same on every run. Needs Pillow."""
import json
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/dfworlds"

# From dark to light, as red, green and blue.
METALS = {
    "copper": [(74, 34, 18), (136, 68, 38), (186, 104, 62), (224, 142, 92), (250, 190, 146)],
    "silver": [(58, 64, 74), (112, 121, 133), (164, 174, 186), (208, 216, 224), (246, 250, 253)],
    "gold": [(92, 56, 10), (158, 104, 20), (214, 156, 38), (246, 202, 76), (255, 240, 158)],
}
LEATHER = [(42, 25, 14), (78, 48, 27), (112, 72, 41), (146, 99, 60), (180, 131, 87)]

# Numbers are steps from dark to light. The mark in the middle is a pick, as on dwarven coins.
COIN = """
................
................
.....000000.....
...0033333300...
..003444444320..
..034222222310..
.03422111122310.
.03421222212310.
.03422210222310.
.03422102222310.
.03421022222310.
..032222222310..
..002333333100..
...0011111100...
.....000000.....
................"""
POUCH = """
................
.....0....0.....
....032..240....
.....03223 0....
......0330......
.....GGGGGG.....
......0220......
....00233200....
...0234332210...
..023443322110..
..034433222110..
..034332222110..
..023322221110..
..001222111100..
....00000000....
................"""


def draw(name, shape, colors):
    image = Image.new("RGBA", (16, 16))
    for y, row in enumerate(shape.strip("\n").split("\n")):
        for x, step in enumerate(row):
            if step == "G":
                image.putpixel((x, y), METALS["gold"][3 if x < 9 else 1] + (255,))
            elif step.isdigit():
                image.putpixel((x, y), colors[int(step)] + (255,))
    image.save(ASSETS / "textures/item" / f"{name}.png")


def write(path, data):
    path.write_text(json.dumps(data, indent="\t") + "\n")


def main():
    names = {f"{metal}_coin": f"{metal.title()} Coin" for metal in METALS}
    for metal, colors in METALS.items():
        draw(f"{metal}_coin", COIN, colors)
    names["coin_pouch"] = "Coin Pouch"
    draw("coin_pouch", POUCH, LEATHER)
    for name in names:
        write(ASSETS / "models/item" / f"{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"dfworlds:item/{name}"}})
        write(ASSETS / "items" / f"{name}.json", {"model": {"type": "minecraft:model", "model": f"dfworlds:item/{name}"}})
    file = ASSETS / "lang/en_us.json"
    lang = json.loads(file.read_text())
    lang.update({f"item.dfworlds.{name}": title for name, title in names.items()})
    file.write_text(json.dumps(lang, indent="\t", ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
