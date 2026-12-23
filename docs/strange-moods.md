# Strange moods and artifacts

Now and then, someone in town has to make one great thing. They drop everything, demand odd materials, and lose their mind if nobody brings them. If you do, they make a named artifact that joins your world's history, and give it to you.

## What a player sees

1. **Someone is struck** while you are in a living town. The chat says so in Dwarf Fortress's words, such as "Urist is taken by a fey mood!", and tells you where they are. Neighbours talk about it too.
2. **Talk to them.** They stand still and ask for two or three things, such as metal bars, rough gems or bones. Any item of the kind will do. The place goes on your map and compass.
3. **Bring the materials** and pick what to hand over. Items with a name of their own are never offered.
4. **They work** for 40 seconds once they have everything.
5. **Talk to them again** to be given the artifact. If they are gone, anyone from that town can hand it over.
6. **You have a friend.** They remember what you did, and are on the Relationships page of your journal. For eight days they are proud of what they made.

You have an hour of play. Each thing you bring starts the hour again. If time runs out, the town finds what is missing in two of five cases, and keeps the artifact. Otherwise the maker goes mad.

| Mood | Who | What they say |
|---|---|---|
| Fey | Anyone | "I must have rough gems!" |
| Secretive | Anyone | Nothing. They draw sketches of what they need. |
| Possessed | Anyone | "The Golden River needs rough gems..." |
| Macabre | Those whose family was killed | "Leave me. I need... bones..." |
| Fell | The same, but only in towns no player is in | They murder a neighbour and make it from what is left |

| Madness | What happens |
|---|---|
| Melancholy | They no longer answer, and die within a season |
| Stark raving mad | They talk nonsense, and die within a season |
| Berserk | They attack everyone. Killing them is no crime. |

## What they make

The maker's trade decides the main material and the kind of thing. Smiths work metal and weavers cloth. Anyone without such a trade carves stone, wood or bone. The first item you give for each demand decides what it is made of. The other materials adorn it, and it carries an image of something that really happened in that town.

Artifacts never wear out.

| Artifact | What it does |
|---|---|
| Swords, axes, hammers, picks, bows and crossbows | Two enchantments at Minecraft's highest level, or close to it |
| Helms, armor, hoods, robes, boots and crowns | Protection IV and one more |
| Shield | Half of all knockback is gone while it is in the other hand |
| Ring | 2 more attack damage, while held in the other hand |
| Amulet | 3 more hearts, in the same way |
| Figurine | 4 more armor |
| Goblet | 12% faster walking |
| Scepter | 1 block more reach in a fight |

| Setting or command | What it does |
|---|---|
| `/gamerule dfworlds:strange_moods true` | Whether people near a player can be struck. Off, moods still happen far away, in the news. |
| `/df mood` | Strikes someone in the town you are in, for trying it out. Needs cheats. |

## When it happens

- The first mood comes after 20 minutes spent in living towns, and each later one after 40 to 90 more. Among dwarves it takes half as long. Only one goes on at a time.
- People with a craft are struck 21 times for every 6 times anyone else is, as in Dwarf Fortress. Rulers, children, companions and goblins are left out.
- In towns without a player, about one season in five brings a mood somewhere in the world. Four in five of those succeed. You hear of them as news, and beasts, armies and rulers go after those artifacts like any other.
- The town and the maker are safe from chance while the mood lasts, and so is an artifact that waits for you. See [The living world](living-world.md#what-is-safe-from-it).
- Moods need history to go on, so they stop with `season_minutes 0`.

## How it differs from Dwarf Fortress

- There, only dwarves have moods. Here, everyone but goblins can, so that worlds without dwarves nearby have them too.
- There, unhappiness leads to macabre and fell moods. Here, losing family to violence does.
- There, the maker claims a workshop. Here, they work where they stand.
- There, the fortress keeps the artifact. Here, whoever helped is given it.

## How it works

Code without Minecraft classes is in `core/.../living`, and the game side is in `src/main/java/.../story`.

1. `Artistry` thinks up a `StrangeMood` and describes the result. `Craft`, `Form` and `Ingredient` are its lists.
2. `Chronicler.makers` plays out moods far away. `Chronicler.conclude` writes down how one near a player ended.
3. `Moods` runs the one near a player, and `Struggle` is its saved state, in `LivingData`.
4. `Relics` turns an artifact into an item, and `Masterwork` gives it its powers.
5. The event `went mad` names a `Madness`, and `artifact given` takes an artifact out of its town.
