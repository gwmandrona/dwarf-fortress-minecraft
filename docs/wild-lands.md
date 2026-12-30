# Wild lands that shift

Part of [the living world](living-world.md). The land between the towns changes as history goes on, and you can do something about it.

What evil land does to those who are in it has a page of its own: [Cursed lands](cursed-lands.md).

## What a player sees

- **Beasts take land to hunt on.** Dragons, hydras, giants and other beasts with a name hold up to nine world tiles (256 by 256 blocks each) around their lair, and animals with a name up to three. You see clawed trunks, furrows in the ground and bones. A beast that breathes fire leaves scorched ground, one that breathes poison leaves dead plants, and a giant spider leaves webs. Few wild animals are left there.
- **The beast may come for you.** Out in the open on its land, about once in ten minutes, everything falls silent, and ten seconds later it is there. It keeps away from houses and camps, and it goes home when it finds nobody. It is the beast itself: kill it there, and its lair is empty.
- **Evil land spreads** around a necromancer's tower and around an open way to the underworld, up to four tiles far. Leaves fall, trunks turn pale, the soil goes bad and eyes open in the grass. [Bogeymen](night-creatures.md) hunt there at night, as in all evil land.
- **It is driven back.** Once the necromancer is dead or the way is sealed, the land heals within a year, from the outside in. Elves heal evil land near their forest retreats. You can do it too: slay 30 of the dead on one tile, and [people remember it](legend.md).
- **Hunted animals grow scarce.** After about seven kills on a tile, animals are wary, run from farther away, and few new ones come. After fourteen the land is hunted out, and predators attack groups of people too. The land recovers in a few days.
- **You learn why.** When you come back to land that is different now, a message says what changed, who caused it, where they are and what helps. The world map in the journal shows hunting grounds and withered land that you have seen.

A stretch of land changes at once if nobody is near, and within a minute before your eyes.

## What is safe from it

- Nothing changes within 8 blocks of anything built: walls, torches, crops, chests, or soil and stone heaped up above the natural ground. Towns, camps and lairs count too.
- A block that a player changed stays as they left it, also when the land around it recovers.
- No beast or evil takes the tile where an online player's bed is, or one with a place that a player founded or reclaimed, or where people live.
- Animals that are tamed, trained, fed, named, on a lead or livestock of a town neither vanish nor count as hunted.
- **Wild lands change** on the [World settings](settings.md) page freezes the land as it is, and turns off scarcity. **Hunting beasts** decides if and how often a beast or hungry predators come for you.

## How it works

1. `Wilds` (core, `living`) decides once a season which beast claims a tile, where evil creeps and where land heals. It writes the events `land claimed`, `land blighted` and `land healed`, and has its own dice, so the rest of history goes as it would without it. `Present` keeps the sums, and `Wilderness` is what differs from the export.
2. `story.Wilds` turns that into a `Look` for each tile. Whoever kills a beast frees its land at once, before history hears of it.
3. `Landscape` brings each loaded chunk to that look. `DfTerrain.redraw` works out on another thread what the terrain would be with another evilness, and `Makeover` decides block by block. Whatever is changed is written into the chunk's `Ledger` together with what was there before, so all of it can be undone.
4. `Prowler` lends the beast's body to its hunting ground. `Game` and `Quarry` keep count of hunted animals.

`/df wild beast`, `evil` and `heal` change the tile you stand on, and `/df wild hunt` calls the beast that holds it. They need cheats.

## Limits

- A trunk that was felled in withered land stays gone when the land heals, but its leaves come back for a while.
- Demons claim no land, and neither do forgotten beasts that are still in the caverns.
- Tiles have crooked edges on the ground, while creatures go by straight ones. Close to an edge, bogeymen may come a few blocks too early or too late.
