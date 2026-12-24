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
- **Miners and woodcutters** bring in stone, a little ore, and logs. They do not change your land.
- **Cooks and brewers** turn crops and raw meat into meals and ale.
- **Smiths** make what your guards lack, smelt metal, and make [bronze and steel](metals-and-smithing.md).
- **Masons and carpenters** make stone bricks and planks for you to build with.
- **Guards** take the best weapon and armor from the stores. They give them back when they get other work.

Each day everyone eats. After three days without enough food, someone leaves, and goes on to live in another town. When there are free beds and food to spare, up to three more people come each day, until there are 30. At 12 people your place becomes a village, and at 24 a town.

While you are away, time stands still for your fortress: nobody eats, works, or leaves.

## Sieges

Your place is part of the world. Enemies of its people know of it, and once five people live there, an army or a beast may come. The more people, the likelier it is and the more of them come: 4 for a hamlet of five, up to 16.

You are warned before they arrive. They come from outside and make for the bell. Wooden doors do not hold for long, but iron ones do, and so do walls. Your guards meet them, and everyone else runs. The more guards and the better their gear, the better your chances.

If you drive them off, or none of them is near the bell after five minutes, your place has held. If they win, they take a third of what is in the stores. A place you founded is never destroyed or conquered. If you leave while they fight, what counts is how it stands at that moment. If you leave before they arrive, chance decides, and more guards make for better odds.

Settlers who fall are gone for good, and those who loved them mourn.

To turn sieges off, use `/gamerule dfworlds:raids false`. To try one out, stand in your fortress and use `/df raid` with cheats on.

## Traders

A [caravan](caravans.md#your-own-fortress) comes by about every half hour that you spend there, and sets up by the bell.

## Limits

- It needs an export from DFHack that says who holds each town. See [The living world](living-world.md#limits).
- Settlers do not build or dig. That is up to you.
- A room with more than 4,096 blocks of air in it counts as outdoors.
- Every number here is a first guess, and has not been tried in long play.

## How it works

- `core/.../fortress` holds the rules without Minecraft: `Survey` finds the rooms, `Work` says who makes what from what, and `Growth` who comes and who attacks.
- `Founding` checks the spot and names it. `Forts` runs each place once a second while a player is near: work, meals, arrivals. `FortData` saves it. `Surveyor` looks at the blocks every 30 seconds, and `Storeroom` is all the stores together.
- History does the rest. `Chronicler.found`, `settle` and `leave` write down who founds a place and who comes and goes, so rumors, conversations, raids and the map know of it as of any other. `StoryLevel.founded` gives it a place in the world.
- `Guards` gives a settler the will to fight. `Raids` sends the enemies.
- `FortressGameTest` founds a place, lives in it and has it attacked. `FortressClientTest` does so in a real client and takes pictures.
