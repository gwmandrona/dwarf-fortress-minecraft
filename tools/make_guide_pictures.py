#!/usr/bin/env python3
"""Makes the pictures of the guide from screenshots.

    python3 tools/make_guide_pictures.py <folder with screenshots> [name ...]

Screenshots are not in the repository. The client tests take them, see docs/guide.md. Each picture is a cut from one of
them, 16 by 9, small enough for the mod. Without names it makes all that it has a screenshot for.
"""
import pathlib
import sys

from PIL import Image

SIZE = (400, 225)
COLORS = 128
OUT = pathlib.Path(__file__).parent.parent / "src/client/resources/assets/dfworlds/textures/guide"

# How much of the screenshot to show: left, top and width, in parts of its width and height.
WORLD = (0.17, 0.08, 0.64)
SLAB = (0.1, 0.07, 0.8)
TALK = (0.13, 0.22, 0.74)
WHOLE = (0, 0, 1)

PICTURES = {
    "town": ("buildings/first-houses-1.png", WHOLE),
    "worlds": ("new-world/new-world-number.png", SLAB),
    "journal": ("jobs/jobs-journal.png", SLAB),
    "screen": ("hud/hud-trouble.png", WHOLE),
    "compass": ("hud/hud-trouble.png", (0.3, 0, 0.4)),
    "legends": ("legends/legends-search.png", SLAB),
    "talk": ("real-world/11-town-talk.png", TALK),
    "promise": ("coins/coins-quest.png", TALK),
    "relationships": ("town-life/relationships.png", SLAB),
    "family": ("family-lines/family-tree.png", SLAB),
    "companions": ("companions/companion-joined.png", TALK),
    "statue": ("legend/legend-statue.png", WORLD),
    "towns-streets": ("new-world/new-world-town.png", (0.43, 0.38, 0.38)),
    "growth": ("town-growth/growth-house-half.png", (0.1, 0, 0.7)),
    "tavern": ("town-life/town-tavern.png", WORLD),
    "shortage": ("shortages/shortage-food-square.png", WORLD),
    "winter": ("seasons/season-winter-town.png", (0.08, 0.1, 0.72)),
    "festival": ("seasons/festival-square.png", (0.15, 0.13, 0.6)),
    "mood": ("moods/mood-and-artifact.png", (0.13, 0.02, 0.8)),
    "wounds": ("hud/hud-hurt.png", (0, 0, 0.45)),
    "banker": ("coins/coins-banker.png", TALK),
    "trading-hall": ("trading-halls/hall-in-HUMAN.png", WHOLE),
    "job-board": ("jobs/jobs-board.png", SLAB),
    "finds": ("trading-halls/trade-rarities.png", SLAB),
    "house": ("property/property-built.png", (0.18, 0.05, 0.64)),
    "world-map": ("wild-lands/wilds-map.png", SLAB),
    "caravan": ("caravans/on-the-road.png", (0.14, 0.2, 0.6)),
    "army": ("armies/army-camp.png", (0.1, 0.12, 0.7)),
    "grave": ("walk-in-history/read.jpg", (0.12, 0.06, 0.65)),
    "ruin": ("dungeons/lost-above.png", WHOLE),
    "goblins": ("real-world/14-dark-fortress.png", (0.05, 0.12, 0.78)),
    "alchemy-bench": ("alchemy/alchemy-bench.png", (0.3, 0.08, 0.6)),
    "alchemy-boiling": ("alchemy/alchemy-boiling.png", SLAB),
    "alchemy-notes": ("alchemy/alchemy-substances.png", SLAB),
    "alchemy-flask": ("alchemy/alchemy-flask.png", (0.1, 0.12, 0.66)),
    "rune-stones": ("runes/rune-stones.png", (0.28, 0.12, 0.46)),
    "rune-notes": ("runes/rune-candidates.png", SLAB),
    "rune-carving": ("runes/rune-carving.png", SLAB),
    "kitchen-room": ("cooking/kitchen-room.png", (0.02, 0.1, 0.88)),
    "kitchen-table": ("cooking/kitchen-table.png", (0.12, 0.12, 0.76)),
    "kitchen-pot": ("cooking/kitchen-cooking.png", SLAB),
    "kitchen-cookbook": ("cooking/kitchen-cookbook.png", SLAB),
    "hunt-page": ("hunting/hunt-page.png", SLAB),
    "hunt-list": ("hunting/hunt-page-dragon.png", SLAB),
    "hunt-body": ("hunting/hunt-body.png", (0.12, 0.1, 0.66)),
    "hunt-tracks": ("hunting/hunt-tracks.png", (0.12, 0.1, 0.66)),
    "skills": ("skills/skills-combat.png", SLAB),
    "dragon": ("megabeasts/dragon-fire.png", WORLD),
    "night": ("night-creatures/night-warning.jpg", (0.12, 0.07, 0.64)),
    "legendary-monsters": ("legendary-monsters/the-eight.png", (0, 0, 0.72)),
    "forgotten-beasts": ("unique-beasts/bodies-2.png", (0.17, 0, 0.64)),
    "night-troll": ("night-creatures/night-carried.jpg", WORLD),
    "experiments": ("night-creatures/night-experiments.jpg", WORLD),
    "raised-dead": ("books/raised-dead.png", WORLD),
    "library": ("books/library.png", WORLD),
    "slab": ("books/slab.png", (0.2, 0, 0.6)),
    "vampire": ("curses/vampire-unmasked.png", WORLD),
    "werewolf": ("curses/werewolf.png", WORLD),
    "plot": ("villains/plot-journal-3.png", SLAB),
    "cult": ("living-faiths/cult.png", (0.25, 0.15, 0.5)),
    "temple": ("living-faiths/temple.png", (0.22, 0.15, 0.55)),
    "prophet": ("living-faiths/sermon.png", (0.15, 0.08, 0.6)),
    "moves": ("fighting/moves-page.png", SLAB),
    "sign": ("fighting/moves-sign-heavy.png", (0.18, 0.12, 0.62)),
    "master": ("fighting/moves-duel-0.png", (0.1, 0.05, 0.68)),
    "metals": ("metals/metals-gear.png", (0.14, 0.08, 0.7)),
    "weapon-types": ("alloys/alloys-hold-from-outside.png", (0.1, 0.12, 0.62)),
    "alloys": ("alloys/alloys-colors.png", (0.02, 0.05, 0.96)),
    "crucible": ("alloys/alloys-smithy.png", (0, 0.05, 0.8)),
    "soft-metals": ("alloys/crucible-notes-some.png", (0.16, 0.16, 0.68)),
    "heirloom": ("alloys/alloys-tooltip-0.png", (0.3, 0.17, 0.46)),
    "spire": ("underworld/underworld-open.png", (0.05, 0, 0.8)),
    "spire-warning": ("underworld/underworld-warning.png", (0, 0.35, 0.62)),
    "quality": ("metals/metals-quality.png", (0.25, 0.15, 0.65)),
    "order": ("metals/metals-order-arms.png", TALK),
    "taming": ("animals/cages.png", (0.05, 0.12, 0.8)),
    "riding": ("animals/ride-cave_dragon.png", (0.2, 0.2, 0.55)),
    "hunting-ground": ("wild-lands/wilds-beast-5.png", (0.14, 0.2, 0.68)),
    "cursed-land": ("cursed-lands/cursed-cloud-afar.png", (0.05, 0.12, 0.75)),
    "dungeon": ("dungeons/tomb-above.png", (0.15, 0.15, 0.7)),
    "riddle": ("dungeons/tomb-gallery.png", WHOLE),
    "hoard": ("dungeons/tomb-master.png", (0.1, 0.1, 0.8)),
    "cavern": ("caverns/caverns-growth-2.png", (0.02, 0.1, 0.8)),
    "cavern-crops": ("caverns/caverns-crops.png", (0.1, 0.2, 0.6)),
    "tribe": ("caverns/caverns-camp-2.png", (0.1, 0.1, 0.7)),
    "realm": ("rise-to-power/swear.png", TALK),
    "fortress": ("fortress/fortress-work.png", (0.05, 0.12, 0.75)),
    "settlers": ("deeper-fortress/fortress-noble.png", SLAB),
    "orders": ("deeper-fortress/fortress-order-house.png", (0, 0.08, 0.86)),
    "mechanism": ("machines/links.png", (0.1, 0.15, 0.8)),
    "water-wheel": ("machines/mill.png", (0.15, 0.1, 0.85)),
    "pump": ("machines/pump.png", (0.1, 0.1, 0.9)),
    "drawbridge": ("machines/gate.png", (0.2, 0.05, 0.75)),
    "traps": ("machines/traps.png", (0, 0.1, 0.9)),
    "hauling": ("machines/track.png", (0, 0, 1)),
    "harbor": ("seas/harbor-with-trader.jpg", (0.1, 0, 0.9)),
    "ship": ("seas/trader-at-sea.jpg", (0.2, 0.15, 0.6)),
    "pirates": ("seas/pirates-alongside.jpg", (0.15, 0.08, 0.7)),
    "settings": ("guide/settings.png", SLAB),
    "guild-hall": ("guilds/guild-hunters.png", WORLD),
    "guild-keeper": ("guilds/guild-talk.png", (0.13, 0.13, 0.74)),
    "guild-den": ("guilds/guild-thieves-below.png", (0, 0.1, 0.78)),
    "guild-lock": ("guilds/guild-lock.png", (0.24, 0.24, 0.52)),
    "threat-seat": ("doom/threat-beast-seat.png", (0.08, 0.1, 0.8)),
    "threat-foothold": ("doom/threat-god-foothold.png", (0.2, 0.2, 0.6)),
    "threat-fight": ("doom/threat-beast-fight.png", (0.04, 0.06, 0.74)),
}


def make(source, name):
    file, (left, top, wide) = PICTURES[name]
    image = Image.open(source / file).convert("RGB")
    x, width = image.width * left, image.width * wide
    height = width * SIZE[1] / SIZE[0]
    y = min(image.height * top, image.height - height)
    if y < 0 or x + width > image.width + 1:
        raise SystemExit(f"{name}: the cut is larger than the screenshot")
    small = image.crop((round(x), round(y), round(x + width), round(y + height))).resize(SIZE, Image.Resampling.LANCZOS)
    small.quantize(COLORS, dither=Image.Dither.NONE).save(OUT / f"{name}.png", optimize=True)
    # Minecraft would show each point of the picture as a square otherwise.
    (OUT / f"{name}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')


if __name__ == "__main__":
    folder = pathlib.Path(sys.argv[1])
    OUT.mkdir(parents=True, exist_ok=True)
    for each in sys.argv[2:] or PICTURES:
        if (folder / PICTURES[each][0]).exists():
            make(folder, each)
        else:
            print("no screenshot for", each)
