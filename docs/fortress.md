# Your own fortress

You can found a place of your own, and people of the world come to live there. You build it with ordinary blocks, and the mod works out what each room is for.

## Founding it

1. Find a spot in the wild, away from other places.
2. Put down a bell and at least 3 beds within 32 blocks of it.
3. Ring the bell, pick a name or type your own, and press **Found it**.

The journal (**J**) has a page **Your fortress** that explains this too. From then on, it shows how your place fares. You can also ring the bell and type `/df found <name>`.

One settler comes for each bed, up to seven. They are of your own people if those still have a town, and otherwise of the nearest people who have nothing against you. They walk in from the edge of the land around the bell, and bring a barrel with bread, ale and seeds for the first days. Some leave a town of their people and may bring their family. The rest are new to history.

**A ruin you reclaimed** works the same way. That takes six beds and a bell. Ruins you brought back before this existed join in when you visit them. If the export does not say whose ruin it was, the settlers who come have no names, and they cannot be given work.

## Rooms

A room is a closed space with a roof and a door. What stands in it makes it useful, and one room can be several things at once.

| Room | What makes it one | What it is good for |
| --- | --- | --- |
| Bedroom | One bed and no work in it | Settlers like a room of their own |
| Dormitory | More beds | Better than no roof |
| Storeroom | A chest or barrel, no bed | Everyone takes from it and brings to it |
| Kitchen | Furnace, smoker or campfire | A cook works here |
| Brewery | Cauldron or brewing stand | A brewer works here |
| Smithy | Blast furnace, anvil or smithing table | A smith works here |
| Mason's workshop | Stonecutter | A mason works here |
| Carpenter's workshop | Crafting table | A carpenter works here |
| Great hall | 4 stairs to sit on and 20 free blocks of floor | Cheers everyone up |
| Barracks | Grindstone | Guards gather here |

Chests and barrels within 3 blocks of the bell are stores too. Those in bedrooms, or elsewhere, stay private.

## Settlers

Settlers have names, families, moods, tastes and opinions of you, like [everyone else in the world](town-life.md). Someone who had a trade starts with it. The rest take what is missing. On the journal's page, click the arrows beside a job to change it.

Everyone works in daylight, about five times a day. The page says what each made last, and in red what keeps them from working. They get better with practice, and skilled people make more.

