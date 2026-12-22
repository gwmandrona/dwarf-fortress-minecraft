# How the terrain works

The export gives one value per world tile, and a tile is 256 blocks wide. Everything finer is generated. The code is in `core/.../terrain` and needs no Minecraft; `src/main/.../terrain` turns it into chunks.

| Part | Where it comes from |
| --- | --- |
| Coasts, land height, biomes, lakes, volcanoes | Exported per tile, then smoothed and roughened between tiles |
| River courses | Exported tile by tile. Bends, width and depth are generated, and rivers never run uphill |
| Roads | Exported tile by tile, with a plank bridge where one crosses a river |
| Which tiles have each cavern layer | Exported |
| Cavern shapes, cavern lakes, giant mushrooms, passages down | Generated |
| Rock layers and ores | Generated, because the export has nothing about geology. They follow Dwarf Fortress's rules: sedimentary or volcanic rock on top, metamorphic below it, intrusive at the bottom, and ores in the rock they belong to |
| Good and evil land | Exported per tile. The plants and soil that show it are generated, except in deserts and on peaks |
| Climate | Worked out from the biome, because the export has no temperature |

## Heights

| Y | What is there |
| --- | --- |
| up to 300 | Mountain peaks |
| 65 to 110 | Ordinary land (Dwarf Fortress elevation 100 to 149) |
| 62 | Sea level |
| around 8 | First cavern layer |
| around -66 | Second cavern layer |
| around -140 | Third cavern layer |
| -206 to -244 | Magma sea, with obsidian spires that hold a little ancient debris in place of adamantine |
| -256 | Bedrock |

## For other parts of the mod

- `ExportTerrain.of(serverLevel)` gives the `DfWorld` and `DfTerrain` behind a level, or empty for ordinary levels. `ExportTerrain.isExport(serverLevel)` is the plain yes or no.
- `DfTerrain.column(x, z)` gives ground height, water height, biome and feature for any column, without loading its chunk. `DfTerrain` is also the `SurfaceHeight`.
- `ChunkDecorator.register(...)` adds something to each chunk after ground and water, before trees.

## Previews without Minecraft

`TerrainPreview` in the core tests draws the map, a close-up and a slice underground as PNG files. It takes an output folder, and optionally a folder of exports and the name of one.
