# Playing with your own Dwarf Fortress world

You need Minecraft Java Edition, and Dwarf Fortress for making a world. You can skip part 2 at first, because the mod comes with a small made-up world.

## 1. Install the mod in Minecraft

1. Install [Fabric](https://fabricmc.net/use/installer/) for Minecraft **26.4**. This adds a Fabric profile to the Minecraft Launcher.
2. Download [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.
3. Get the mod's own file, `dfworlds-<version>.jar`. There is no release yet, so [build it](../README.md#building-it-yourself).
4. Put both `.jar` files in your `mods` folder:
   - Windows: `%appdata%\.minecraft\mods`
   - macOS: `~/Library/Application Support/minecraft/mods`
   - Linux: `~/.minecraft/mods`
5. Start Minecraft with the Fabric profile. This also creates the `dfworlds` folder you need in part 3, next to `mods`.

To check that it worked, open any world and run `/dfworld`. It describes the Dwarf Fortress world the mod is using.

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

## 3. Load it

The export puts several files in your Dwarf Fortress folder. Their names start with the save's name and the date in the world. The mod needs three of them:

| File | What it holds |
| --- | --- |
| `…-world_map.csv` | Height, biome, rivers, roads and volcanoes for each tile |
| `…-legends.xml` | Sites, people, artifacts and history, from the game |
| `…-legends_plus.xml` | More detail on the same, from DFHack |

1. In Minecraft's `dfworlds` folder, make a folder with any name you like, such as `My World`.
2. Copy the three files into it without renaming them. The mod reads the current year from the names.
3. Restart Minecraft and run `/dfworld` to check it. If a file is missing or incomplete, the command says which one.

If you have several worlds in the folder, the mod uses the one you exported last.

## 4. Create the Minecraft world

1. Choose **Singleplayer**, **Create New World**, and open the **World** tab.
2. Click **World Type** until it says **Dwarf Fortress**, then create the world.

You start beside a town if the export has a living one. `/dfworld where` tells you which tile of the Dwarf Fortress map you are standing on. The save remembers which export it was made from, so keep that folder in `dfworlds`. The Minecraft seed does not change the land.
