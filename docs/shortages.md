# Shortages and plenty

Part of [the living world](living-world.md). Towns can run short of food or of metal, and there is always a reason that you can find out and do something about.

## Noticing it

- **When you arrive,** the line under the name of the town says that food or metal is dear, or cheaper than ever.
- **In the square** stands a sign. Next to it people cook thin soup and an empty barrel lies open, or an anvil stands cold. In good times there are pumpkins and hay, or cut stone and lanterns.
- **In the shops** the barrels that held food or metal are empty, until there is enough again.
- **In the prices.** What is short costs twice as much, and whoever trades there gives an emerald for half as much of it. What there is plenty of costs a third less.
- **In talk.** People grumble or boast about it, and it is what hungry people think of most. In towns up to 12 map tiles away, someone tells you when you ask for rumors.
- **In the news.** If you have been to the town, a message tells you when it begins and ends.

Your own hunger has nothing to do with it. You can still eat what you carry.

## Why it happens

Ask anyone there. The question takes the place of the one about the town's old stories, which you find one step further.

| Cause | What happened | How it ends |
|---|---|---|
| **A bad harvest** | The fields of a whole region failed. People inside a mountain grow mushrooms and do not mind the weather. | The next harvest that does not fail |
| **A blocked road** | Bandits let no trader through. Mountain halls then lack food, and other towns metal. It also happens after caravans were lost. | Their leader dies |
| **A lost mine** | A tunnel fell in. Up to two towns that got their metal there may lack it too. | The mine is propped up |
| **Fire** | A villain's helper burned the stores. | A harvest |
| **War** | An army plundered the town. | A harvest |
| **A hard winter** | The snow lay deep, and what was put by did not last. Towns with a good harvest behind them are safe. | [Spring](seasons-and-festivals.md) |

After half a year, traders from far away also begin to help out.

## What you can do

- **Bring what they lack.** Anything fit to eat counts for as much as it feeds, and wheat and hay count too. For metal, bring bars of iron, copper, tin, bronze or steel. You see what they would take, and what they pay, before you agree. They pay an emerald for every four loaves of bread or two iron bars. Things with a name of their own or with an enchantment are never taken.
- **Prop up the mine** with 48 logs of any wood, for 8 emeralds. That ends it for every town that waits for the mine.
- **Free the road.** Say that you will see to the bandits, and their camp is marked on your map. When their leader is dead, the town gives you 16 emeralds.
- **Guard a caravan** that goes there. If it arrives, it brings part of what is missing.
- **Trade.** Buy where there is plenty, and sell where there is not.

Any of this raises your standing with their people, and they tell others who helped. If you give your word, the promise is in your journal, and chance neither ends the shortage nor harms the town while it waits for you. It waits for a year. Nobody holds it against you if you do not come.

## What follows if nobody helps

- In a hungry town no new houses go up, and some people leave for a town that has food.
- Rulers of hungry towns can go to war with a neighbour. What their army carries home feeds a hungry town of theirs.
- Traders prefer to go where something is short.
- A hungry town asks a third less in a [trade deal](fortress.md) with your own fortress for what you send it.
- Towns with plenty of food grow twice as fast.

You are not blamed for any of it. Your own fortress never runs short this way, because you look after it yourself.

## Settings

- **Shortages** on the [World settings](settings.md) page, or `/gamerule dfworlds:shortages false`, gives every town enough of everything.
- With **Towns change** off, squares and shops stay as they are. Prices and talk still change.
- `/df shortage food` and `/df shortage metal` make the town you stand in run short, with cheats on.

## How it works

1. `core/.../market` holds the terms: `Ware`, `Cause`, `Shortage`, `Plenty`, and `Want`, which is what people say about it.
2. `Markets` decides once a season who runs short and whose need ends. It writes the events `shortage began`, `shortage ended` and `plenty began`, and `Present` keeps count of what is still missing.
3. `Chronicler`, `Settlers` and `Schemers` do the rest: wars, people who leave, burned stores.
4. `Scarcity` is the game side: prices, talk, deliveries, promises and thanks. `ScarcityData` saves the promises, and what stands in which square.
5. `Stalls` changes the square and the shops. It takes only stacks that are still just as the shop got them, and puts back exactly those.
6. `MarketsTest` lets it play out in history, `ScarcityGameTest` helps towns in a real server, and `ScarcityClientTest` does so in a real client and takes pictures.

## Limits

- There are only two kinds of goods, food and metal, and a town lacks one at a time.
- Goblins and kobolds never run short, because they live on what they steal. Elves need no metal.
- On average about one town in ten lacks something. That number, the prices and the pay are first guesses and have not been tried in long play.
- What you buy in a shop does not make a town run short.
