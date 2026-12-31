# Cooking and brewing

Good food and drink are a pleasure and a small advantage for a long time. Nobody ever needs them: there is no thirst, nothing spoils, and Minecraft's own food works as before. Where [alchemy](alchemy.md) gives short and strong effects, a meal gives gentle ones that suit a plan.

## What food does

Every ingredient, from bread grain to kelp, is good for one of eight things. `larder.txt` lists them.

| Boost | Each level | At most |
|---|---|---|
| Traveler's Legs | Walks 5% faster | 15% |
| Miner's Arms | Digs and chops 10% faster | 30% |
| Hunter's Calm | 8% more damage to beasts and wild animals | 24% |
| Full Heart | 2 more health | 6 |
| Sea Legs | Swims faster, longer breath, better luck at fishing | |
| Night Watch | 6% less harm where the light is 7 or less | 18% |
| Clear Head | Learns every skill 10% faster | 30% |
| Warm Belly | Heals half a heart every 9, 6 or 4 seconds once nothing has hurt them for 10 seconds | |

A body has room for one meal and one drink. If both do the same, their levels add up, to three at most. A meal that does less never replaces a better one. Milk and other cures take nothing away. Death ends it.

## The cooking pot

A pot has its own fire. Two to five ingredients become as many servings in 10 seconds, plus one for cooks from level 7. The screen shows the result before the fire is lit, so there is nothing to spoil.

| | Boosts | Minutes |
|---|---|---|
| Thrown together | What most of it is good for, at level 2 from three alike | 6 to 10, one more for each different thing |
| A people's dish, 16 in all | One at level 2, one at level 1 | 15 |
| A town's own dish | One at level 3, one at level 1 | 20 |

The skill **Cook** adds up to 25%. Hot dishes last 25% longer for a quarter to half a day after cooking. Later they are fresh for 2 to 20 days, by kind. After that they last 60% as long.

## Recipes

`dishes.txt` has the dishes of the four peoples. Each town has one more, which follows from the world's name, the town and its people, so nothing of it is saved. Whoever conquers a town brings a dish of their own.

Players learn a recipe from cooks, at festivals, from a cook's page, by tasting what somebody else cooked (25%, and 5% more for each level of the skill), or by putting the right things into a pot. The town's dish can only be found that way in its town. A known recipe can be cooked anywhere.

The cookbook is in the pot's screen, on the skills page under Cook, and opens with `/df cook`.

## Casks

A cask takes 4 to 8 of one crop, one fruit, sweet thing or spice for the taste, and a bucket of water. There are twelve drinks, with the names that Dwarf Fortress gives them where it has one.

| Age | From | Level | Minutes |
|---|---|---|---|
| Young | half a day | 1 | 6 |
| Mellow | 1.5 days | 1 | 10 |
| Old | 4 days | 2 | 12 |
| Vintage | 8 days | 2 | 20 |

Drinks only get older than mellow in a cellar: no light from the sky around the cask, and no more than 7 from anything else. The time is that of the world's clock, so sleep counts, and so does the time while nobody is near. A broken cask keeps its contents.

Drinks go to the head as those of [taverns](civic-life.md#taverns) do. For dwarves they are half as strong and work 25% longer. Vampires get nothing from food or drink.

## The feast table

Six kinds of dishes and drinks fit on a table. An empty hand calls companions, other players and up to eight townspeople within 16 blocks. After 15 seconds, or once all are there, each eats one serving and drinks one bottle.

- Everybody gets all that the best dish does, and the main boost of the others.
- With three or more at the table it lasts 50% longer.
- Townspeople think better of the host once a day, by 6, or by 12 if they love the dish. If they hate it, they lose 3. Three who enjoyed it bring 2 points with their people.

## Tastes

Everybody loves one of nine kinds of food and hates another. It follows from who they are. Elves always hate meat, and more than half of all dwarves love mushrooms. It decides what a dish is worth as a gift, how a feast goes, and what guests in the [innkeeper's](town-jobs.md) tavern say to a dish of the player's own: they tip 6 copper more if they love it.

## Cooks

Every town except those of goblins has a **cook**, usually in the tavern. A plate of the town's dish costs 3 silver, a lesson 5, the town's secret 10, and a page from far away 8. Every three days they need food that gives a certain boost, or drinks of some age, and pay 7 to 14 silver for it, once. The notice board shows it.

Trading halls sell dishes, drinks, pots, casks and pages. A dish is worth 1 or 2 copper and a bottle 2 to 15, by age, and they pay a third of that, as for anything else.

## Trying it out

With cheats on: `/df cook learn` for all recipes, `/df cook pantry` for a pot, a cask, a table and ingredients, `/df cook vintage` for drinks, `/df cook feast` for a full table.

## For developers

1. `core/.../kitchen/` has the rules without Minecraft: `Ingredient`, `Kitchen` (what becomes of a mixture), `Recipe`, `Freshness`, `Liquor` and `Age`, `Meals` (what a body still digests), `Palate` and `Wanted` (orders of cooks).
2. `src/main/.../kitchen/` has the game: `Cookery` registers everything, `PotBlockEntity`, `CaskBlockEntity` and `FeastTableBlockEntity` do the work, `Boons` gives the effects, `Cookbook` keeps what players know. `civic/Cooks` are the people.
3. For a new ingredient, add a line to `larder.txt`. For a new dish, add one to `dishes.txt` and never change its key.
4. Don't change the order of the dice in `Recipe.local` or `Palate.of`, or every town gets another dish and everybody another taste. `KitchenTest` pins one of them.
5. `Larder` gives ready dishes and drinks to chests and traders. `Boons.eat` and `Boons.level` are for anything else that feeds people or asks how they were fed.
6. `tools/make_kitchen.py` draws the pictures and writes models, recipes and names.
