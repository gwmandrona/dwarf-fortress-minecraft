# The underworld

Dig too deep, and you break into it. The underworld lies below everything else in a world made from an export, and it works in worlds you already play in.

## The spires

Spires of obsidian stand in the magma sea, 165 to 244 blocks below the level of zero. They hold [adamantine](metals-and-smithing.md), the best metal there is. They are far apart: there is at most one in every 176 by 176 blocks.

You can find one in two ways:

- **Ask for rumors.** Once you have heard a first rumor, dwarves in their halls tell you of the spires. Other people do when they have no other rumor left. The nearest spire goes on your map as **Deep metal**. If a demon in your history already got out and settled above, they mention it by name.
- **Dig.** Below about -110, you feel a hum when a spire is within 28 blocks, and learn which way it is.

## Opening it

Taking adamantine from the sides and the top is safe. Digging down the middle is not, and the spire warns you four times on the way. The last warning, near -201, says plainly what happens if you dig on. From -207 down, the next block out of the middle opens the underworld, but never within three seconds of that last warning.

The heart of the spire then falls away, and a shaft with a ladder is left. You stand on a ledge and can still turn back. Hot air carries whoever jumps, so the fall does no harm.

## Down there

It is a wide, dark cave with no water, no map and no sleep. The compass shows the way up and the black hall. Companions do not follow you down. They wait above.

Demons find you wherever you go. They are Minecraft's own monsters, with the names your world has for them:

| Demon | Played by |
| --- | --- |
| Brute | A small ravager |
| Reaver | A wither skeleton |
| Slag | A magma cube |
| Flame | A blaze |

A black hall stands 60 to 85 blocks from the ladder. In it waits the master of the place. If your history has a named demon that lives nowhere above, it is that one. Otherwise a new one gets a name and enters history. It fights like the other [named beasts](creatures-and-combat.md), with a health bar and fire. Behind its throne is a chest with netherite scrap, diamonds and more. If it held an artifact, it drops that.

To leave, climb the ladder.

## What it does to the world

While a shaft is open:

- On most nights, a pack of demons finds you if you are outdoors within 640 blocks of it and not in a town.
- Demons of fire rise when you linger beside the shaft.
- Each season, the master below may fall upon a town around it and kill people there. You hear of it as news.

**To end it, seal the shaft.** Fill one whole layer of it, three by three, with obsidian. Demons do not get through that. If you came from above, the layer you dug through needs only the one block you took out. Half a minute later, history takes note, and the people of the nearest town think better of you. Breaking the seal opens the way again.

**Killing the master** ends its attacks on towns, and halves how often packs come at night.

The game rule `dfworlds:demons` keeps the packs and the flames below. On peaceful, no demons come at all.

To try it out, `/df underworld` opens the nearest spire and takes you to its ledge. It needs cheats.

## Where the code is

- `core/.../terrain/Spire` and `UnderworldTerrain`: where spires stand, and the shape of the cave. Both follow from the export and the seed.
- `core/.../underworld`: warnings, kinds of demons, and the tale people tell.
- `core/.../living/Chronicler.breach` and `demons`: what goes into history, and what comes of it.
- `src/main/.../underworld`: the shaft, the hall, the hints and the demons. `UnderworldData` is saved with the land above.
- `src/main/resources/data/dfworlds/dimension/underworld.json`: the dimension itself. Minecraft adds it to old saves too.

## Not built yet

- Demons that take over a town.
- Anything more to find in the underworld than the hall.
- A different underworld below each shaft. All shafts lead to the same cave, each to its own hall.
