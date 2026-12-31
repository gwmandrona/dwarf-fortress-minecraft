# New worlds

The mod can make worlds itself, without Dwarf Fortress. A new game plays in one unless you choose another world or have one of your own in the `dfworlds` folder. **A new world** on the page **Choose a World...** makes one from a number. It takes about five seconds, and the page shows which year has come. The same number gives the same world in the same version of the mod.

The code is in `core/.../genesis` and needs no Minecraft. It fills the same data model as the reader of exports, so everything else in the mod treats a new world like an exported one.

## How a world is made

| Step | Class | What it does |
| --- | --- | --- |
| Land | `Lands` | 65 x 65 tiles, sea all around. Height comes first, then warmth and rain, then the way the water runs, and biomes from all of that. Mountains stop the rain, rivers run downhill to the sea or into each other, and hollows become lakes |
| Names | `Tongue` | Each people gets sounds of its own. Places and bynames are English words from the mod's own lists |
| First towns | `Peoples` | Two or three nations each of dwarves and humans, two each of elves and goblins, one or two of kobolds. They settle where they like the land and get gods. Beasts have their lairs from the start |
| 200 to 300 years | `Centuries` | See below |
| The people of today | `Peoples` | Families, jobs, friends, priests, roads, bandits, tombs and a vault, from what the centuries left |
| Last 25 years | `Genesis` | [The living world](living-world.md) runs without a player: towns are founded and lost, wars break out, rulers have heirs, prophets preach. The 40 bloodiest battles leave battlefields |

## The centuries

`Centuries` tells history year by year. Each year, everything that can happen is put in a random order and gets its chance:

- **Realms** found towns, grow, reclaim ruins and wage wars for land or revenge. A town that falls is plundered, taken or destroyed. A large realm can break in two, and one without towns is gone for good. Dwarves, humans, elves and goblins never get close to dying out.
- **Families.** Rulers and leaders of towns have children who come after them. Children do not forgive whoever killed a parent, and a realm goes to war over its ruler.
- **Beasts** attack what is near their lairs, until a hero kills them. Dragons take treasures home.
- **Those who will not die.** Whoever defiles a temple is cursed to be a vampire or a werebeast. Scholars of death raise towers, teach others and attack towns, and armies break some of the towers open.
- **Plots, plagues and thefts,** with those who ordered them, those who did them and those who were caught.
- **Works.** Temples, artifacts and hundreds of books. The books are about what people talked about at the time.
- **Holidays** begin with a real event, such as a battle won, and fall into the season it happened in. Ask at a festival, and people tell you.
- **Ages** are named at the end after what a time had more of than others: wars, plagues, new towns, or one beast.

`Annals` writes everything down in the form of an export. It is faster and harsher than the living world, which protects towns because a player could be in one.

## What every world has

How much is sea, mountain, good and evil is set by share and not by height, so no number gives a world without one of them. `Genesis.faultOf` lists what every world must have. A world that lacks something is thrown away, and the next attempt with the same number begins.

## In a saved game

The world is stored in the save as `dfworlds-world.bin`, about 400 KB (`WorldFile`). The game always reads it from there, so a later version of the mod can make other worlds without changing yours. The file names each part, so parts that are added later are just empty in old files.

The generator's name in the save is `new/<version>/<number>`. Raise `Genesis.VERSION` in each release where something changed that worlds depend on. That includes `living`, because the last 25 years come from there.

If you re-create a game in Minecraft whose world an older version made, the new game gets a new world of today's version, because the old one is only stored in the old save.

The land depends on that name, and runes, brews, beasts and more depend on the world's own name. Minecraft's seed only changes what happens after you arrive.

## What is still missing

An export of a large world still has more people in it: The Realms of Soul knows about 6,100, a new world about 3,500.

## Tests

`GenesisTest` makes a dozen worlds and checks that rivers run downhill, that nobody belongs to a group that does not exist, that families make sense, that the dead rule nothing, that holidays remember something, that there are ages, ruins, vampires, guilds, dungeons, battles and beasts, and that a stored world is the same as the one that was made. `NewWorldClientTest` picks one in the real game, plays in it and comes back.
