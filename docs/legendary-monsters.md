# Legendary monsters

The eight great monsters that every Dwarf Fortress world knows have bodies, voices and ways of fighting of their own. They live in their lairs, roam [the land they claim](wild-lands.md) and attack towns, as history has it.

## How they fight

Each has a plain blow, which misses if you are out of reach when it lands. Before anything bigger it stops for about a second and shows what is coming.

| Monster | Health | What it does | What helps |
|---|---|---|---|
| **Dragon** | 300 | Rears its head, then breathes fire up to 14 blocks far. Coils up and hits everyone within 3 blocks with its tail. | Run sideways, a wall, a shield. Step back from the tail. Fire and lava do nothing to it. |
| **Hydra** | 240 | Seven heads bite in turns, each at anyone around. At times they all bite at once. | A head goes limp with every seventh of its health, and fewer heads bite more slowly. After five seconds without a wound it heals 4 health each second. |
| **Roc** | 200 | Rises, dives, carries someone up and lets go about nine blocks high. The wind of its wings throws people and arrows back. | A raised shield turns its claws away. 8 damage make it let go, and so does sneaking. |
| **Bronze colossus** | 240 | Slams the ground. The shock runs outward for 7 blocks. | Jump when it reaches you. Arrows, fire and poison do nothing, blades 60%, a mace and explosions 160%. |
| **Giant** | 180 | Sweeps a tree at everyone in front of it. Kicks whoever stands at its feet high into the air. | Get behind it. |
| **Cyclops** | 160 | Throws boulders up to 26 blocks far. They break no blocks. | Keep moving. An arrow in its eye, from the front, blinds it for 5 seconds. |
| **Ettin** | 180 | Strikes left, right, and then with both clubs. | Step back before the third blow. |
| **Minotaur** | 150 | Scrapes the ground and charges in a straight line. | Step aside. If it runs into a wall, it is dazed for 3.5 seconds and takes half as much damage again. |

A dragon has no wings, and a hydra is gold and red, because that is how Dwarf Fortress describes them. No two of a kind look quite the same: colors and small things follow from the world's name and the figure's id. The first time you see one, the chat describes it.

People who send you after one, or tell you where it lives, add what helps against it. Each leaves something of what it was made of, and a trophy with its name on it.

## Try it

`/df beast dragon` puts one before you. The others are `hydra`, `roc`, `bronze colossus`, `giant`, `cyclops`, `ettin` and `minotaur`. This needs cheats. Any other text makes a [forgotten beast](unique-beasts.md).

## Saves from before

These monsters used to have the bodies of ravagers, iron golems and vindicators. Those get their own when they load, and keep their name, their wounds and their story.

## How it works

What does not need Minecraft is in `core/.../monster`:

- `Breed` is the list of the eight: size, strength, moves, colors and words. `Move` has the times and distances of each move.
- `Sculptor` builds a `Body` from boxes, `Painter` paints its texture, and `Poser` says how each part moves at any moment. Nothing is drawn by hand, so there are no model or texture files.

In the game, `LegendaryBeast` is the creature and `MonsterMoves` holds its moves. `Boulder` is what a cyclops throws. `MonsterRenderer`, `MonsterModel` and `BoulderRenderer` draw them.

To add a move, add it to `Move` with its times, give it to a `Breed`, say what it does in `MonsterMoves.Perform` and how it looks in `Poser`.

## Limits

- Necks, wings and tails reach beyond the box that can be hit. Aim at the body.
- Animals, trolls and yetis with a name still have [the bodies of Minecraft creatures](creatures-and-combat.md#megabeasts). [Night creatures](night-creatures.md) have their own.
- The numbers have not been tried in long play or with several players.
