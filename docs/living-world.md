# The living world

Dwarf Fortress's history ends at the export. From there the mod carries it on by itself, in the same style, while you play. It is a light simulation, not a copy of Dwarf Fortress's own.

## What a player sees

- **Time passes.** One Dwarf Fortress season goes by for each hour of play. A message tells the new season, and big news from places you have been to.
- **News travels.** Ask anyone with a name "What news is there?". They know what happened near them in the last few years. What you hear goes into your journal, and `/df news` lists the latest.
- **People want things.** Ask "What do you want most?". The answer comes from what really happened to them.
- **Towns change.** People age, die, are succeeded and have children who grow up. When you come back, the dead are gone and the newcomers live there.
- **Wars leave marks.** A town can be plundered, conquered, destroyed, abandoned or resettled, and its buildings show it.
- **New quests appear.** A new killing, theft or ruin gives somebody a new reason to ask for help.

| Setting or command | What it does |
|---|---|
| `/gamerule dfworlds:season_minutes 60` | Minutes of play for each season. 0 stops history. |
| `/gamerule dfworlds:change_seen_towns true` | Whether towns you have already seen can be damaged or repaired |
| `/df news` | The date, and the news you have heard |
| `/df pass 4` | Lets four seasons go by at once. Needs cheats. |

## What people want

| Who | Wants | Which leads to |
|---|---|---|
| Anyone whose close family was killed | Revenge on the killer | A hunt that one of the two does not survive |
| Rulers | To punish whoever destroyed a town, or to win the nearest foreign one | War |
| Rulers | A lost town back | Settlers |
| Rulers | A stolen artifact back | Nothing yet. They only say so. |
| Smiths and other makers | To make something lasting | Nothing directly. Any maker can make a new artifact. |
| Dragons and other hoarders | Treasure | Raids that carry off artifacts |
| Other beasts | Prey | Attacks on towns nearby |
| Everyone else | A quiet life | |

## What is safe from it

- Places where a player is, and people living there, for that season
- Ruins a player reclaimed, and artifacts a player returned
- Whoever and whatever an open promise is about: the target, its place and the giver's town
- Any building a player changed. A town building is only damaged or repaired if every block of it is still as it was built. Containers are never touched.

Two rules keep the world from emptying. No people loses its last home, and living civilizations resettle ruins. In five tests of 400 years on the sample world, checked every 25 years, 9 to 14 of its 14 settlements were lived in.

## How it works

The simulation is in `core/.../living` and has no Minecraft code. The game side is in `src/main/java/.../story`.

1. `Present` is the world as it is now. Only events change it, so a save holds just the events since the export. `Events` lists the types. Most are Dwarf Fortress's own.
2. `Ambitions` works out what each person wants from their history.
3. `Chronicler` lets one season pass and returns what happened.
4. `LivingWorld` runs it on another thread, so the game does not wait, and swaps in a new `StoryLevel`. Conversations, quests and journals read that, so they need to know nothing about the simulation.
5. `Upkeep` brings a place up to date when a player comes near, and `Aftermath` changes its buildings.
6. `LivingData` saves it all.

Town layouts and terrain always come from the export, never from the current state.

## Limits

- It needs DFHack's `legends_plus.xml`, which says who holds each town. Without it, history stands still.
- Armies and beasts do not come while you watch. An attack on a town waits until you have left.
- No new places are founded, because the land may already be explored. Only ruins are resettled.
- Rooms inside a mountain do not show damage yet.
- A conquered town keeps its old people. No garrison moves in.
- The size of each town is a guess from its type, because the export does not give it.
