#!/usr/bin/env python3
"""Writes everything about cage traps that is data: pictures, models, recipe, tags and names, and what each animal eats.

The pictures are drawn here, so none of them is taken from Minecraft. The result is the same on every run. Needs Pillow.
"""
import json
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/dfworlds"
DATA = ROOT / "data"


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t") + "\n")


def save(name, image):
    path = ASSETS / f"textures/block/{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


# --- Pictures ----------------------------------------------------------------------------------------------------------

IRON = [(58, 60, 66), (84, 87, 94), (118, 122, 130), (158, 163, 172)]
WOOD = [(70, 50, 32), (92, 66, 42), (110, 80, 52)]


def floor():
    """Planks in an iron frame, with a plate in the middle that gives way."""
    rng = random.Random(7)
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            if edge == 0:
                color = IRON[2 if x == 0 or y == 0 else 0]
            elif edge == 1:
                color = IRON[1]
            elif 5 <= x <= 10 and 5 <= y <= 10:
                color = IRON[3 if x == 5 or y == 5 else 0 if x == 10 or y == 10 else 2]
            else:
                color = WOOD[0] if y % 4 == 1 else WOOD[1 + (rng.random() < 0.4)]
            image.putpixel((x, y), color + (255,))
    return image


def bars():
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            if x % 4 == 0 or x % 4 == 1 and x < 15 or x == 15:
                image.putpixel((x, y), IRON[3 if x % 4 == 0 and x < 15 else 1] + (255,))
            if y in (0, 1, 14, 15):
                image.putpixel((x, y), IRON[2 if y in (0, 14) else 0] + (255,))
    return image


save("cage_floor", floor())
save("cage_bars", bars())

# --- Models ------------------------------------------------------------------------------------------------------------

BASE = {"from": [0, 0, 0], "to": [16, 2, 16], "faces": {
    "down": {"texture": "#floor", "cullface": "down"}, "up": {"texture": "#floor"},
    **{side: {"texture": "#floor", "uv": [0, 0, 16, 2], "cullface": side} for side in ("north", "south", "west", "east")}}}


def wall(box, faces):
    return {"from": box[:3], "to": box[3:], "shade": False, "faces": {face: {"texture": "#bars"} for face in faces}}


def lying(box, uv):
    """The walls, folded down on the floor until something steps on the plate."""
    return {"from": box[:3], "to": box[3:], "faces": {"up": {"texture": "#bars", "uv": uv}}}


TEXTURES = {"floor": "dfworlds:block/cage_floor", "bars": "dfworlds:block/cage_bars", "particle": "dfworlds:block/cage_floor"}
write(ASSETS / "models/block/cage_open.json", {"parent": "minecraft:block/block", "textures": TEXTURES, "elements": [
    BASE, lying([0, 2.2, 0, 16, 2.2, 4], [0, 0, 16, 4]), lying([0, 2.2, 12, 16, 2.2, 16], [0, 12, 16, 16])]})
write(ASSETS / "models/block/cage_closed.json", {"parent": "minecraft:block/block", "textures": TEXTURES, "elements": [
    BASE,
    {"from": [0, 14, 0], "to": [16, 16, 16], "faces": {
        "up": {"texture": "#floor", "cullface": "up"}, "down": {"texture": "#floor"},
        **{side: {"texture": "#floor", "uv": [0, 0, 16, 2], "cullface": side} for side in ("north", "south", "west", "east")}}},
    wall([0, 2, 0.1, 16, 14, 0.1], ("north", "south")), wall([0, 2, 15.9, 16, 14, 15.9], ("north", "south")),
    wall([0.1, 2, 0, 0.1, 14, 16], ("west", "east")), wall([15.9, 2, 0, 15.9, 14, 16], ("west", "east"))]})
write(ASSETS / "blockstates/cage.json", {"variants": {
    "closed=false": {"model": "dfworlds:block/cage_open"}, "closed=true": {"model": "dfworlds:block/cage_closed"}}})
write(ASSETS / "items/cage.json", {"model": {"type": "minecraft:model", "model": "dfworlds:block/cage_closed"}})

# --- Recipe, tags and names ----------------------------------------------------------------------------------------------

write(DATA / "dfworlds/recipe/cage.json", {"type": "minecraft:crafting_shaped", "category": "misc",
    "key": {"#": "minecraft:iron_bars", "P": "#minecraft:planks", "H": "minecraft:tripwire_hook"}, "pattern": ["###", "#H#", "PPP"], "result": {"id": "dfworlds:cage"}})
write(DATA / "dfworlds/advancement/recipes/cage.json", {
    "parent": "minecraft:recipes/root",
    "criteria": {
        "has_ingredient": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": "minecraft:iron_ingot"}]}},
        "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": "dfworlds:cage"}}},
    "requirements": [["has_the_recipe", "has_ingredient"]],
    "rewards": {"recipes": ["dfworlds:cage"]}})
write(DATA / "dfworlds/tags/item/animal_food/meat.json", {"values": ["#minecraft:meat"]})
write(DATA / "dfworlds/tags/item/animal_food/fish.json", {"values": ["#minecraft:fishes", "minecraft:tropical_fish_bucket"]})
write(DATA / "dfworlds/tags/item/animal_food/greens.json", {"values": [
    "minecraft:wheat", "minecraft:wheat_seeds", "minecraft:beetroot_seeds", "minecraft:melon_seeds", "minecraft:pumpkin_seeds", "minecraft:torchflower_seeds",
    "minecraft:carrot", "minecraft:potato", "minecraft:beetroot", "minecraft:apple", "minecraft:melon_slice", "minecraft:sweet_berries", "minecraft:glow_berries",
    "minecraft:hay_block", "minecraft:bamboo", "minecraft:cactus", "minecraft:brown_mushroom", "minecraft:red_mushroom",
    "dfworlds:plump_helmet", "dfworlds:cave_wheat", "dfworlds:sweet_pod", "dfworlds:pig_tail", "dfworlds:quarry_bush"]})
pickaxe = DATA / "minecraft/tags/block/mineable/pickaxe.json"
values = json.loads(pickaxe.read_text())["values"]
write(pickaxe, {"values": values + ["dfworlds:cage"] * ("dfworlds:cage" not in values)})

lang = ASSETS / "lang/en_us.json"
write(lang, json.loads(lang.read_text()) | {
    "block.dfworlds.cage": "Cage Trap",
    "gamerule.dfworlds.war_animals": "Raiders and patrols bring war animals",
    "gamerule.dfworlds.war_animals.description": "Goblins ride beak dogs, humans horses and elves unicorns. Dwarves bring dogs.",
    "gamerule.dfworlds.training_fades": "Trained animals forget",
    "gamerule.dfworlds.training_fades.description": "Without regular lessons, they go wild again. Those that learned it young never forget."})
