# The caverns

Three caverns lie below each other, around the heights 8, -66 and -140. Each has its own trees, crops, beasts and peoples. All of it also comes to caverns you explored before the mod had any.

## What grows there

| Layer | Trees | Crops |
| --- | --- | --- |
| First | Tower-caps, fungiwood | Plump helmets, cave wheat, sweet pods |
| Second | Spore trees, tunnel tubes | Plump helmets, pig tails, dimple cups |
| Third | Black-caps, nether-caps, blood thorns | Plump helmets, dimple cups, quarry bushes |

Trees are made of Minecraft's blocks, and the crops are new. Plump helmets, sweet pods and quarry bushes are food. Three cave wheat make bread. Sweet pods give sugar, pig tails string, and dimple cups blue dye.

A crop grows on dirt, mud, moss, mycelium, podzol and nylium. It spreads slowly where the light is 12 or less, until about six stand close together. So a few of them in a dark cellar make a farm.

Old land gets its trees and crops once, a while after you come near. Nothing grows in a chunk where you have dug or built, nor beside a torch.

## Beasts

They are Minecraft's own creatures, in other sizes and with a few habits of their own.

| Beast | Layers | Played by | |
| --- | --- | --- | --- |
| Elk bird | 1 to 3 | Chicken | Calm |
| Draltha | 1, 2 | Camel | Calm |
| Giant bat | 1, 2 | Bat | Calm |
| Giant olm | 1, 2 | Axolotl | Calm, lives in the lakes |
| Rutherer | 2, 3 | Sniffer | Calm |
| Cave floater | 2, 3 | Small happy ghast | Calm. Bursts into poison when killed |
| Reacher | 2, 3 | Enderman | Calm until you look it in the eye |
| Troglodyte | 1, 2 | Small piglin brute | Fierce, comes in groups |
| Creeper | all | Itself | |
| Blind cave bear | 1, 2 | Polar bear | Fierce |
| Voracious cave crawler | 2, 3 | Large silverfish | Fierce |
| Blind cave ogre | 2, 3 | Large piglin brute | Fierce |
| Green devourer | 2, 3 | Slime | Fierce |
| Hungry head | 3 | Small ghast that bites | Fierce, comes in swarms |
| Giant cave spider | 1, 2 | Large cave spider | Rare and deadly. Throws webs |
| Cave dragon | 3 | Ravager | Rare and deadly |

Up to six calm and eight fierce ones are around a player, and at most one of the deadly kinds. Fierce ones appear only in full darkness and keep 34 blocks away from a camp. Ones that nobody is near go away, unless you fed, tied up or named them. Many of them can be [caught, trained and ridden](animals.md). The setting [Cavern beasts](settings.md) makes them fewer or more, or gives the caverns back to Minecraft's monsters.

## Peoples

Rodent, bat, cave swallow and amphibian men live high up, antmen, cave fish and olm men below them, and reptile and serpent men at the bottom. A tribe is five to eight strong and lives in huts around a fire. There is at most one in every 176 by 176 blocks of a layer. Its camp goes on your map when you find it. A tribe never settles where someone has dug, built or placed a light.

They do not speak your language, so what counts is what you do:

| Trust | They |
| --- | --- |
| -20 or less | Attack you on sight. If you hold a good gift, they wait, unless you harmed them very badly |
| up to 9 | Only watch you. You can offer them gifts |
| from 10 | Talk and trade with you, tell you about the land, and may ask for help |
| from 40 | Are friends. They show you their best goods, and fight what attacks you near their camp |

- One in five tribes likes strangers from the start. A quarter attacks them.
- **Gifts** earn trust, and less with each one on the same day. They want what does not exist down there: metal, glass, leather, coal and food. Each people has a favorite food.
- **Trade** is barter, because they have no use for emeralds. Their stock comes back each day.
- **The beast.** Ask what troubles them, and they send you after a beast in its lair. Killing it earns 30 trust and a present.
- **Harm.** A blow costs 15, a death 40, and opening their stores while they watch costs 20. They stay angry for a minute, and never forget. The dead are replaced after a day each, as long as someone is left. If nobody is, the tribe is gone, and its stores are free to take.

## Trying it

`/df cavern 1`, `2` or `3` takes you to the nearest camp of that layer. It needs cheats.

## For other parts of the mod

- Everything that follows from the land alone is in `core/.../cavern` and `CavernGrowth`: where tribes live, what their camp looks like, what they barter. So the same world always has the same tribes. `TribeData` saves only what happened since.
- `CavernBodies` says which mob plays which creature. `CavernBodies.beastOf(mob)` and `peopleOf(entity)` tell what someone is, and every nameless beast has the tag `dfworlds.cavern_beast`. A beast that is made persistent is never cleared away.
- `DfTerrain.cavernLayerAt`, `cavernFloor`, `cavernHeight`, `cavernLake` and `wayDown` describe a layer without loading chunks.
- `tools/make_plants.py` writes the pictures, recipes and names of the crops, and the skins of the peoples.
- Which creature lives in which layer follows the [Dwarf Fortress wiki](https://dwarffortresswiki.org/index.php/Cavern). For the peoples it names no layers, so theirs are a choice of this mod.
