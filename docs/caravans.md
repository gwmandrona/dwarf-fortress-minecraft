# Caravans

Traders travel between the towns of the world, with guards and pack animals. You can meet them on the road, buy what they carry, guard them, or rob them.

## Meeting one

Up to four caravans at a time are on the roads around you. To find one, ask people **Have you heard any rumors?** If their town expects a caravan or has sent one out, they tell you about it first and mark it on your map. The mark moves along with it.

A caravan sets out from its home, goes to a town within 12 map tiles, trades there for about 7 minutes, and goes home with new goods. It follows roads and bridges where it can, a little slower than you walk. The trader who leads it is someone from its home town, and is missing there until it is back.

Who trades with whom comes from the world's history. Towns at war with each other do not trade, and goblins, kobolds, bandits and ruins get no caravans. If a war breaks out on the way, a caravan turns back.

## Trading

Use the trader to talk, or crouch and use them to trade at once. Each caravan sells seven things and buys three.

| From | Sells things like | Buys things like |
| --- | --- | --- |
| Dwarves | Stone, metal, steel, coal, tools, ale | Grain, bread, wood, wool, leather |
| Elves | Saplings, wood, bows, arrows, honeycomb, sometimes a [trained animal](animals.md) | Glass, pumpkins, melons, gold, clay |
| Humans | Wool, glass, bricks, paper, bread | Iron, coal, gold, stone bricks, carrots |

One of the seven is something fine that shops do not have, such as a diamond pickaxe or a golden apple. On the way home, a caravan sells goods of the people it visited.

The trader also has news from where they come from.

## Guarding

Ask **Do you need another guard?** If you give your word, the promise is in your journal. Walk along, within 48 blocks, and you are paid when you arrive: 6 silver and one more for each 100 blocks. If you were there for only part of the way, you get less, and for less than half of it nothing.

Guarded caravans are attacked more often, so you will not have come for nothing. Bandits come from the nearest camp. Elsewhere it can be wolves or bears, the dead of evil lands, or soldiers of a people at war with the traders. The caravan stops while its guards fight. It is lost if the trader dies.

Keeping your promise raises your standing with their people, more so if you fought. You also get thanks if you help a caravan without being asked.

## Their guards

Guards speak before they fight, see [Warnings](creatures-and-combat.md#warnings). If you come from a people at war with theirs, they tell you to keep your distance. One stray blow is forgiven.

## Robbing

**Hand over your goods.** If more than one guard is left, they fight you. Each companion beside you scares off one more. If they give in, the goods are yours, but the trader's people hold it against you, the trader will not forget you, and everyone hears of it.

If you kill the trader, the animals and what they carry are left behind. If no guard is left to tell, people only know that the caravan never arrived.

## What follows from it

- What happens to caravans becomes history. People tell of it as news, and it is in the story of the town that waited for it.
- When bandits rob a caravan, the goods are in the chest of their camp until someone fetches them. Rumors about the camp mention the robbery.
- A caravan that arrives brings a part of what the town is [short of](shortages.md). A town that waits in vain can run short.
- Traders can die on the road, and then their town has lost someone.

## Your own fortress

Traders also come to [a place you founded](fortress.md) or brought back, about every half hour that you spend there. They set up by the bell for 7 minutes.

## Settings

- `/gamerule dfworlds:caravans false` turns caravans off.
- `/df caravan` sends one to where you stand, with cheats on.
- On Peaceful, nobody attacks them.

## Limits

- It needs an export that says who holds each town. See [The living world](living-world.md#limits).
- Caravans go only where there is a way over land. Trade over water goes by [ship](seas-and-ships.md).
- When something blocks them for 15 seconds, they are moved a few steps on.
- While you are out of the game, time stands still for them.
- Every number here is a first guess, and has not been tried in long play.

## How it works

- `core/.../caravan` holds the rules without Minecraft: `Commerce` says who trades with whom, `Road` finds the way, `Holdup` what waits on it, and `Wares` the goods.
- `Caravans` keeps every caravan going, once a second. Where nobody is near, a caravan is only a number of blocks travelled, and chance decides its fights. `CaravanData` saves them.
- Within 88 blocks of a player, `Train` gives a caravan bodies: a wandering trader, soldiers and llamas. They go beyond 128 blocks, and are made anew each time.
- `CaravanTalk` is what the trader says. `Chronicler.loseCaravan` and `guardCaravan` write down what became of a caravan.
- `CaravanGameTest` walks with caravans in a real server. `CaravanClientTest` does so in a real client and takes pictures.
