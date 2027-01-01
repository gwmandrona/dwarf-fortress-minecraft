# World settings

Press **J** and open the tab with the comparator. Here you set how harsh the world is, without typing commands or turning on cheats. Point at a setting to read what it does, and click the arrows beside it to change it. The mouse wheel shows the rest of a long column. A choice in gold is not the usual one. Changes count at once.

The settings belong to the world, not to a player. In your own world you can always change them, also after opening it to friends. On a server, that takes the same rank as `/gamerule` (operator level 2). Everyone else can read the page, and is told in the chat when something changes.

## Dangers

**All dangers** changes everything in this table together.

| Setting | Off | Low | Usual | High |
|---|---|---|---|---|
| **Raids and armies** | Only out of sight, in history | Half as often, two thirds as many attackers | See [raids](living-world.md#raids), [armies](armies.md) and [sieges](fortress.md#sieges) | Twice as often, half again as many attackers |
| **Ambushes** | Nothing stops you during [fast travel](travel.md) | Half as likely, two thirds as many enemies | | Twice as likely, half again as many |
| **Night hunters** | No bogeymen or kobolds at night | Half as often | | Twice as often |
| **Vampires** | None hunt, and one who hunts now stops | Half as often, a death every third night | A death every second night | Twice as often, a death every night |
| **Werebeasts** | Nobody transforms, not even you | Half of the full moons stay quiet | 7 in 10 full moons in a town, 4 in 10 elsewhere | Every full moon in a town, 8 in 10 elsewhere |
| **Demons** | None climb out, but some wait below | Half as often, up to 4 around you below | Up to 6 below | Twice as often, up to 9 below |
| **Villains** | Nobody schemes, and running plots stand still | Half as often, two thirds as many killers | See [Villains and plots](villains-and-plots.md) | Twice as often, half again as many killers |
| **Cavern beasts** | Minecraft's own monsters live in the [caverns](caverns.md), and no tribe attacks first | Up to 5 fierce beasts around you, the worst half as often | Up to 8 | Up to 12, the worst twice as often |
| **Hunting beasts** | Beasts stay in their lairs, and predators never turn on groups | Half as often | See [Wild lands](wild-lands.md) | Twice as often |
| **Forgotten beasts** | None find you in the caverns, and none come up | Half as often | One finds you after ten minutes in a [cavern](caverns.md) on average, and about every other year [one settles above](unique-beasts.md#where-they-are) | Twice as often |
| **Dungeons** | No traps, no guards, and nobody lies awake in tombs and vaults. Beasts in their dens stay. | Weaker guards and milder traps | [Tombs, vaults and lairs](dungeons.md) are guarded | Stronger guards and harder traps |
| **Cults** | None begin | Half as often | See [Living faiths](living-faiths.md) | Twice as often |
| **Cursed lands** | Evil land is only grim | Half as often, two thirds as many dead | See [Cursed lands](cursed-lands.md) | More often, half again as many dead |
| **Pirates** | Nobody attacks ships | Half as often, smaller crews | See [Seas and ships](seas-and-ships.md#pirates) | Twice as often, larger crews |
| **Skilled enemies** | Only you and the masters use moves | Leaders and one in ten others, weaker blows | [Leaders and one in five others](fighting-styles.md#enemies-who-know-moves) | Leaders and two in five others, harder blows |
| **Great threat** | None begins, and one that is there stands still | Grows more slowly, smaller host | See [The great threat](endgame.md) | Grows faster, larger host |

- **Death is final** is off unless you turn it on. Then your character stays dead, and you go on as someone new. See [Your own legend](legend.md#when-death-is-final).
- **Risky alchemy** is on or off. Off, stills and tasting hurt nobody, and bandits throw no flasks. See [Alchemy](alchemy.md).
- **Cults** also need Living faiths, which is under The world.
- **Lasting injuries** are on or off. See [Lasting injuries](injuries.md).
- A lone beast that raids a town stays a lone beast. On High it only comes more often.
- How often armies march is up to history. The strength only decides how many soldiers you see.
- Ambushes on [caravans](caravans.md) do not follow the ambush setting, because guarding one is your choice.
- What the demon below does to towns far away is part of history, and goes on.
- On Peaceful difficulty, raids, ambushes and demons stay away whatever you pick.

## The world

| Setting | Usual | What it changes |
|---|---|---|
| **Season length** | 1 hour | How long you play until a season has passed: 15 minutes to 4 hours, or Endless, which stops history. That also stops raids, vampires, villains, moods and new quests. |
| **Towns change** | On | Whether towns you have seen [grow, empty out](town-growth.md), and are damaged and repaired, and whether settlers found new villages |
| **Wild lands change** | On | Whether [beasts take land, evil spreads and heals, and animals grow scarce](wild-lands.md) |
| **Caravans** | On | Whether traders are on the road |
| **Shortages** | On | Whether towns can [run short](shortages.md) of food or metal |
| **Seasons** | On | Whether the [land and the fields follow the seasons](seasons-and-festivals.md), and some winters are hard |
| **Festivals** | On | Whether towns [celebrate](seasons-and-festivals.md#festivals) |
| **Living faiths** | On | Whether [faiths rise, spread and fight](living-faiths.md), or everybody keeps the gods they have |
| **Nobles** | On | Whether a noble moves into [your own fortress](fortress.md#nobles) and makes demands |
| **Unrest** | On | Whether people [rise against you](ruling.md#loyalty) when you rule them badly |
| **Strange moods** | On | Whether people near you can be struck |
| **Overheard talk** | On | Whether you read in the chat what people near you say |
| **War animals** | On | Whether [raiders and patrols](animals.md#the-peoples) bring mounts and war dogs |
| **Animals forget** | On | Whether [trained animals](animals.md#lessons) go wild again without lessons |
| **Fast travel** | On | Whether you can travel from the map |
| **Travel anywhere** | Off | Whether fast travel takes you where you have never been |
| **Open legends** | On | Whether the [legends](legends.md) tell the whole history, or only what your character has come across |

## The commands behind it

Every setting is a game rule, so `/gamerule` and the game rules on the screen for new worlds change the same thing. The page has no more power than they do.

| Setting | Rules |
|---|---|
| Raids and armies | `dfworlds:raids`, `dfworlds:raid_strength`. `dfworlds:armies` turns off only the armies on the roads. |
| Ambushes | `dfworlds:ambushes`, `dfworlds:ambush_strength` |
| Night hunters | `dfworlds:night_hunters`, `dfworlds:night_hunter_strength` |
| Night creatures | `dfworlds:night_creatures`, `dfworlds:night_creature_strength` |
| Vampires | `dfworlds:vampires`, `dfworlds:vampire_strength` |
| Werebeasts | `dfworlds:werebeasts`, `dfworlds:werebeast_strength` |
| Demons | `dfworlds:demons`, `dfworlds:demon_strength` |
| Villains | `dfworlds:villains`, `dfworlds:villain_strength` |
| Hunting beasts | `dfworlds:prowlers`, `dfworlds:prowler_strength` |
| Forgotten beasts | `dfworlds:forgotten_beasts`, `dfworlds:forgotten_beast_strength` |
| Dungeons | `dfworlds:dungeons`, `dfworlds:dungeon_strength` |
| Cults | `dfworlds:cults`, `dfworlds:cult_strength` |
| Cursed lands | `dfworlds:cursed_lands`, `dfworlds:cursed_land_strength` |
| Pirates | `dfworlds:pirates`, `dfworlds:pirate_strength` |
| Lasting injuries | `dfworlds:injuries` |
| Death is final | `dfworlds:final_death` |
| Risky alchemy | `dfworlds:risky_alchemy` |
| Season length | `dfworlds:season_minutes`, with any number of minutes |
| Towns change | `dfworlds:change_seen_towns` |
| Wild lands change | `dfworlds:wild_lands` |
| Caravans, Shortages, Nobles, Unrest, Strange moods, Overheard talk | `dfworlds:caravans`, `dfworlds:shortages`, `dfworlds:nobles`, `dfworlds:unrest`, `dfworlds:strange_moods`, `dfworlds:overhear` |
| Seasons, Festivals, Living faiths | `dfworlds:seasons`, `dfworlds:festivals`, `dfworlds:faiths` |
| War animals, Animals forget | `dfworlds:war_animals`, `dfworlds:training_fades` |
| Fast travel, Travel anywhere | `dfworlds:fast_travel`, `dfworlds:travel_unseen` |
| Open legends | `dfworlds:open_legends` |

The strengths are `low`, `usual` and `high`.

## How to add a setting

1. Add a line to `Setting` in `core/.../settings`, with its title and a sentence for each choice. Use `onOff(...)` for a switch and `dangers(...)` for Off, Low, Usual and High.
2. Register its game rule, and name it in `lang/en_us.json`.
3. Name the rule in `WorldSettings.switchOf`. For a danger, register a `strength(...)` rule there too, and name it in `strengthOf`.
4. Use it. A danger first asks its switch, then `level.getGameRules().get(WorldSettings.RAID_STRENGTH)`: `odds(chance)` for how likely something is, `crowd(count)` for how many come. `USUAL` changes neither, so worlds that exist stay as they are.

The page, sending it, **All dangers** and the tests take it from there. Each column has room for ten rows, **All dangers** included, and has ten at most now.
