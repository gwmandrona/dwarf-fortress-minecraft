# New worlds

The mod can make worlds itself, without Dwarf Fortress. **A new world** on the page **Choose a World...** makes one from a number. It takes about three seconds. The same number gives the same world in the same version of the mod.

The code is in `core/.../genesis` and needs no Minecraft. It fills the same data model as the reader of exports, so everything else in the mod treats a new world like an exported one.

## How a world is made

| Step | Class | What it does |
| --- | --- | --- |
| Land | `Lands` | 65 x 65 tiles, sea all around. Height comes first, then warmth and rain, then the way the water runs, and biomes from all of that. Mountains stop the rain, rivers run downhill to the sea or into each other, and hollows become lakes |
| Names | `Tongue` | Each people gets sounds of its own. Places and bynames are English words from the mod's own lists |
| First 60 years | `Peoples` | Two or three nations each of dwarves and humans, two each of elves and goblins, one or two of kobolds. They settle where they like the land, and get gods, temples, rulers, families, jobs, friends, grudges, roads, first wars and ruins. Then come beasts and their lairs, a necromancer's tower, bandits, tombs, a vault, artifacts and books |
| Next 40 years | `Genesis` | [The living world](living-world.md) runs without a player: towns are founded and lost, wars break out, rulers have heirs, prophets preach. The 40 bloodiest battles leave battlefields |

How much is sea, mountain, good and evil is set by share and not by height, so no number gives a world without one of them. `Genesis.faultOf` lists what every world must have. A world that lacks something is thrown away, and the next attempt with the same number begins.

## In a saved game

The world is stored in the save as `dfworlds-world.bin`, about 200 KB (`WorldFile`). The game always reads it from there, so a later version of the mod can make other worlds without changing yours. The file names each part, so parts that are added later are just empty in old files.

The generator's name in the save is `new/<version>/<number>`. Raise `Genesis.VERSION` in each release where something changed that worlds depend on. That includes `living`, because the last 40 years come from there.

The land depends on that name, and runes, brews, beasts and more depend on the world's own name. Minecraft's seed only changes what happens after you arrive.

## What is still missing

An exported world with a long history has more to it: hundreds of books, holidays with their own stories, vampires and werebeasts from old curses, ages of the world, and family lines over centuries.

## Tests

`GenesisTest` makes a dozen worlds and checks that rivers run downhill, that nobody belongs to a group that does not exist, that families make sense, that there are guilds, dungeons, battles and beasts, and that a stored world is the same as the one that was made. `NewWorldClientTest` picks one in the real game, plays in it and comes back.
