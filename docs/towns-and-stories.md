# Towns, history and quests

How the exported history becomes something to play. See [ideas.md](ideas.md) for what could come next.

## What a player sees

- **Towns and ruins** stand at their real map positions, with their real names. A title appears on arrival, with how the place fared.
- **Ruins show their ending.** A sacked town has breached walls, one a beast destroyed is roofless and scorched, and an abandoned one is overgrown.
- **Dwarf fortresses are underground.** A gate on the surface has a stair down to a great hall, with passages to homes, temples and taverns. Dwarves in hillocks still live above ground.
- **Engravings** sit in the east wall of each building. Right-click one to learn something that happened there.
- **Named people** live in the towns, leaders first. Right-click to talk; sneak and right-click to trade.
- **Quests** come from unfinished history: beasts that have killed and still live, murders nobody avenged, and artifacts lying in lairs, ruins and tombs or held by beasts and bandits. A victim's family asks first.
- **Ruins can be reclaimed.** Put six beds in one and ring a bell there. Settlers from the people who founded it move in, and the place is no longer called a ruin. After that, up to three more come each day you are there while beds are free. At 12 people it becomes a village, and at 24 a town.
- **Your standing matters.** Finishing a quest or reclaiming a ruin raises it with the people concerned. Enemies of a people get no quests from them.
- **Deeds are remembered.** Kills and returned artifacts join the history, and a finished quest is not offered again.

| Command | What it does |
|---|---|
| `/df story` | Tells the past of the place you are standing in |
| `/df quests` | Lists your promises, with the way to each |
| `/df journal` | Gives you a book of everything you have learned and done |

The journal screen, on **J**, shows the same and more. See [interface.md](interface.md).

## How it works

Code without Minecraft classes is in `core/.../story`, and the game side is in `src/main/java/.../story`.

1. `History` finds events by place, person and artifact. `Teller` puts them into sentences.
2. `SiteFate` works out what became of a place, and `Residents` who still lives there.
3. `TownPlan` lays out streets and buildings, always the same way for the same site. `Builder` raises one building and wears it down.
   `Halls` carves the underground ones.
4. `TownPlacer` writes the buildings one chunk at a time while the world generates.
5. `Inhabitants` brings a site to life the first time a player comes near.
6. `QuestMaker` finds quests. `Conversation` offers and rewards them. `Reclaiming` resettles ruins. `StoryData` saves deeds and journals by id.

## What is made up

The export does not say where buildings stood, so street plans are invented. The names, people and events come from the export.
