# Coins and rare finds

People pay with coins of copper, silver and gold. Ten copper make a silver coin, and ten silver make a gold one.

## Your purse

Coins go into your purse as soon as you touch them. They take no room in your inventory, and you can pick them up with full hands. The lower right corner of the screen shows what you carry, and for a moment what you got or paid. Press H to hide it.

When you trade, the coins you need are laid out by themselves, and you get exact change back.

**If you die, your whole purse falls where you stood.** It glows, never vanishes, and goes to whoever picks it up. The game rule `keep_inventory` keeps it with you. With *Death is final*, it lies with the rest of your things.

## Bankers

Every town has a banker: in its [trading hall](trading-halls.md) if there is one, else in the hall of its rulers, the market or the tavern, else on the square. Goblins only have one where they have a trading hall. They

- keep coins for you. Any banker pays them out again, and your next character inherits them,
- buy emeralds for a silver coin each, so nothing from an older save is lost,
- fill a pouch with coins, to give away or to put in a chest. Use it to empty it into your purse.

## What pays

| Work | Pay |
| --- | --- |
| A quest | 12 to 75 silver, by how hard it is. You are told before you promise anything. |
| A hard quest | Also your pick of three things: a weapon, a piece of armor or a treasure. If you can't decide, anyone in that town keeps them for you. |
| Stopping a villain, killing a vampire | 50 and 30 silver |
| Freeing a road from bandits | 24 silver |
| Getting somebody out of the [lair of a night troll](night-creatures.md) | 40 silver if their family asked you, else 25 |
| Making a night troll let go of somebody | 10 silver |
| A task in a [town job](town-jobs.md) | 2 to 14 silver for an apprentice, up to three quarters more for a master. Danger pays best. |
| A battle | 10 silver, 2 for each enemy and 10 for scouting, 60 at most |
| Guarding a caravan | 6 silver, and 1 for each 100 blocks |
| Selling a load of what you grow, mine or make | 5 copper. The same thing costs a silver coin when you buy it. |
| Selling a load to a caravan | 7 copper |
| Selling anything else in a trading hall | A third of what it is worth |

A town that bought a lot from you today asks for more of everything until tomorrow. Together with the difference between what traders pay and what they ask, that keeps a big farm behind a good fight.

Miners still find emeralds, gods still like them, and no villager asks for them any more.

## Rare finds

Everything you kill may have something on it, besides its usual drops:

| Find | What it is |
| --- | --- |
| **Fine** | Superior gear with an enchantment, or a small treasure |
| **Rare** | Better gear with more enchantments, or a real treasure. Glows, does not vanish, and is announced in chat. |
| **Storied** | Masterful gear with a name of its own. Its description tells who carried it, a person from the history of the place, and who killed them. |
| **One of a kind** | An artifact: one that history lost, or one it never heard of. It goes into the legends that you won it. |

- An ordinary enemy has a rare find or better on 7 in 1,000 kills right after your last one. That grows by 4 in 100 with each hour of fighting without one, so it comes about once an hour or a little more often.
- Stronger enemies count for more, those with a name for two and a half times as much again, and great beasts such as dragons always have one.
- Enemies from spawners and spawn eggs have nothing. After 15 kills within 24 blocks in ten minutes, each further one has less.
- Goblins, bandits, soldiers, kobolds, animal people and the undead also carry a few coins, struck by their own people.
- Every hoard in a lair, camp or ruin holds one find.

## Trying it out

With cheats on, `/df coins 50` gives you 50 silver, and `/df loot fine`, `rare`, `storied` or `unique` drops a find in front of you.

## In the code

All amounts are in copper. Every price that is not worked out from something else is in `Prices`, the chances are in `Odds`, and what can be found is in `Finder`, all in `core`. `Market` turns the emerald offers of any villager or trader into coins before a player sees them, those of other mods included. Numbers saved by older versions, such as what is in a ruler's coffers, were emeralds and count as silver now.

`tools/make_coins.py` draws the coins and the pouch.
