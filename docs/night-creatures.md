# Night creatures

Night trolls carry people off, experiments roam around the towers they were made in, and bogeymen come for those who are alone. Each gives a sign before it comes. In a world made from an export, they are the ones that Dwarf Fortress wrote down, with their names, their lairs and whoever they hold. A world without any gets a few as history goes on.

## Night trolls

A night troll lives alone in a lair or a ruin. When it has nobody, it comes into a town within nine world tiles at night and takes a grown person of the other sex.

1. **The sign.** The dogs fall silent. Eight seconds later, it is at the edge of the town.
2. **It looks for them.** It cannot get into a house. After ten seconds it calls them out with a voice they know, and after twenty it reaches in. After a minute without luck it leaves.
3. **It carries them away.** Hurt it for 25 health, and it lets go and fights you. The guards do nothing until then, because they might hit whoever it holds. Whoever you save thanks you.
4. **It gets away** once no player is within 28 blocks. The chat tells you where its lair is.

It keeps them alive. Their family asks for help, and a promise to bring them back goes into the journal, with a marker for the compass. In the lair, kill the troll, or use the captive with an empty hand to cut them loose. If the troll is close, it notices. Whoever is free goes home, and they or their family thank you there.

After a year, a captive can turn into a night troll. The two are a couple then, stay in their lair and may have children, who leave when they are grown. History does not go on for a captive that someone promised to free.

Away from players, the same happens in the background. People also hunt trolls down, and there are never many: up to four in a small world, or half as many as the export had.

## Experiments

Necromancers who experiment make things that nobody can control. If the export knows a necromancer's experiments, those come, by name. Every other tower gets four kinds that fit it.

- They roam up to four world tiles around the tower, at night, under the open sky and away from houses and camps. You hear them eight seconds before they come.
- Four small ones, three beasts or a single large one come at a time.
- Three guard the tower of a living necromancer and leave their master alone.
- Now and then a large one gets away for good and takes a lair, like any other beast.
- Experiments that can think are people. They live in towns, as they do in Dwarf Fortress.

## Bogeymen

Bogeymen were there before, as packs of vexes. Now they are small shadows with bodies of their own, and you can hear them 15 seconds before they come. They hunt a player who is alone outside at night in evil lands, away from towns, at most once a night. They follow wherever you run, and vanish at dawn, under a roof, or when somebody joins you. They leave with the player.

## Setting and commands

**Night creatures** on the [World settings](settings.md) page covers trolls and experiments: off, half as often, usual, twice as often. **Night hunters** covers bogeymen and kobolds. Nothing comes on Peaceful.

With cheats: `/df night troll` in a town, `/df night experiment` near a tower, `/df night bogeymen` anywhere.

## Where things are

| What | Where |
|---|---|
| Who counts as what | `Nightfolk`, `Experiment`, `Experiments` in core `night` |
| What they look like | `NightForms`. The same kind always looks the same. |
| What trolls do where nobody is | `Trolls` in core `living` |
| Scenes, captives and promises | `NightHunts`, saved in `NightData` |
| A troll with somebody in its arms | `SnatchGoal` |
| What they leave behind | `NightLoot`, besides the usual [rare finds](coins-and-loot.md#rare-finds) |
| What people pay for a rescue | `Rescue`, with the amounts in `Prices` |

## Not in it

- Trolls never take players or children.
- Nightmares, a kind of bogeyman in newer versions of Dwarf Fortress, do not come.
- Whoever a troll holds in an export was often taken long ago. They can turn as soon as a year has passed in the game.
