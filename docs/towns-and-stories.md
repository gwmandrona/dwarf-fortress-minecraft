# Towns, history and quests

How the exported history becomes something to play. See [ideas.md](ideas.md) for what could come next.

## What a player sees

- **Towns and ruins** stand at their real map positions, with their real names. A title appears on arrival, with how the place fared.
- **Every people builds in its own way**, from what the land offers. See [Buildings](buildings.md).
- **Ruins show their ending.** A sacked town has breached walls, one a beast destroyed is roofless and scorched, and an abandoned one is overgrown.
- **Dwarf fortresses are underground.** A gate on the surface has a stair down to a great hall, with passages to homes, temples and taverns. Dwarves in hillocks still live above ground.
- **The halls lead on to the caverns.** One passage runs out to an iron gate, which a button opens from either side. Behind it a long stair winds down to dry floor in the first cavern. In a ruin the gate stands open. A fortress with no cavern near it has no such stair.
- **Engravings** sit in the wall of each building, on your right as you come in. Right-click one to learn something that happened there.
- **Named people** live in the towns, leaders first. Right-click to talk; sneak and right-click to trade. What they sell depends on their job in Dwarf Fortress.
- **People have lives.** They have family, friends, rivals and moods, and an opinion of you. See [The lives of townspeople](town-life.md).
- **Rumors** give you somewhere to go. Ask anyone "Have you heard any rumors?" and they tell of a beast, a bandit camp, a ruin or a lost treasure within 12 world tiles, about 3,000 blocks, and mark it on your map. Easier and closer places come first. History leaves a place alone while you have a rumor to follow there.
- **Quests** come from unfinished history: beasts that have killed and still live, murders nobody avenged, and artifacts lying in lairs, ruins and tombs or held by beasts and bandits. A victim's family asks first.
- **Ruins can be reclaimed.** Put six beds in one and ring a bell there. Settlers from the people who founded it move in, and the place is no longer called a ruin. From then on you run it like a place of your own.
- **You can found your own place.** Three beds and a bell in the wild bring the first settlers. You give them work and defend them. See [Your own fortress](fortress.md).
- **Your standing matters.** Finishing a quest or reclaiming a ruin raises it with the people concerned. Enemies of a people get no quests from them.
- **Bandit camps fight back.** A camp has tents around a fire, its named leader and a gang. They attack everyone else, and killing one is no crime. A camp of people who fled a destroyed town looks the same, but they are peaceful.
- **Mysterious lairs, dungeons and palaces** are older than history. Each has one guardian who never ages, and most hold a treasure of primeval chaos. The guardian of a palace is the strongest.
- **Shops and taverns are stocked** with what each people makes or drinks. A shopkeeper trades with you. Taking things from the barrels is theft if one of the townspeople sees it. An iron golem and a few guards on patrol watch over each living town.
- **Treasure tells a story.** Lairs, tombs, ruins and camps hold a chest of wealth. The more a beast has killed, the richer it is, and some items belonged to a named victim, with a line on how they died.
- **Temples and shrines** belong to the gods of your world, who bless those they favor. See [Gods and shrines](shrines.md).
- **Rulers, judges and performers** make demands, hear your crimes and sing of the town's past. See [Nobles, justice and taverns](civic-life.md).
- **Bankers** keep your coins safe. See [Coins and rare finds](coins-and-loot.md).
- **Traders** buy and sell nearly everything in the halls of large towns, and a notice board tells who needs help. See [Trading halls](trading-halls.md).
- **Employers** hand out work in eight different jobs. See [Jobs in town](town-jobs.md).
- **Rulers** also sell land and houses. See [Land and houses](land-and-houses.md).
- **Deeds are remembered.** Kills and returned artifacts join the history, and a finished quest is not offered again.

| Command | What it does |
|---|---|
| `/df story` | Tells the past of the place you are standing in |
| `/df quests` | Lists your promises, with the way to each |
| `/df journal` | Gives you a book of everything you have learned and done |

The journal screen, on **J**, shows the same and more. See [interface.md](interface.md).

## How it works

Code without Minecraft classes is in `core/.../story`, and the game side is in `src/main/java/.../story`.

1. `History` finds events by place, person and artifact. `Teller` puts them into sentences, and leaves out events whose people the export does not name.
2. `SiteFate` works out what became of a place, and `Residents` who still lives there.
3. `TownPlan` lays out streets and buildings, always the same way for the same site. `Streets` tells where trees may not grow. `Ways` makes the streets wind, see [Buildings](buildings.md#streets). `Builder` raises one building and wears it down.
   `Halls` carves the underground ones, and `DeepStair` finds where a stair can reach the caverns.
4. `TownPlacer` writes the buildings one chunk at a time while the world generates.
5. `Inhabitants` brings a site to life the first time a player comes near.
   `Outlaws` says who is a bandit, `Goods` chooses what lies in shops and hoards, and `Stores` puts it there.
6. `Rumors` picks what a town talks about, and `RumorMarks` puts it on the map. Beasts and treasures come from open quests, because those decide what is really placed in the world.
7. `QuestMaker` finds quests. `Conversation` offers and rewards them. `Reclaiming` resettles ruins. `StoryData` saves deeds and journals by id.

## What the export leaves out

Dwarf Fortress writes down moves, not where people are. `export/Gaps` fills this in when the export is read, so that the rest of the code need not care:

- Whoever never moved gets a "settled" event at the seat of the group they belong to. These events have negative ids.
- A camp without an owner belongs to the group that made it, as long as any of them is alive. If most of them fled a destroyed town, it becomes a "refugee camp". A monastery belongs to the town that founded it.
- A beast that roams a cavern is marked with where and how deep.

The reader also marks animals: a figure that cannot speak and belongs to no group counts as a beast, whatever its race. Animal people who joined a town live there like anyone else.

## What is made up

The export does not say where buildings stood, so street plans are invented. So are shop goods, shopkeepers, unnamed bandits and what a hoard contains. The names, people and events come from the export, including the owners of the keepsakes in hoards.