- **Farmers** harvest ripe crops and plant them again. The fields are yours to lay out.
- **Miners and woodcutters** bring in stone, a little ore, and logs. They change your land only where you [marked](#have-them-dig-and-build) it.
- **Cooks and brewers** turn crops and raw meat into meals and ale.
- **Smiths** make what your guards lack, smelt metal, and make [bronze and steel](metals-and-smithing.md).
- **Masons and carpenters** make stone bricks and planks for you to build with.
- **Animal trainers** teach [your animals](animals.md), also wild ones in cages, with food from the stores.
- **Mechanics** keep [your traps](machines.md#the-mechanic) loaded and make mechanisms.
- **Guards** take the best weapon and armor from the stores. They give them back when they get other work.

## Have them dig and build

You decide what goes where, and your settlers do the work.

1. In the journal, open **Your fortress**, click **Orders** at the top right, and take a **marking rod**. It costs nothing.
2. Hold it and click two corners. Lines show the area. Use the rod in the air to start over.
3. Choose what to do there. The lines change with your choice, so you see it before you give the order.

| Order | What it does | Who does it |
| --- | --- | --- |
| **Dig out** | A pit if you click the ground, a tunnel if you click a slope. You choose how deep. | Miners |
| **Dig stairs down** | Cobblestone stairs from the first corner towards the second, one block down with each step | Miners |
| **House** | Walls, a pitched roof that sticks out by one block, a door and a torch: a room as soon as you put furniture in it. Logs in your stores become posts and beams, and glass becomes windows | Masons or carpenters |
| **Walls** | Around the area, or one straight wall | Masons or carpenters |
| **Floor** | In place of the ground. It also makes a bridge. | Masons or carpenters |
| **Fill up** | A solid block | Masons or carpenters |
| **Fell trees** | Whole trunks, up to 32 blocks high | Woodcutters |

Masons build with stone and everything like it, and carpenters with logs and planks. They take it from your stores, one block at a time, and what is dug goes there. If something runs out, the Orders page says what is missing, and they go back to their workshops until there is more. A mason with cobblestone makes the bricks that the house waits for.

They walk there and work by daylight, about a block every one or two seconds. More people of the same job, and more skilled ones, are faster. Unhappy ones take twice as long. The first order comes first, and **First** moves one to the top.

**What they never touch:** anything outside the lines, and anything you built inside them. They dig only what is there by nature, and leave a block that holds up your torch, door, sign or fence. They also leave blocks beside water or lava, so nothing floods. When an order is done, you are told how many blocks had to stay.

Limits: 12 orders at once, 4,096 blocks and 32 blocks a side for each, and all of it within the fortress. Nobody mines obsidian or adamantine, so your settlers never open the underworld. The stores keep up to 128 of each kind of stone and earth, and the rest is cleared away. Ore is always kept.

You can also type it: `/df rod`, click the corners, and then `/df order house 3 oak_planks`.

## Food and newcomers

Each day everyone eats. After three days without enough food, someone leaves, and goes on to live in another town. When there are free beds and food to spare, up to three more people come each day, until there are 30. At 12 people your place becomes a village, and at 24 a town.

While you are away, time stands still for your fortress: nobody eats, works, or leaves.

## Sieges

Your place is part of the world. Enemies of its people know of it, and once five people live there, an army or a beast may come. The more people, the likelier it is and the more of them come: 4 for a hamlet of five, up to 16.

You are warned before they arrive. They come from outside and make for the bell. Wooden doors do not hold for long, but iron ones do, and so do walls. Your guards meet them, and everyone else runs. The more guards and the better their gear, the better your chances. [Drawbridges, floodgates and traps](machines.md#gates-and-bridges) hold them up, and a siege alarm can set them off by itself.

If you drive them off, or none of them is near the bell after five minutes, your place has held. If they win, they take a third of what is in the stores. A place you founded is never destroyed or conquered. If you leave while they fight, what counts is how it stands at that moment. If you leave before they arrive, chance decides, and more guards make for better odds.

Settlers who fall are gone for good, and those who loved them mourn.

To turn sieges off, use `/gamerule dfworlds:raids false`. To try one out, stand in your fortress and use `/df raid` with cheats on.

## Traders

A [caravan](caravans.md#your-own-fortress) comes by about every half hour that you spend there, and sets up by the bell.

**Trade deals** are agreed on once and settled at every visit. Talk to the leader while the caravan rests at your place, and choose **Let us make a deal for every visit**. You get three offers, such as 84 wheat for 4 lanterns, at about 30% less than at the stall. From then on:

- Your settlers hand over the goods from the stores, and put what they get there. You need not be at the bell, only in your fortress.
- If the goods are missing, the traders wait for them as long as they stay. The first visit after you agree does not count. After two visits in a row without them, the deal is off, and their people think less of you.
- Peoples you have a deal with send most of the caravans.

In the journal, click **Trade** at the top right of the page to see your deals, what is missing, and to end one. You can have two at once, and more with a noble.

## Nobles

Once 12 people live in your place, a baron or baroness may move in at the end of a day. They need a free bed, and will not come before you have a bedroom: a room with a single bed.

- **What you get:** up to four trade deals, and caravans come a quarter sooner. At 24 people, a baron becomes a count: up to six deals, and caravans twice as often.
- **What it costs:** nobles do no work. In most weeks they want something, within a few days. Put it in a storeroom, and they take it at the end of the day and leave emeralds for it. Or bring it to them yourself.
- **If they do not get it:** when it was for themselves, they sulk. When it was an order for the place, someone is beaten for it, is unhappy, and does not work for a day. After three times in a row, they leave, and their people think less of you.

They take the first bedroom, and are unhappy without one. To be rid of them, talk to them about their stay. Another one comes two weeks later at the earliest. Their weeks are counted in days that you spend there, so nothing runs out while you are away.

To have none at all, turn off **Nobles** on the settings page, or use `/gamerule dfworlds:nobles false`.

## Limits

- It needs an export from DFHack that says who holds each town. See [The living world](living-world.md#limits).
- Settlers who cannot find the way to their work within 15 seconds are simply there. The same goes for the way back out of a pit.
- A room with more than 4,096 blocks of air in it counts as outdoors.
- Every number here is a first guess, and has not been tried in long play.

## How it works

- `core/.../fortress` holds the rules without Minecraft: `Survey` finds the rooms, `Work` says who makes what from what, and `Growth` who comes and who attacks.
- `Founding` checks the spot and names it. `Forts` runs each place once a second while a player is near: work, meals, arrivals. `FortData` saves it. `Surveyor` looks at the blocks every 30 seconds, and `Storeroom` is all the stores together.
- `Plan` turns two clicks into pieces with an order to them, so that nobody digs away the ground they need or puts on a roof before the walls. `Groundwork` says what may be done to each block and does it, and `Labors` sends people there. A plan is never ticked off: what is left is seen from the blocks themselves, so you can help, or change something. `Marking` is the rod.
- `Deal` makes the offers and `Bargains` settles them with whichever caravan rests at the bell. `Court` runs the noble, with the same `Demand` that [rulers of towns](civic-life.md) use, but by the days of the fortress.
- History does the rest. `Chronicler.found`, `settle` and `leave` write down who founds a place and who comes and goes, so rumors, conversations, raids and the map know of it as of any other. `StoryLevel.founded` gives it a place in the world.
- `Guards` gives a settler the will to fight. `Raids` sends the enemies.
- `FortressGameTest` founds a place, lives in it and has it attacked. `FortressClientTest` does so in a real client and takes pictures.
