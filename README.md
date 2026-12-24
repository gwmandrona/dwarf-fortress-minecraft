# Dwarf Fortress in Minecraft

A Minecraft Java mod that turns an exported Dwarf Fortress world into a place you can explore and build in. Its lands, towns, ruins, creatures and history come from the world Dwarf Fortress generated.

**Status:** early. The mod loads in Minecraft 26.4 and 26.4.1, reads a Dwarf Fortress export and can describe it with `/dfworld`. Nothing in the Minecraft world changes yet.

See [Playing with your own Dwarf Fortress world](docs/playing.md) for how to install it, which Dwarf Fortress settings to use and which files to export. [Publishing on CurseForge](docs/publishing.md) covers sharing the mod.

## Plan

- [x] **Foundation.** A mod that loads, a reader for the export files, and a made-up sample world.
- [ ] **1. Get the land right.** Terrain with matching height, biomes, rivers, roads and caverns. Done when you can walk around and recognize the map.
- [ ] **2. Put the places in.** Towns, fortresses and ruins at their real locations, with their real names and past.
- [ ] **3. Bring the creatures to life.** Combat stays close to Minecraft's. Its own mobs and villagers act like their Dwarf Fortress counterparts, with sides, wars and grudges.
- [ ] **4. Add stories and quests.** Characters from the world's history, and quests based on its beasts, feuds and lost artifacts.

## How it works

- World data comes from Dwarf Fortress through DFHack's [`exportlegends`](https://docs.dfhack.org/en/latest/docs/tools/exportlegends.html). History stops at the export, and the mod carries it on while you play. See [The living world](docs/living-world.md).
- One tile of the Dwarf Fortress map is 256 x 256 blocks, with the middle of the map at 0, 0.

| Folder | Contents |
| --- | --- |
| `core/` | Everything that needs no Minecraft code: the export reader, the world data model and the rules built on them |
| `src/main/` | The mod itself |
| `src/gametest/` | Tests that run inside a Minecraft server |
| `tools/make_sample.py` | Makes the built-in sample world |
| `tools/make_metals.py` | Draws the metals and writes their recipes and models |

## Building it yourself

You need Java 25.

```
./gradlew build
```

On Windows, use `gradlew.bat build`. The mod is then in `build/libs`. To run only the tests that don't need Minecraft, use `./gradlew -p core test`.

## Related work

- [DF2MC](https://github.com/DFHack/df2mc), an older converter that copies a local area into very early Minecraft versions.

This is an unofficial fan project, not affiliated with Bay 12 Games, Kitfox Games, Mojang or Microsoft.
