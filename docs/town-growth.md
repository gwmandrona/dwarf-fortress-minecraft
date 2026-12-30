# Towns that grow and shrink

Part of [the living world](living-world.md). What you see in a town follows from how many people history says live there.

## What a player sees

- **Thriving towns grow.** A town with a year and a half of peace and few free beds makes room for more people, up to half as many again. New houses go up on free ground around the old ones.
- **Attacked towns shrink.** For a year and a half after an attack, some people leave for the nearest safe town of their people. Those who will not live under a conqueror go back to their own. Houses at the edge then stand empty, without doors or lamps, and are repaired when people return.
- **Some towns wall themselves in,** after an attack or when they have grown rich. The wall leaves room for more houses and has two gateways on each side. Armies, beasts and caravans use the gateways, and half as many defenders again come out in a raid. If the town falls, so do parts of its wall.
- **Settlers found villages.** They come from a crowded town, settle 320 to 960 blocks from its edge, and begin with tents and a fire. Houses follow, and a tavern. If you know the town they came from, you hear of it.
- **You can watch.** With a player near, up to two townspeople clear the ground, fell the trees on it and build, a block or two each second. They rest at night and during raids. What happens while nobody is near is finished when you come back.
- **You learn why.** When you come back to a town you know, a message tells what changed and what the reason was. The line under the name of a town tells how it fares.

A mountain hall has no room for more homes, so its people build houses around the gate. Forest retreats and mountain halls build no walls.

## What is safe from it

- Nobody builds where a player dug or built, or within two blocks of it. The ground of a new house has to be exactly as the world made it. Otherwise the townspeople take another lot, and a wall gets a gap.
- If you put something on a building site later, it stays, and the house goes up around it.
- A house or wall that you changed is never emptied, damaged or repaired.
- Places that a player founded or reclaimed do not change by themselves.
- Settlers stay at least 128 blocks away from players and their beds.
- **Towns change** on the [World settings](settings.md) page turns all of this off for towns you have seen. Then nobody founds villages either.

## How it works

1. `Settlers` decides, once a season, who grows, leaves, builds a wall or founds a village. It writes the events `site grew`, `site shrank`, `site walled` and `created site`. `Present` keeps count of the people.
2. `Expansion` turns the number of people into a number of houses, and lists the lots of a town. They are always the same for the same site.
3. `TownWall` draws the wall, stretch by stretch, and knows the way through its gateways.
4. `Growing` compares what stands with what should, when `Upkeep` brings a town up to date, and has it built. `BuildingSite` is one house or stretch of wall as a list of steps.
5. `GrowthData` saves how far each house is, and which are empty. `StoryLevel.with` adds finished houses to the town, so everything else treats them like the old ones.
6. `Fortunes` says why.

## Limits

- The numbers of people are guesses from the type of each place, because the export does not give them.
- New houses need dry ground with a slope of at most four blocks, so a town in steep mountains grows little.
- Villages founded far away look finished when you first get there. Only one founded within the last year is still being built.

## Land of players

Land and houses that players bought are left alone: nothing is built there, nobody lives there, and they neither empty out nor fall with the town. See [Land and houses](land-and-houses.md).
