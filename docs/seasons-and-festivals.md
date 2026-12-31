# Seasons and festivals

Part of [the living world](living-world.md). The year of history that goes by while you play can be seen, felt on a farm, and celebrated.

## Seasons

One season takes an hour of play, unless you change the season length. There is no second calendar: what you see is the season that the journal and the screen name.

| Season | The land | Farming outside |
|---|---|---|
| **Spring** | Fresh green, and some trees in blossom | Crops grow about half again as fast |
| **Summer** | As Minecraft always looks, a little drier towards the end | As usual |
| **Autumn** | Leaves turn yellow, orange and red, and fall | A ripe plant gives one more in a quarter of cases |
| **Winter** | Snow on the ground, the roofs and the trees, ice along the shore, snow instead of rain | Fields rest |

- **Only lands with a winter change.** Deserts, savannas and jungles stay as they are, and so does land that is frozen all year.
- **Snow only lies where there was nothing.** It never replaces a block, stays away from light, and does not cover fields or paths. In spring, exactly the snow and ice that winter brought goes away again. Snow that you placed stays. Ice keeps four blocks away from fields and from anything that somebody built.
- **You see it happen.** Around you, snow comes and goes bit by bit over three minutes.
- **Resting fields lose nothing.** Wheat, carrots, potatoes, beetroots, pumpkin and melon stems and berry bushes wait for spring. A roof of any kind keeps winter out, glass too. Bone meal still works. If you plant in frozen ground, a line on the screen tells you.

### Hard winters

About one winter in four is a hard one, for a whole region at once. The screen then says "Hard winter". The snow lies two or three layers deep, and predators attack people as they do where the land is hunted out. That can be turned off with **Hunting beasts**.

At the start of such a winter, about one town in four [runs short of food](shortages.md), unless it had a good harvest. People inside a mountain do not mind. Bring food, or wait: in spring there is enough again. The cold itself does nothing to you.

## Festivals

Every town of dwarves, humans or elves has one holiday in each season. If your export was made with DFHack, it lists the holidays of each civilization, such as "The Tin Festival", with what is done there and when. Towns then keep those. Where the export has none for a season, people celebrate the season itself, each people in its own way.

A festival takes a third of a season, but no more than one Minecraft day. Towns do not all celebrate at once. Bandits, goblins and kobolds have no holidays, and neither does a place that players founded. A town that is short of food or under attack calls it off. If you bring it enough food in time, the feast begins after all.

You hear of festivals nearby when you ask for rumors. In the town itself, the title on arrival, the screen and the journal tell you.

### What happens

- **The square** has a pole with the banner of the people who rule there, tables with cake, lanterns, something of the season, and targets. It only goes where there is nothing but grass and flowers, and those are back afterwards.
- **People** gather, eat and dance, and stay up until midnight. At some festivals they walk around the square in a procession every few minutes. At those with stories, poetry, music or a ceremony, someone speaks up now and then. Stories are true ones from the history of the town, and you learn them.
- **Fireworks** after dark, outside of mountains.
- **Shops** take about a fifth off.

### What you can do

Ask anyone there "What are you celebrating?". In a [new world](world-generator.md), many holidays remember something that happened, and they tell you what.

| | How | What you get, once at each festival |
|---|---|---|
| **Eat** | Ask, or take cake from a table | Something of the season, two plates of the town's own dish, and [how it is made](cooking.md#recipes) |
| **Dance** | Hop or crouch 12 times near the pole | Everyone there likes you better, and you heal a little |
| **Foot race** | Ask to run. Go to the green sparks south of the square, then three times around the square from corner to corner, on your own feet. In a large town that you saw while streets were still straight, it is once around the streets | If you beat the best runner: a banner with the name of the festival, 8 silver and standing |
| **Throwing** | Ask to throw. Hit the targets with 8 balls from at least 8 blocks away. The middle counts 15 points. | The same, if you beat the best thrower |

You can try again as often as you like. Inside a mountain there is no race.

## Settings

- **Seasons** and **Festivals** on the [World settings](settings.md) page, or `dfworlds:seasons` and `dfworlds:festivals`. If you turn seasons off in winter, the snow goes away.
- With cheats on, `/df season winter` lets history go on until winter, and the other seasons work the same way. `/df festival` lets the town you stand in celebrate for a day.

## How it works

1. `core/.../season` has the rules without Minecraft: `Climate` says which winters are hard, `Calendar` which town celebrates what and when, from the `Occasion`s that `ExportReader` finds. Both only depend on the seed, the place and the date, so nothing has to be saved.
2. `Markets` lets towns run short in a hard winter, and ends that in spring.
3. `season/Seasons` follows the calendar for each level. `Snowfall` lays snow, and writes down in each chunk (`winter_snow`) what it put there. Whatever records how the land was, such as `Makeover`, asks `Seasons.withoutWinter` first. `Farming` and `GrowthMixin` deal with fields.
4. `client/ClientSeason` colors leaves and grass, and draws the land around you again bit by bit when the season changes.
5. `story/Festivities` runs the festivals, `Fairground` decks out the square, and `Contests` keeps the time and the points. `Routines` sends people there.

To find out if a festival is on, use `StoryModule.festivalAt(level, site)` or `StoryModule.festivalNear(player)` on the server, and `ClientSeason.festival()` in the player's game. `ClientSeason.season()` and `ClientSeason.isHardWinter()` tell the time of the year there.
