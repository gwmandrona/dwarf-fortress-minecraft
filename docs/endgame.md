# The great threat

Every world has a past, and after a while someone from it comes for everyone. The threat grows over many hours, can be seen all over the world, and has several ends. Nobody is rushed: on the usual setting it takes about 50 hours of play until it wins, if nobody does anything.

## Who it is

It is somebody from this world's history, so no two worlds have the same one. The simulation picks among those who fit best:

| Kind | Who | Host |
|---|---|---|
| Great beast | A megabeast or forgotten beast | Lesser beasts |
| Demon | One who got out, or waits below | Demons and their servants |
| Sorcerer | A necromancer | The dead |
| Fallen ruler | A dead king or queen with a reason to come back | Dead soldiers |
| Forgotten god | One whom nobody worships any more | Zealots |

The first can begin after four seasons of play. Once one is over, there is peace for 48 seasons, which is twelve years.

## How it grows

Its power goes from 0 to 100. A stage that it has reached stays.

| Stage | From | What happens |
|---|---|---|
| Whispers | 0 | Signs near players, talk in towns |
| Stirring | 15 | Its seat stands. Up to 2 footholds in the wild |
| Gathering | 35 | Everybody knows who it is. Its host attacks towns, heralds come, the sky changes near its places. Up to 3 footholds |
| War | 60 | Towns that are not ready can fall. Up to 4 footholds |
| Reckoning | 85 | Everybody knows where it is. After 8 seasons it may win. Up to 5 footholds |

Each season, which is an hour of play by default, it gains 1.7, and 0.3 more for each foothold. Each ally takes off 0.25. Destroying a foothold takes 4, a pact 2, a town made ready 1, and a dead herald 1. All of it happens in the same simulation that runs [wars and raids](living-world.md), so the legends library has it too.

If it wins, a great town falls. Play goes on, and it can still be beaten.

## Finding out

There are four truths: who it is, why it came, where it waits and what hurts it. Towns know one each, or none, and then say who may know. Heralds carry a page that tells a missing one. Each player finds out alone. What hurts it goes into the [bestiary](hunting.md).

## Footholds and heralds

A foothold is a ring of spires around an altar, built when someone comes near. Its guards wake within 40 blocks, and its heart only breaks once they are dead. That gives a shard and 25 silver. Each foothold that stands keeps 13% of every blow from its master, up to 65%.

From Gathering on, a herald with a pack comes to a town with a player in it about every 25 minutes of play, and leaves after 6. Killing it pays 12 silver.

A shard used near the foe takes all its protection away for 15 seconds and makes it reel.

## Getting ready

- **Towns** ask for food, arms and things to build with. Ready towns do not fall, and heralds bring fewer fighters there.
- **Peoples** swear to fight once the player has proven to mean it, or has their respect. Goblins wait until War. Each one slows the threat, ends its wars with other allies, and sends two soldiers to the seat, eight at most in all. Goblins send none.
- **A march** takes three peoples, or all there are in a small world. It is decided within a season. The chance is 25%, plus 12 for each ally and 5 for each ready town up to five, minus 7 for each foothold and 10 at Reckoning.

## The end

The foe wakes when somebody comes within 15 blocks of the middle of its seat.

| Way | How |
|---|---|
| Kill it | 180 health and 60 more for each stage, half as much again for each further player. The ground glows before its great blows. At two thirds and one third it calls its host, and while they live it takes a tenth of the damage, for 25 seconds at most |
| Bind it | A shard in each of four anchors, then hold out 30 seconds and 10 more for each foothold |
| Lay it to rest | Know who and why, have the token made in the town that remembers, lay it on the altar and stay within nine blocks for as long as it takes to bind it |
| March | The allies do it, with or without the player |

If everybody leaves, it goes back to sleep and heals. Everyone at the seat gets 100 silver and 20 more for each stage, experience, and a rare find. It counts as a [deed](legend.md).

On Peaceful, nobody wakes at the seat.

## Trying it out

These need cheats, except the first:

| Command | What it does |
|---|---|
| `/df doom` | Tells how things stand |
| `/df doom begin [beast\|demon\|sorcerer\|king\|god]` | Starts one now |
| `/df doom stage <1 to 5>` | Lets it grow |
| `/df doom truths` | Tells you everything about it |
| `/df doom gear` | Gives you shards and the token |
| `/df doom herald` | Calls a herald |
| `/df doom foothold`, `/df doom seat` | Takes you there |

## In the code

Package `doom` in `core` has what a threat is, and `living/Dooms` lets it grow. In the mod, `story/Threat` connects that to the game, `ThreatPlaces` builds, `ThreatFight` runs the fight, `ThreatTalk` has the conversations and `ThreatPage` the journal page. `creature/Foes` makes the bodies, `tools/make_doom.py` the textures. A new kind takes an entry in `Origin`, a palette in `ThreatPlaces` and a body in `Foes`.
