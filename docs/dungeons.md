# Dungeons

Below tombs, vaults, labyrinths, places older than history and the lairs of beasts lie dungeons. Each one is worked out from what the export says about its place: who was buried there and what they did, who was shut in, who died there and who killed them. A world with other people in its tombs has other dungeons, and no two have the same plan.

| Place | Who keeps watch | What it is |
|---|---|---|
| Tomb | The dead of highest rank, who gets up again | Everyone whom the export has buried there lies in a crypt with their name, their titles and what they are known for. Others who died at the time fill the empty graves without a name. |
| Vault | A shadow of the demon that was sealed there, with bound demons | Slabs with a demon's name were locked away here |
| Labyrinth | The beast it was built around | Its victims are on the walls, and some still walk |
| Mysterious lair, dungeon or palace | The guardian who never ages, with watchers | Older than history |
| Lair | The beast that lives there | Caves with the bones of those it killed. No masonry and no riddles, and traps are not a beast's way. |

## Before you go in

- A stone stands in front, with a sign that says how bad it is: from **A few dangers** in five steps up to **Few ever came back**. Use it to read who lies below.
- The same words are in the chat when you arrive, on the journal's page of places, in rumors and in quests.
- The danger follows from history: how many lie in the tomb, how many the beast has killed, and what guards the place. It decides how long the way down is, how strong the guards are and how much there is to find.
- Tombs and vaults have quests of their own: be the first to come back out. They are in conversations and on notice boards.

## On the way

- **Guards sleep.** They wake when you enter their room, come close, hit one of them, or break a block nearby. Whoever sneaks can pass some of them or strike first. Once everybody has left, they go back to their places and heal.
- **Traps** lie on the floor and in the walls: falling stones, blades, darts, and floors where only the marked stones hold. A trap that is seen can be stepped around, or taken apart like [any other](machines.md). Guards know where they are.
- **Riddles** hold a gate shut. The levers have names on them, and the answer is on the walls that you passed. A wrong lever wakes whoever is in the room, and the gate gives a hint. Whoever can read the [runes](runes.md) on the bars needs no lever.
- **Cracked walls** break at a touch and hide a small room.
- **The last room** has the master in it. With several players, it has 40% more health for each one after the first. The lord of a tomb calls for help when half its health is gone.

## The hoard

The chest in the last room cannot be opened or broken while the master lives. Then the gate behind the master rises, every guard falls, no trap goes off any more, and the hoard is filled:

- what the place always held, with the artifacts that history has there,
- 10, 20, 35, 55 or 90 silver, by danger,
- [rare finds](coins-and-loot.md#rare-finds): one fine one in a quiet place, up to a storied and a rare one in the worst. There is one more for each further player who took part.

Those who took part also get experience. Small chests on the way hold supplies, and gifts for the dead that fit who they were.

History writes down who did it. People talk about it, and the stone in front tells who put an end to it.

**Afterwards** a tomb or a vault stays silent. A lair can be taken again when history sends a new beast there. It brings a smaller hoard.

**Digging in** works, but not for free. Within three blocks of a dungeon that somebody built, breaking blocks takes four times as long, and everyone within 14 blocks hears it. That ends with the master, and does not change anything elsewhere.

## Settings and old worlds

**Dungeons** on the [World settings](settings.md) page: off, weaker, usual, stronger. With Off or on Peaceful there are no traps and no guards, and the hoards of tombs and vaults are open. Beasts and guardians live in their places all the same.

In a world that was started before there were dungeons, places that somebody has already been near stay as they are. All others get one.

A place where the ground has no room gets none: a lair on the shore, or two places side by side.

## Where things are

| What | Where |
|---|---|
| What a place is, who lies in it, danger and rooms | core `dungeon`: `Lore`, `Dungeon`, `Floorplan`, `Riddle` |
| The drawing and where things belong in it | `Delve` in core `building`, with a list of `Spot`s |
| Which place has one, and where | `DungeonMap`, `PlacedDungeon` |
| What happens in it | `Delving`, saved in `DelvingData` |
| Those who keep watch | `Warders` |
| Quests, deeds and rumors | `QuestMaker` (`CLEAR_DUNGEON`), `Deed` (`CLEARED`), `Rumors` (`DUNGEON`) |

A dungeon is worked out again at each start and only what players did is saved. Do not change how `Floorplan` or `Delve` draw rooms that are out in the world already, or stairs and gates move away from their blocks.

## Not in it

- Necromancers' towers and camps of bandits have no floors below them.
- Nobody comes to live in an empty tomb.
