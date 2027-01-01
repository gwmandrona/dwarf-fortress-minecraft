# Creatures, NPCs, combat and skills

Status: roles, allegiance, squad morale, hunting, skills, crime, surrender and bodies for named figures are built. The build order at the end shows what is left.

Items marked **first** belong to the first build. All of this is active only in worlds made from an export.

## Ground rules

1. **Combat stays Minecraft combat.** Same swings, cooldowns, shields, hearts and armor. Lasting wounds are a setting, off by default: see [Lasting injuries](injuries.md).
2. **Vanilla entities, new minds.** No new models, but for [beasts that are one of a kind](unique-beasts.md) and [legendary monsters](legendary-monsters.md). A mob gets a DF *role*, which changes its targets, courage, group behavior, gear, size (the vanilla `scale` attribute) and name.
3. **The export decides who is where.** Roles use the region (good, neutral, evil; calm or savage) and the nearest civilization. Named people come from the towns workstream.
4. **Mobs outside a DF world are untouched.** Behavior applies only in a dimension generated from an export.

## Mapping

| Minecraft mob | DF counterpart | How it behaves here |
|---|---|---|
| Villager | Dwarf, human or elf citizen | Belongs to a civilization. Dwarves are short, elves slightly tall. Flees danger and remembers crimes. **first** |
| Iron golem | Town guard stand-in | Defends its town from enemies and known criminals. |
| Pillager, vindicator in a town | Town Guard, Hall Guard, Grove Warden | One to four in each town of humans, dwarves and elves. They walk from post to post, with a lantern at night. |
| Pillager | Goblin bowman | Hostile to other peoples. Fights in squads, and runs when most of the squad is dead. **first** |
| Vindicator | Goblin axe fighter | As above, in melee. Fights undead too. **first** |
| Pillager, vindicator | Soldier of a human, dwarven or elven army | Fights whoever its civilization is at war with. Leaves a neutral player alone until hit twice, and [warns](#warnings) an enemy first. |
| Wolf, polar bear with a soldier | War dog, war bear | Fights beside its master. See [Taming and mounts](animals.md). |
| Large wolf | Beak dog | Goblins ride it. Attacks anyone in sight. |
| Ravager | Troll | Siege brute that stays with goblins. Does not lose its nerve. **first** |
| Piglin (scaled down) | Kobold | Sneaks up from behind, steals from your backpack, and runs. Never fights. |
| Zombie, skeleton | Animated dead | Attacks every living thing, never flees. Common in evil regions and near necromancer towers. **first** |
| Zombie villager | Infected ghoul | Animated dead that spreads its condition. |
| Husk | Mummy | Stays in its tomb until disturbed, then curses the trespasser and attacks. |
| Evoker | Necromancer | Whoever dies near it gets up again, and its spell calls skeletons in place of vexes. |
| Witch | Night creature | Solitary, in the wild, hunts at night. Those that Dwarf Fortress wrote down have [bodies of their own](night-creatures.md). |
| None, they have [bodies of their own](night-creatures.md) | Night troll, bogeyman, experiment | Trolls carry people off, bogeymen hunt lone travelers in evil lands, experiments roam around towers. |
| Wolf, polar bear | Large predator | Hunts prey animals. Attacks people who are alone or hurt, and avoids groups. **first** |
| Cow, sheep, pig, deer-like animals | Grazing wildlife or livestock | Wild ones flee from people. In savage regions, heavy tree cutting makes wildlife *agitated*, so predators attack. **first** |
| Cave spider (scaled up) | Giant cave spider | Rare, deadly cavern hunter that webs its prey. For the other creatures and the peoples down there, see [The caverns](caverns.md). |
| Blaze, magma cube | Fire imp, magma dweller | Lives by the deep magma. |
| None, they have [bodies of their own](unique-beasts.md) | Forgotten beast, titan, named demon | Named beasts from the export, met in the caverns, in lairs and in the underworld. |
| None, they have [bodies of their own](legendary-monsters.md) | Dragon, hydra, roc, bronze colossus, giant, cyclops, ettin, minotaur | Named megabeasts in their lairs, with a health bar. |
| Creeper, enderman | No good counterpart | Creepers only in caverns. Endermen rare. |

This mapping is a design choice, not something Dwarf Fortress defines.

## Allegiance

Each role belongs to a side. From most to least important:

1. Undead are hostile to all the living, and the living to them.
2. Goblins are hostile to every other civilized people, unless the export says the two civilizations are at peace.
3. Other civilizations are hostile only while the export says they are at war.
4. The player is a neutral outsider. Attacking citizens or stealing makes that civilization hostile, and helping it raises standing.

Peace holds both ways: goblins at peace with a town's civilization leave its people alone unless they are attacked first. Wars come from the export and do not change during play yet.

## Wildlife

Cows, sheep, pigs and goats run from people unless they are livestock, meaning they first appeared within 48 blocks of an inhabited site. A person who sneaks or holds the animal's food can come close, and feeding it tames it for good.

Each region of a savage area keeps count of the logs players cut there. At 100 logs its wildlife is agitated, and predators attack people whatever the odds. It calms by 50 a day. Grazers have no attack in Minecraft, so they keep fleeing.

## Morale

Goblins in DF are cowardly and usually run once most of their force is defeated. Each squad remembers its starting size. A member runs when most of the squad is gone, or when it is alone and badly hurt. Undead, trolls and beasts ignore morale. A squad is every goblin and troll of one civilization within 32 blocks, and it forgets its losses after two minutes without another.

## Named people and beasts

`NamedCreatures.spawn` gives a historical figure a body. Dwarves, humans, elves, gnomes and kobolds become villagers of a fitting height, and goblins become vindicators. Any other race becomes a *beast*: large, tough, and hostile to every people. See Megabeasts below for their bodies and powers.

## Crime, standing and surrender

Each civilization keeps a score for each player from -100 to 100. `/df standing` lists them.

| What you do | Change |
|---|---|
| Attack a townsperson or guard | -10 for each victim, at most once in 30 seconds |
| Take from a container that belongs to a town | -15 |
| Kill a townsperson, or an enemy who surrendered | -40 |
| Kill a soldier | -5 with its civilization |
| Kill a goblin, troll or soldier | +2 with every civilization at war with it |
| Let an enemy go who surrendered | +10 with its civilization |

Crimes count only if one of the civilization's people sees them. The victim of an attack counts as a witness while alive. At -50 or below you are its enemy: guards [warn you and then attack](#warnings), and villagers refuse to trade. What you can do about the charges is in [Nobles, justice and taverns](civic-life.md).

A goblin who is alone runs when badly hurt. If you still bring it down to a fifth of its health, it drops its weapon and surrenders. Use it with an empty hand to let it go. It never fights again.

## Bandits

Bandits are illagers who attack players and everyone outside their gang, goblins included. They run and surrender like goblins, and killing one is no crime. `NamedCreatures.spawnBandit` makes them; the towns code decides who and where.

## Soldiers

`NamedCreatures.spawnSoldier` makes a fighter for a civilization's army. A goblin army is made of goblins, who attack every player as usual. Other soldiers fight only their civilization's enemies. If a player hits one twice, all soldiers of that civilization fight back. `March.sendTo` walks a fighter to a place, with stops for the enemies it meets. Who marches, when and where is up to the living-world code.

## Warnings

All guards and soldiers of one people share what they have against a player. `Quarrel` in core holds the rules, and `Challenge` applies them.

| What happened | What they do |
|---|---|
| A blow at one of them | "Do that again, and you will regret it." A second one within 20 seconds starts a fight |
| A blow while you fight an enemy within 7 blocks | Forgiven three times in 15 seconds |
| You killed one of them | They fight at once |
| You are at -50 or below without a crime, for example because your people are at war with theirs | A warning within 16 blocks. They fight if you are still within 7 blocks after 8 seconds |
| You are wanted for a crime | The same with 14 blocks and 5 seconds |
| A trader calls for help, an ambush, a werebeast | They fight at once |

A fight ends when you crouch for two seconds without a weapon in your hand, when none of them has seen you within 28 blocks for 4 seconds, or when a ruler judges you. Whoever yields has 15 seconds to leave. Goblins, bandits and raiders never warn.

## Megabeasts

A named beast shows a health bar to players within 40 blocks once it has a clear view of them. Killing one gives 300 experience.

| Beast | Body | Power |
|---|---|---|
| Dragon, hydra, roc, bronze colossus, giant, cyclops, ettin, minotaur | [Their own](legendary-monsters.md) | Their own |
| Titan, forgotten beast, named demon | [Its own](unique-beasts.md) | Its own |
| Named wolf, dingo or bear | Large wolf or bear | None |
| Troll, sasquatch, yeti, troglodyte | Vindicator, large or small | None |
| Any other | Large ravager or spider | None |

A breath attack starts with a second of smoke. The stream reaches 11 blocks and turns slowly, so running sideways, a wall or a shield helps. It never sets blocks on fire. `BeastKind` holds the numbers for the old bodies and `BeastTricks` those for the new ones, which are guesses until someone plays them.

The export says which cavern a forgotten beast was last seen in. If it does not, its id decides the layer. A player who spends time in a cavern, ten minutes on average, is found by one from that layer that nobody has met yet. Those last seen below that very land come first. A world whose export names none has none. About every other year, one leaves the caverns for good and [settles above](unique-beasts.md#where-they-are).

## Mummies

Each building of a tomb holds a mummy that stands still. Opening or breaking a chest within 12 blocks, or hitting one, wakes them all. They attack, and the robber is weak for two minutes and unlucky for a day.

## Thieves and the night

- **Kobolds** come to players who are outside at night, away from towns, in lands that are not evil. They take up to eight of one item from the backpack, never from the hotbar or armor. Look at one within 8 blocks and it runs off. Killing it always returns the loot.
- **Necromancers** are evokers. A person who dies within 24 blocks of one rises two seconds later, players included. Each keeps up to about six servants. A figure from the export who has learned a secret appears as a necromancer only inside a tower, and like anyone else elsewhere.
- **Night trolls, experiments and bogeymen** have [a page of their own](night-creatures.md).

## Companions

A named townsperson joins a player whose standing with their civilization is 10 or more, which one kept promise gives. Rulers and children stay home. A player can lead two companions, or three once a civilization honors them.

- They follow, open doors, and catch up when left more than 20 blocks behind. They can be told to wait.
- They fight whoever attacks them or their leader, whatever the leader attacks, and their people's enemies. They keep away from creepers, except that archers shoot them. Below 30% health they stop fighting, and they heal slowly between fights.
- They bring the skills the export gives them and a weapon to match, and improve with use.
- Those who know archery best bring a crossbow if they are dwarves and a bow otherwise, and you can hand anyone either one. Archers keep their distance, never run out of arrows, and aim better with skill. They hold their fire while a friend is in the way, and a companion's stray arrow never hurts you, other companions, townspeople or pets.
- Sneak and use a weapon, a piece of armor or food on them to hand it over. They give gear back when you part, and drop it if they die. Minecraft does not draw armor on villagers, so it protects without being seen.
- After parting they go back to where they joined, once no player is near. They also leave a leader who becomes an enemy of their people.

`Companions.isCompanion(level, figureId)` tells other code who is away from home.

## Skills

Skills improve by use, with DF's names (Dabbling, Novice, Adequate ... Legendary) and its experience curve: 500 for the first level, then 100 more for each level after.

| Skill | Improves by | Effect at Legendary |
|---|---|---|
| Swordsman, Axeman, Maceman, Spearman | Hitting with that weapon | +25% damage with it |
| Archer | Hitting with a bow or crossbow | +25% arrow damage |
| Striker | Hitting with bare hands | +100% damage with them |
| Dodger | [Reading the moves](fighting-styles.md#enemies-who-know-moves) of enemies | Those you read stay open 50% longer |
| Fighter | Any melee hit | +10% attack speed |
| Shield user | Blocking a hit | Shield recovers from being disabled twice as fast |
| Armor user | Taking a hit in armor | Up to 20% knockback resistance |
| Ambusher | Unnoticed sneaking near enemies | Enemies notice you at half the distance |
| Rune carver | Carving runes and finding out what they mean, see [Runes](runes.md) | Runes 50% stronger. Room for three runes from level 2, four from level 6 |
| Hunter | Learning about beasts and cutting them up, see [Hunting](hunting.md) | 35% better chance for the finest part of a beast, tracks from farther away |
| Wound dresser | Treating wounds, with [lasting injuries](injuries.md) on | Treated wounds heal twice as fast |

Nine more cover work and travel (`EverydaySkills`):

| Skill | Improves by | Effect at Legendary |
|---|---|---|
| Miner | Digging with a pickaxe: 30 for ore, 1 to 10 for rock by hardness | +25% digging speed with a pickaxe |
| Wood cutter | Chopping logs with an axe | +25% chopping speed with an axe |
| Grower | Harvesting ripe crops, nether wart and cocoa | 25% chance of one more crop per plant |
| Fisherman | Catching anything in open water | Fish come 25% sooner |
| Cook | Cooking in a pot, drawing drinks from a cask, taking cooked food from a furnace or smoker, or crafting a meal, see [Cooking and brewing](cooking.md) | +25% saturation from cooked food, and dishes and drinks work 25% longer. One more serving from level 7 |
| Metalsmith | Crafting metal gear (per ingot), and anvil work (per level paid) | What you make is [better](metals-and-smithing.md#how-good-it-is), and anvil work costs 25% fewer levels, at least one |
| Appraiser | Trading | Villagers ask 15% less |
| Persuader | Kept promises, reclaimed ruins, stories and news not heard before | +50% standing from kept promises, reclaimed ruins and mercy |
| Animal trainer | Lessons for [wild animals](animals.md) | Up to 50 points added to the chance that one goes well |
| Swimmer | Distance swum | A third less slowed by water, like Depth Strider I |

These are built so that repeating something trivial teaches nothing:

- Blocks a player placed do not count, and rock counts once for each place, so stone generators do not work. `WorkedGround` remembers this for each chunk. A tree that grows where a log once stood counts again.
- Food and metal that can be packed into blocks and unpacked again do not count. Meals are the item tag `dfworlds:meals`.
- Fishing counts only in open water, and swimming by distance, not time. Renaming at an anvil does not count.
- Creative players do not learn these skills.

People from the export bring these skills too. Someone whose export entry names no job trades in what they do best.

Skills are saved by enum name, so never rename one. The skills page lists each value of `Skill` by itself.

Effects grow evenly from zero to Legendary and then stop. A new character plays exactly like vanilla, and gear still matters more than skill. Practice on harmless targets gives little experience, so farming cows is not the best route.

## Build order

1. Done: roles, allegiance, squads and morale.
2. Done: skills with saving, and a `/df skills` command.
3. Done: predators, wild animals that flee, and agitation in savage regions.
4. Done: crime, standing and surrender.
5. Done: kobold thieves, necromancers, bogeymen and mummies.
6. Done: soldiers, and companions who follow, fight, shoot and build their own skills.
7. Done: health bars and powers for named beasts. Forgotten beasts wait in the caverns, each with [its own body](unique-beasts.md).
8. Done: the demons of [the underworld](underworld.md).

## References

- [Goblin](https://dwarffortresswiki.org/goblin), [Night creature](https://dwarffortresswiki.org/Night_creature), [Agitation](https://dwarffortresswiki.org/index.php/Agitation), [Experience](https://dwarffortresswiki.org/Experience), [Adventurer mode](https://www.dwarffortresswiki.org/index.php/Adventurer_mode)
