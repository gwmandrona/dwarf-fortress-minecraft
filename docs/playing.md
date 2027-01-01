# Playing

You need Minecraft Java Edition. The mod comes with worlds to play in and makes new ones, so you only need Dwarf Fortress if you want to bring your own from there. To start right away, do part 1 and go on to [part 4](#4-create-the-minecraft-world).

## 1. Install the mod

### With the CurseForge app

1. In the [CurseForge app](https://www.curseforge.com/download/app), open **Minecraft** and click **Create**.
2. Set the game version to **26.4.1** and the modloader to **Fabric**, keep the loader version it suggests, name the profile, and create it.
3. Open the profile, click **Add More Content**, and install **Fabric API**. The mod does not start without it.
4. Open the profile's menu and choose **Open Folder**. Everything this profile uses is in here.
5. Put the mod's file, `dfworlds-<version>.jar`, in the `mods` folder. The mod is not on CurseForge, so you can't find it by searching there. There is no release yet, so [build it](../README.md#building-it-yourself).
6. Click **Play**. The first start also creates the `dfworlds` folder that you need in part 3, next to `mods`.

If you can't find **Open Folder**, the profile's folder is normally `C:\Users\<you>\curseforge\minecraft\Instances\<profile name>` on Windows and `Documents/curseforge/minecraft/Instances/<profile name>` in your home folder on macOS and Linux.

**To update the mod**, close Minecraft, delete the old `dfworlds` file from `mods`, and put the new one in. Your saves and exports are kept. Land you have already visited stays as it was, so you may need a new world to see changes to terrain and towns.

### With the Minecraft Launcher

1. Install [Fabric](https://fabricmc.net/use/installer/) for Minecraft **26.4.1**. This adds a Fabric profile to the launcher.
2. Put `dfworlds-<version>.jar` and [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.1 in your `mods` folder:
   - Windows: `%appdata%\.minecraft\mods`
   - macOS: `~/Library/Application Support/minecraft/mods`
   - Linux: `~/.minecraft/mods`
3. Start Minecraft with the Fabric profile.

Minecraft 26.4 works as well as 26.4.1.

## 2. Make and export a Dwarf Fortress world

The mod needs [DFHack](https://store.steampowered.com/app/2346660/DFHack), a free add-on, in version **53.16-r2 or newer**. Older versions don't export the map. On Steam it is a separate app, and you start Dwarf Fortress through it.

Create a new world. These settings are a good start:

| Setting | Choose | Why |
| --- | --- | --- |
| World size | Smaller, or Small | See the sizes below. Bigger worlds also take longer to export and load. |
| History | 100 to 250 years | Wars, ruins, artifacts and family lines need time to build up. With a very short history there is little to find. |
| Number of civilizations | Medium or higher | More towns, and more wars and trade between them. |
| Number of sites | Medium or higher | More places to visit. |
| Number of beasts | Medium or higher | More lairs, attacks and quests. |
| Natural savagery | Your choice | Higher means more dangerous wilderness. |

Each tile of the Dwarf Fortress map becomes 256 blocks in Minecraft:

| World size | Tiles | Blocks across |
| --- | --- | --- |
| Pocket | 17 x 17 | about 4,400 |
| Smaller | 33 x 33 | about 8,400 |
| Small | 65 x 65 | about 16,600 |
| Medium | 129 x 129 | about 33,000 |
| Large | 257 x 257 | about 65,800 |

Then export it:

1. Choose **Start Playing**, pick the world, and choose **Legends**. You can't open Legends while a fortress or adventurer is active in that world, so a fresh world is easiest.
2. Click **Export XML**, with DFHack's option for the extra export left on. Wait until it finishes.

### Optional: bring the real rock along

DFHack's export says nothing about what lies underground, so the mod makes up rock and ores. To get the layers and ores of your own world instead, use the mod's small script. Do it before you create the Minecraft world, because a save keeps the rock it started with.

1. Download [dfworlds-geology.lua](../dfhack/dfworlds-geology.lua).
2. In your Dwarf Fortress folder, open `dfhack-config` and put the file in its `scripts` folder. Make that folder if it isn't there.
3. While still in Legends, open DFHack's command window with **Ctrl+Shift+D**, type `dfworlds-geology` and press Enter.

It only reads the world. The script has been tested against a stand-in for the game, but not yet in Dwarf Fortress itself. If it shows an error, skip this step and the rest still works.

### Optional: bring the real looks of the beasts along

The game describes every forgotten beast, titan and demon, but DFHack's export leaves that out, so the mod makes up [how they look](unique-beasts.md). To meet them as your own world has them, do the same with [dfworlds-beasts.lua](../dfhack/dfworlds-beasts.lua), and type `dfworlds-beasts`. This also works for a Minecraft world that you have already played in: its beasts change to what the game says. The same warning as above applies.

## 3. Load it

The export puts several files in your Dwarf Fortress folder. Their names start with the save's name and the date in the world. The mod needs three of them:

| File | What it holds |
| --- | --- |
| `…-world_map.csv` | Height, biome, rivers, roads and volcanoes for each tile |
| `…-legends.xml` | Sites, people, artifacts and history, from the game |
| `…-legends_plus.xml` | More detail on the same, from DFHack |
| `…-geology.csv` | Optional. Rock layers and ores, from the mod's script |
| `…-beasts.tsv` | Optional. What the unique beasts look like, from the mod's other script |

1. In the `dfworlds` folder, next to `mods`, make a folder with any name you like, such as `My World`. **Choose a World...** has a button that opens the `dfworlds` folder.
2. Copy the files into it without renaming them. The mod reads the current year from the names. A zip of the files works too, and is an easy way to share a world.
3. Your world now shows up under **Choose a World...** when you create a Minecraft world. If a file is missing or incomplete, that page says which one.

If you don't pick one, the mod uses the world you exported last. Without an export of your own, it makes a new world for each game.

## 4. Create the Minecraft world

1. Choose **Singleplayer** and **Create New World**. The world type is already **Dwarf Fortress**. For a normal Minecraft world, change it on the **World** tab.
2. To see the worlds you can play in, open the **World** tab and click **Choose a World...** It shows each one's map, age, towns and beasts. **A new world** at the top is one that nobody has seen before, and what you get if you don't choose. **Another one** makes the next, and the same number always makes the same world. See [New worlds](world-generator.md).
3. Create the world.

Before you start, you choose your people, your hometown, and the skills and goods you bring. Everything is filled in already, so you can also just press **Set out**. The journal then opens and tells you what to try first. See [Making a character](embark.md).

You also start with **The Adventurer's Guide**, a book that walks you through everything this mod adds. **K** opens it too, and over an item in your inventory it opens the page about that item. See [The guide](guide.md).

`/dfworld where` tells you which tile of the world map you are standing on. A save made from your own export remembers which one, so keep that folder or zip in `dfworlds`. If it is gone, the game tells you before it opens the save. Worlds that come with the mod need nothing, and new worlds are kept inside the save. The Minecraft seed does not change the land.

### On a server

The mod goes on the server and on every player's computer. Before the server makes its world, set this in `server.properties`:

| `level-type` | World |
| --- | --- |
| `dfworlds\:realms_of_soul` | The Realms of Soul, made in Dwarf Fortress |
| `dfworlds\:realm_of_beginnings` | The Realm of Beginnings, small and made up |
| `dfworlds\:new_world` | A new world that nobody has seen before |
| `dfworlds\:dwarf_fortress` | The export in the server's own `dfworlds` folder, or a new world if there is none |

Only the server needs the export. Each player makes a character when they join.

## What there is to do

You can pray to your world's gods at the altar of any temple. See [Gods and shrines](shrines.md).

Rulers want things, crimes can be answered for in court, and taverns have songs and drink in the evening. See [Nobles, justice and taverns](civic-life.md).

People pay in coins, enemies may carry rare things, and a banker in every town keeps your money safe. See [Coins and rare finds](coins-and-loot.md). Large towns have a hall where you can buy and sell nearly everything, see [Trading halls](trading-halls.md). Towns also hire people, from miners to bounty hunters, see [Jobs in town](town-jobs.md). With enough money you can buy a plot or a house in a town and live there, see [Land and houses](land-and-houses.md).

History goes on while you play, one Dwarf Fortress season for each hour. To change the speed, open **World settings** in your journal. See [The living world](living-world.md).

Now and then, someone in a town you are in is taken by a strange mood. Bring them what they ask for, and they make you a legendary artifact. See [Strange moods](strange-moods.md).

Libraries, halls and ruins have books about your world's real past, and some slabs teach how to raise the dead. See [Books and secrets](books-and-secrets.md).

Traders travel between the towns. You can trade with them, guard them or rob them. See [Caravans](caravans.md).

Many towns by the sea have a harbor. There you can buy a ship, carry freight, or sail along with a trader, and pirates wait outside. See [Seas and ships](seas-and-ships.md).

Armies travel too, when their peoples are at war. You can fight beside one, scout for it, warn the town it is after, or stop it. See [Armies](armies.md).

Press **B** to look up anything in the history of your world, like in Dwarf Fortress's own Legends. See [The legends](legends.md).

Some of it can be seen outside the towns: old battlefields with their graves, and the tracks of beasts. Use a grave with an empty hand to read it. See [Scars of history](scars-of-history.md).

Tombs, vaults, lairs and places older than history have dungeons below them, with traps, riddles, a master and a sealed hoard. See [Dungeons](dungeons.md).

At night, trolls come into towns and carry people off. You can stop them, or get people out of the lair again. See [Night creatures](night-creatures.md).

Evil lands have foul rain, clouds that make husks, or dead who get up again. You get a warning, and there is something to gain. See [Cursed lands](cursed-lands.md).

Plants, stones and parts of beasts have hidden powers that differ in every world. Find them out with an alembic, and brew draughts, flasks, oils and salves. See [Alchemy](alchemy.md).

Cook meals that help you for many minutes, let drinks age in a cellar, and invite the neighbors to a feast. Every town has a dish of its own. See [Cooking and brewing](cooking.md).

Old runes stand beside towns and ruins, and mean something else in every world. Work out what they say, then carve them into weapons, armor and stones. See [Runes](runes.md).

Every kind of beast has weaknesses, and they differ in every world. Watch it, keep your journal, and cut useful parts out of what you kill. See [Hunting and the bestiary](hunting.md).

Alchemists, smiths, hunters and thieves have guilds. Join one, rise in it, learn its secrets, and decide what it does. Thieves have locks to open and guards to avoid. See [Guilds](guilds.md).

After some hours, people begin to talk about a great threat: someone from your world's own past, who grows stronger until somebody stops them. Find out who it is, destroy its footholds, win allies, and decide how it ends. See [The great threat](endgame.md).

The world remembers what you do. People sing of it and put up statues, and when you have had enough, you retire and play on as someone new in the same world. See [Your own legend](legend.md).

You can also [rise to power](ruling.md): swear to serve a ruler, earn towns of your own, and one day take the throne.

Somebody in town can be a vampire under a false name, and the full moon brings werebeasts. See [Vampires and werebeasts](vampires-and-werebeasts.md).

Somebody can be scheming for a throne, revenge or a treasure, and pays others for crimes. Follow the trail from town to town. See [Villains and plots](villains-and-plots.md).

Each cavern has its own trees, crops, beasts and animal peoples. Win the peoples over with gifts, and they trade and tell you about the land below. See [The caverns](caverns.md).

Wild animals can be caught in cage traps, trained, ridden and taught to fight for you. Goblins ride against you on theirs. See [Taming and mounts](animals.md).

Water wheels, pumps, drawbridges, traps and minecarts that haul by themselves are in [Dwarven machines](machines.md).

Masters around the world teach fighting styles: special moves for every weapon, from the dagger to the shield. Press **V** to use one, and learn to read what enemies are about to do. See [Fighting styles](fighting-styles.md).

There is bronze to make, steel to forge, silver against the dead and adamantine to find. Melt alloys in a crucible, which come out differently in every world. Fight with daggers, greatswords, war hammers, halberds and flails, and have smiths make you weapons with a name. See [Metals and smithing](metals-and-smithing.md).

Spires of black glass stand at the bottom of the world, with something precious in them. Dig one down to its root and you open the underworld. See [The underworld](underworld.md).

Once you have been somewhere, you can go back quickly from the journal's world map. See [Fast travel](travel.md).

How harsh the world is, is up to you: the journal's **World settings** page turns raids, ambushes, vampires, demons, cavern beasts and more up, down or off. See [World settings](settings.md).

Fights are as in normal Minecraft. For wounds that last until they heal or are treated, turn on **Lasting injuries** on that page, or under the game rules when you create the world. See [Lasting injuries](injuries.md).
