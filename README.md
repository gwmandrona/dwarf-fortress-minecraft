# Dwarf Fortress in Minecraft

A Minecraft Java mod (planned) that turns an exported Dwarf Fortress world into a place you can explore and build in, with combat, skills and quests in the style of adventure mode.

**Status:** planning. Nothing is playable yet.

## Plan

This is a draft and may change.

- [ ] **1. Get the land right.** Generate Minecraft terrain from one small exported world, with matching elevation, biomes, rivers and roads. Done when you can walk around and recognize the map.
- [ ] **2. Put the places in.** Add towns, fortresses and ruins at their real locations, with their real names and past.
- [ ] **3. Add combat and skills.** Injuries to specific body parts, weapon materials that matter, and skills that improve with use.
- [ ] **4. Add people and quests.** Characters from the world's history, and quests based on its beasts, feuds and lost artifacts.

## Approach

- World data comes from Dwarf Fortress through DFHack's [`exportlegends`](https://docs.dfhack.org/en/latest/docs/tools/exportlegends.html), which writes a per-tile world map and detailed history files.
- Proposed: rebuild adventure mode's systems inside the mod, instead of keeping a running copy of Dwarf Fortress in sync with Minecraft. World history would then stop at the export, and only play in Minecraft would change it.

## Related work

- [DF2MC](https://github.com/DFHack/df2mc), an older converter that copies a local area into very early Minecraft versions. Useful as a reference.

This is an unofficial fan project, not affiliated with Bay 12 Games, Kitfox Games, Mojang or Microsoft.
