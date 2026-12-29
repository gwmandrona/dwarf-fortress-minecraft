# Trading halls

Towns, cities, castles, fortresses, mountain halls, forest retreats and dark fortresses have a grand hall where strangers buy and sell.

## The hall

It is the largest building in town: a nave three floors high, with stalls on both sides, a gallery above them, and the bank and the notice boards at the far end.

- **Humans** build it with cross gables, timber frames and a turret.
- **Dwarves** build square towers of stone, and under a mountain they carve the whole hall out of the rock.
- **Elves** grow it from living trees, with their crowns as the roof.
- **Goblins** pile up a dark one with towers in front.

Behind the counters stand a grocer, an animal dealer, a metal trader, an arms dealer, a merchant and a curio dealer, all people of the town.

Goblin traders like coins more than fights. Their guards do not, so getting to the counter is up to you.

## Buying and selling

Use any trader. Each stall has a tab, and there is one for what you carry and one for the notice board.

- **Goods** come from what these people grow, make and catch: elves sell parrots and cherry wood, dwarves steel and plump helmets. New ones arrive every three days.
- **Every trader buys everything**, at any stall. Click a thing to see what it brings, or hold Shift to sell a stack at once. Things that you may regret selling ask a second time.
- **You get a third of what a thing is worth.** Good work is worth up to twice as much, wear takes some of it away, and each level of a spell adds something.
- **Rare finds** bring the most: about 6 silver for a fine one, 25 for a rare one, 50 for one with a name and 100 for an artifact.
- **What you sold** stays on the shelf for a few days, so you can buy it back.
- **Animals** that you buy come on a lead. To sell one, lead it to the counter. Tame beasts from the caverns bring a good price.
- **The more you sell on one day, the less a town gives you for more.** Rare finds are the exception. A few stacks of iron still bring only about a gold coin or two.
- The Appraiser skill helps you both ways, up to 10%.

Food and metal cost twice as much in a town that is [short of them](shortages.md), and it also pays half as much again. Where there is plenty, both are a third lower. The most that a town ever pays for something is less than the least it ever asks, so nobody gets rich by walking from one stall to the next.

A town that calls you an enemy sells you nothing.

## The notice board

The signs at the end of the hall show what the town is short of, and who has a quest and what they pay. Quests of the town come first, then those of its neighbors. Use a sign to read them all and to promise something. It goes into your journal, and you get paid by whoever asked. The board also lists the [jobs](town-jobs.md) that the town offers.

## Small places

Hamlets and villages have one trader, in the market or the tavern or on the square. They have fewer goods and a thinner purse, and know the same notices.

## Worlds you already play

Every town you have not been near yet has its hall. In a town you had seen before, nothing moves: it has one trader at first, and builds a hall on free ground at its edge as history goes on, if there is room for one. Then the trader and the banker move in.

Make a copy of your save before you update.

## In the code

| Where | What |
| --- | --- |
| `core`, package `trade` | `Worth` works out what every item is worth, `Haggle` turns that into prices, `Stock` rolls the goods |
| `dfworlds/worth.txt` | What gathered things and animals are worth. The rest follows from the recipes, by the cheapest one. |
| `dfworlds/stock.txt` | What each stall can have, how much, how often and with which people |
| `core`, package `building` | `Exchange` draws the halls, `TradeFloor` says where people stand and signs hang |
| Package `trade` | `Appraisal` judges a stack, `Wares` saves the shelves, `Deals` does the trading, `TradePayloads` talks to the screen |
| `civic/Traders` | Hires the traders and writes on the signs |

Other mods' items that can be made from known things get a price from their recipes by themselves.

**To put up a new kind of notice**, write a `NoticeBoard.Source` and add it with `NoticeBoard.add` when the mod starts. It lists its notices for a town and does something when a player promises one. The signs, the screen and the check on the server need no change. `TownNotices` has two examples.
