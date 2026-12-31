# Buildings

Every place in the world is built in the way of its people, from what the land around it offers.

## What you find

- **Humans** build timber-framed houses on stone feet, with jettied upper floors, chimneys, dormers and flower boxes. **Dwarves** dig half of a house into the ground and carve the rest from stone. **Elves** grow their homes from living wood, with leaves on the roof and rooms up in the branches. **Goblins** pile up dark towers with spikes, and huts of hide and bone.
- **The region decides the materials**: spruce in the cold, sandstone and mud brick in dry land, jungle wood and bamboo in the wet.
- **Nobody lives in an empty box.** A house has a kitchen, a fire, beds upstairs and the workplace of whoever lives there: a smith has a forge, a weaver a loom. No two houses are quite the same.
- **Large buildings** have a purpose you can see: taverns with a bar, a stage and guest rooms, libraries with galleries, market halls, temples with aisles and towers, keeps with a throne, guildhalls and mead halls.
- **Trading halls** are the largest: a nave of three floors with stalls on both sides. See [Trading halls](trading-halls.md).
- **Richer places build higher.** A hamlet has cottages and gardens, and a town has stone houses of three floors, a square, lamps and paved streets.
- **Under the mountain** the great hall stands on pillars, and its passages lead to homes, workshops, temples and a tomb with a crypt.
- **Town walls** are three blocks thick, with a walk on top, towers and gatehouses. The wall follows the land.
- **Ruins** were a real place once. What happened there decides whether they are burned, broken open or overgrown.
- **Places older than history**: palaces and dungeons are lost halls with broken columns, tombs lie in barrows with standing stones, and a labyrinth is one.
- **Your own settlers** build houses with a pitched roof. With logs in your stores a house gets posts and beams, and with glass or panes it gets windows.
- Festivals bring garlands, benches and booths into the square, and armies camp in long tents around the pavilion of their general.

## Worlds you already play

Towns are written into the land when it is made, and half a town in each style would leave broken houses. So when you open an older save for the first time:

- Every place with land around it that was already made keeps the buildings it had, all of them. It also grows, burns and gets repaired in the old way.
- Every place you have not been near yet gets the new buildings.
- The answer is kept in `data/dfworlds_first_buildings.properties` in the save. Do not delete it.
- Trading halls came later. A place that you had seen before that keeps its streets, and builds a hall on free ground at its edge when history goes on.
- Winding streets came after that. A place that you had seen before, or been within about 480 blocks of, keeps its straight ones, and new houses there stay on the old grid.

A new world shows everything. Make a copy of your save before you update.

## How it works

The package `building` in `core` draws buildings without knowing Minecraft:

1. A `Look` says who built it, where, what for, how rich they were, and has a number for taste.
2. `Architect` picks who draws it: `HumanHouse`, `DwarfHouse`, `ElfHouse`, `GoblinHouse`, `Hall`, `Exchange`, `Sanctum`, `Wild` or `Relic`. They put up volumes (`Mass`) with `Frame`, and furnish them with `Rooms`.
3. The result is a `Drawing`, which has a `Brick` for each spot: what it is for (`Stuff`), how it is cut (`Shape`) and where it points.
4. `Decay` turns a drawing into a ruin. `Rampart` draws walls, `Depths` halls in the rock, and `Yard` gardens and fields.

## Streets

No two towns have the same streets. `Ways` lets two to four main roads wander from the square to where the gateways of a town wall are, and lanes branch off from them until they meet another street. The large buildings get their places near the square before there are lanes, so lanes go around them. Houses stand along both sides and look at the street, some closer than others, and a few have a path of their own behind the first row. Fields and gardens lie between them. A lane ends at the last house it leads to, and the rest of it comes into use when the town grows.

Houses only stand in four directions, because everything in them is drawn that way. Halls inside a mountain keep their straight passages.

`TownPlan.ways` is null for a town with straight streets. `Expansion`, `Parcels` and `Streets` ask for that and do both.

## Where the rest is

In `story`, `Layout` plans streets and lots, and `Drawings` keeps finished drawings. On the Minecraft side `Masonry` turns a brick into a block for the people and region, `Grading` fits the ground to a house, and `Commons` paves streets and lays out yards.

The same look and size always give the same drawing, and everything counts on that: chests, staff, war damage and repairs ask the drawing where things are.

Buildings are drawn with the door in the south and may stand turned. Always go through `PlacedPlot.at` and `PlacedPlot.turn` to find a spot in one. Kept the same in every building: the door in the middle of the south wall, a free middle of three by three blocks, the chests of a hoard one step north-east and north-west of it, and the engraving in the middle of the east wall.

`BuildingTest` walks through every kind of building: each floor, door and bed must be within reach, nothing may hang in the air, and the fixed spots must be there.
