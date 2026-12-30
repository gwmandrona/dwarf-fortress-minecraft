# Land and houses

Towns sell land and houses. What you buy is yours to build on, to live in and to sell again.

## Buying

Whoever speaks for a town sells its land: the ruler, or the most important person there. The [notice board](trading-halls.md#the-notice-board) in a hall says who that is. Ask them about land or a house, and you see a map of the town with everything that is for sale.

- **Houses** that nobody with a name lives in, up to four at a time. Those that stand empty because people left are much cheaper, and are made fit to live in when you buy one. In a mountain, homes in the rock are for sale as well.
- **Plots** of 13 by 13 blocks, up to four at a time, on the street plan of the town.
- **Large plots** of 29 by 29 blocks, up to two at a time, for those who are respected there.

"Show edges" outlines a place in the world for two minutes, before you buy it and after. You can own three places in each town, in as many towns as you like. People who distrust you sell you nothing. Goblins only sell to those who serve them.

## Prices

| | Hamlet | Village | Town |
| --- | --- | --- | --- |
| Plot | 20 silver | 40 | 80 |
| Large plot | 60 | 120 | 240 |
| House, for each block of floor, on top of the plot | 4 copper | 6 | 9 |

A small house in a hamlet costs about 60 silver, and one with two floors in a town more than 200. The screen shows each reason why a price is higher or lower:

| Reason | Price |
| --- | --- |
| Close to the square, at the edge of town | +15%, -10% |
| The house stands empty | -35% |
| The town was attacked in the last three years | -25% |
| People move to the town, or leave it | +20%, -20% |
| It has a wall | +10% |
| It is short of food or metal | -10% |
| You are a stranger, honored, or the town's lord | +15%, -10%, -50% |

To sell, go to the same person. The town gives three quarters of what the place is worth today, but never more than you paid. So it is worth waiting for a town to recover, but nobody gets rich by moving house.

## What it means to own a place

- **Build** what you like, and take down what you like. There are no rules. The town plans its new houses, halls and walls around your land.
- **Your things are safe from others.** What is in the chests of a house you buy is yours. If another player takes something from your chests, that is theft, and whoever sees it holds it against them. You are told as well. On the page Homes in the journal you can share a place with friends.
- **Sleep at home** in your own bed: it heals you, and you learn all skills a quarter faster for a day.
- **No monsters** appear on your land by themselves, however dark it is. Raiders and beasts can still come.
- **Neighbors** greet you as one, and you pay 5% less in the trading hall. The town thinks a little better of you when you first settle there, and it becomes part of your legend.
- Nobody moves into your house or sleeps in your bed.

## Having a house built

On a plot, you can ask the townspeople to build a house in the style of their town. It has two floors of 9 by 9 blocks, and you pay for the floor as above, but not for the ground again. They come with their tools and put it up block by block in the middle of your land, before anything of their own. They clear trees and stones, but nothing that you built: if something is in the way, they tell you where.

## When the world goes on

- **The town grows, shrinks or is plundered:** nothing on your land changes.
- **Others conquer it:** those who think well enough of you, or whom you serve, respect what you bought. Others do not. The place is still there, but nobody protects it, and you cannot sell it, until you pay the new rulers a quarter of its worth, win their respect, or the old ones come back. Goblins never respect it by themselves.
- **It is destroyed:** your house stays as you left it, among the ruins. It counts again when people come back.
- **You die for good or retire:** whoever you play next inherits everything.

## For developers

- Core: `property/Holding`, `property/Valuation` and `story/Parcels`, which finds land on the street plan of a town. Fixed prices are in `coin/Prices`.
- Game: `story/Property` (offers, deals, rights, what history does), `story/PropertyData` (saved data "property") and `story/HomePage` (journal). On the client: `PropertyScreen`.
- `StoryLevel.isOwned(placed)` is true for the houses of players. Everything that changes the buildings of a town, or puts people or things into them, has to leave those alone.
- `Property.isOwned(level, pos)` answers for any block, for example before something builds there.
- Houses that players order are numbered from 2000 in `GrowthData`, and stay in `PropertyData` as commissions even after they are sold, because the layout of the town needs them.
- A shop of the player's own is not built yet. It could be a holding with a stall, paid when the player comes back.
