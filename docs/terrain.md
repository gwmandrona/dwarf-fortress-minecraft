# How the terrain works

The export, or the [generator of new worlds](world-generator.md), gives one value per world tile, and a tile is 256 blocks wide. Everything finer is generated. The code is in `core/.../terrain` and needs no Minecraft; `src/main/.../terrain` turns it into chunks.

| Part | Where it comes from |
| --- | --- |
| Coasts, land height, biomes, lakes, volcanoes | Exported per tile, then smoothed and roughened between tiles |
| River courses | Exported tile by tile, with the width a river has in a fortress: 4 blocks for a stream, up to 47 for the greatest rivers. Bends and depth are generated, and rivers never run uphill |
| Roads | Exported tile by tile, with a plank bridge where one crosses a river |
| Which tiles have each cavern layer | Exported |
| Cavern shapes, cavern lakes, passages down, and the [trees and crops](caverns.md) of each layer | Generated |
| Rock layers and ores | Exported per tile if the player ran `dfhack/dfworlds-geology.lua`. Otherwise generated, because DFHack's own export has nothing about geology. Generated rock follows Dwarf Fortress's rules: sedimentary or volcanic rock on top, metamorphic below it, intrusive at the bottom, and ores in the rock they belong to |
| Good and evil land | Exported per tile. The plants and soil that show it are generated, except in deserts and on peaks |
| Climate | Worked out from the biome, because the export has no temperature |

## Heights

| Y | What is there |
| --- | --- |
| up to 300 | Mountain peaks. Above 205, heights are pressed together softly, so that no summit is cut off flat |
| 65 to 110 | Ordinary land (Dwarf Fortress elevation 100 to 149) |
| 62 | Sea level |
| around 8 | First cavern layer |
| around -66 | Second cavern layer |
| around -140 | Third cavern layer |
| -206 to -244 | Magma sea, with obsidian spires that hold [adamantine](metals-and-smithing.md). Their roots lead to [the underworld](underworld.md) |
| -256 | Bedrock |

## Shapes of the land

A save remembers which version of the land it began with (`land` in the generator's settings). Saves from before this field have 0 and keep their land exactly, block for block; `DfTerrainTest.oldSavesKeepTheirLand` watches over that. New worlds get `DfTerrain.NEWEST_LAND`. Whoever changes shapes, rock or biomes again should add a version.

| Class | What it does |
| --- | --- |
| `Relief` | Mountain chains, spurs, gullies, valleys, walls of hard rock, dunes, tablelands, canyons, glaciers, stone pillars. Each biome mixes these shapes in its own amounts, and the amounts blend between tiles |
| `Brooks`, `Ponds` | Small streams with waterfalls, and ponds, bog pools and mountain lakes |
| `Boulders` | Single rocks, of the rock that lies below |
| `Cover` | What lies on top: soil, scree, snow, ice, moss, mud, bare rock, by slope, height, wetness and climate |
| `Caves` | Tunnels, halls and cave mouths, underground water and lava, and the biomes of caves. They keep away from the lakes of the caverns |
| `BiomeMapper` | The biome of each place. It varies within a tile by height, slope, coast and wetness |
| `Finish` (game side) | The steps of Minecraft's own generator: ravines and caves carved by it, its surface rules for the biomes that depend on them, hoodoos, icebergs, and room around structures |

Near towns, sites and roads the land calms down (`DfTerrain.isSettled`), so that what stands there keeps its ground.

After that Minecraft's own features run for each biome: plants, trees, springs, lava lakes, geodes, monster rooms, patches of clay, gravel and sand. Only its ore veins are left out, because ours are richer and follow the rock.

Minecraft's structures stand in the wild too. One that would touch a site or a road is left out, strongholds excepted. Villages, pillager outposts and woodland mansions are never made: the towns and camps of the world's history take their place.

## Real rock

`geology.csv` lists the game's rock profiles and which one lies under each tile. The mod leaves out the soil and stretches the rock layers, in proportion, from the surface to the magma sea. The border between two profiles is bent, so it does not run along tile edges.

- Stones that Minecraft lacks become the nearest it has: shale and gneiss are stone, marble is calcite, limestone is dripstone. The table is in `RealRock`.
- Iron, copper, gold and coal follow the game. Tin counts as copper, silver, platinum and aluminum as gold, cinnabar as redstone, and kimberlite as diamonds. Other ores and gems are left out.
- How often veins appear is the mod's own number. Which ore a vein holds, and how likely, comes from the layer.
- The save remembers whether it began with real rock (`real_rock` in the generator's settings), so adding the file later does not change it.
- Some places have no rock that gives cobblestone. The mod therefore lets andesite, granite and the other layer stones make stone tools and furnaces, in every world.

`tools/make_test_geology.lua` runs the script against a stand-in for the game and makes the file the tests use.

## For other parts of the mod

- `ExportTerrain.of(serverLevel)` gives the `DfWorld` and `DfTerrain` behind a level, or empty for ordinary levels. `ExportTerrain.isExport(serverLevel)` is the plain yes or no.
- `DfTerrain.column(x, z)` gives ground height, water height, biome and feature for any column, without loading its chunk. `DfTerrain` is also the `SurfaceHeight`.
- `ChunkDecorator.register(...)` adds something to each chunk after ground and water, before trees. Its `reserves` keeps trees, mushrooms, boulders and other growth out of what was built, and `staysClear` lets no tree start in a street. Snow, grass and flowers are allowed there.

## Previews without Minecraft

`TerrainPreview` in the core tests draws the map, a close-up and a slice underground as PNG files. It takes an output folder, and optionally a folder of exports and the name of one.
