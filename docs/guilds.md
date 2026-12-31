# Guilds

Alchemists, smiths, hunters and thieves have guilds of their own in every world, with ranks, houses, secrets and rivals. They go on without players: they open houses, quarrel, choose masters and die out.

## Where they come from

- Guilds that the export names (entities of the type "guild" whose members have a fitting craft) are used as they are, with their name, members, seat and rival.
- The rest is worked out from what the export says: towns, peoples, and historical figures with a fitting profession, who found and lead them. The same world always has the same guilds.
- Each guild has a character (open-handed, jealous, proud, fond of coin, daring, patient), three of its craft's five secrets, and a rival with a reason. The nearest two of a craft are rivals.

## What happens without players

Once a season, the council of each guild may open a house, begin or end a feud, help a town in need or pay better. Its character and the state of the world decide what it likes. During a feud both sides lose members and orders, and a guild that is hurt too often loses a house. New masters follow old ones. All of it is history: people talk about it, and the legends library has it.

## Houses

Where a guild has a house, the town builds one, 29 by 13 blocks where there is room for it and 13 by 13 otherwise. This works like the trading halls of older towns, so towns in old saves get them too. If nobody watched, it stands when somebody comes back. Until then, and in towns without any room for it, the keeper waits in the tavern, on the market or in the hall. A house whose guild left stays, and the next guild of that craft moves in.

The house of the thieves looks like an old storehouse. What matters is below it.

## Belonging to one

One guild for each craft. The first test makes a prentice, then honor and a trial for each rank:

| Rank | Honor | Voices | Secrets |
| --- | --- | --- | --- |
| Prentice | 0 | none | 0 |
| Fellow | 30 | 1 | 1 |
| Warden | 90 | 3 | 2 |
| Master | 200 | 6 | 3 |

Open-handed guilds ask for 80% of that, proud and jealous ones for 120%.

Each house offers three to five tasks every three days, for 2 to 14 silver and 6 to 20 honor. Two at a time. A master can lead the guild for 50 silver, once nobody else who plays leads it. The leader's vote decides. They get 8 silver a season, half during a feud, and at most four seasons at once.

## Rivals

During a feud, members can't enter houses of the rival, and fellows are asked for its ledger. It lies in the chest of the rival's house, or behind any lock of that town if the house does not stand yet. Handing it in is a blow against the rival, teaches one of its secrets, and closes its houses to the player until they pay 20 silver.

## Secrets

They always work, also after leaving. `Secret` in core has all 20 with their numbers.

## Thieves

- **Locks:** thieves' tools (24 uses) on a chest or barrel that belongs to a town. 4 pins in hamlets, 5 in villages, 6 in towns, one more in guild houses. A wrong pin drops the last one that is up, tells the side of the next one, and costs one use. Behind the lock is one valuable, about 6 silver on average, and one in 14 is worth 15 to 23. The same lock has something again after 4 days.
- **Pockets:** sneak, empty hand, from behind or while they sleep. 55% to begin with, and more with the skill Ambusher. 3 to 12 copper, and one time in 12 a valuable. Each person once a day.
- **Witnesses** of a theft see 24 blocks far. Sneaking brings that down to between 35% (dark) and 100% (full light), less with Ambusher, and never below 3 blocks. A town that talks sees up to half as far again.
- **Talk:** 40 for a theft that was seen, 8 for one that was not, 4 for a pocket. 10 less each day, 100 at most. From 25 on, guards within 4 blocks take what was stolen in their town, and it counts as theft.
- **Fences** pay full worth, half for things from the same town, and stop after 24 silver a day for each player, over all towns.
- The first theft that nobody saw brings a note that tells of the nearest den.

## For developers

- Core package `guild`: `Guilds` (what a world begins with), `Guild`, `Chapter` (how one stands now), `Temper`, `Secret`, `GuildRank`, `GuildBoard` (what they ask for), `GuildTask`, `Motion`, `GuildOrder` (what players bring about), `Tumblers` (a lock), `Valuable`, `Heat`. `living/Chapters` and `living/Guildsmen` carry on their history. `building/GuildHouse` draws the houses, `Expansion.guildHouses` finds places for them.
- **Never change the order of `Craft`, `Motion.Kind` or the dice in `Guilds`**, or every world gets other guilds. `GuildTest` pins some.
- Game package `guild`: `GuildData` (what is saved), `GuildTalk` (conversations), `GuildWork` (tasks), `Thievery` (locks, pockets, searches, fences), `GuildPage` (journal), `Secrets` (ask it whether a player knows one). `civic/GuildKeepers` puts the keepers into the towns.
- In-game tests share one world. Guilds build no houses in it unless a test asks with `GrowthScenes.letGuildsBuild`, and it has to put the town back afterwards.
- Pictures, names and recipes come from `tools/make_guilds.py`.
- With cheats: `/df guild smiths fellow` makes you a fellow of the nearest guild of smiths, `/df guild honor 100`, `/df guild secrets`, `/df guild tools` gives tools and valuables, `/df guild council` has your guilds decide now.
