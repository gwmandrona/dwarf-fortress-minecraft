# Taming and mounts

Wolves, cats, horses and other animals are tamed as always in Minecraft. On top of that, you can catch and train wilder ones, ride them, and take them into battle. Some peoples of the world do the same.

## Who can be trained

| Animal | Where | Eats | Nature | Rides | Fights |
| --- | --- | --- | --- | --- | --- |
| Elk bird | [Caverns](caverns.md) 1 to 3 | Plants | Gentle | Fast | |
| Draltha | Caverns 1, 2 | Plants | Gentle | With a saddle, as a camel | |
| Giant olm | Lakes of caverns 1, 2 | Fish | Gentle | In water, also under it | |
| Rutherer | Caverns 2, 3 | Plants | Gentle | Slow | |
| Panda | Jungles | Plants | Gentle | Slow | Yes |
| Bear | Polar bears, in the cold | Meat | Fierce | Well | Yes |
| Blind cave bear | Caverns 1, 2 | Meat | Fierce | Well | Yes |
| Spider | Anywhere at night | Meat | Fierce | Well | Yes |
| Voracious cave crawler | Caverns 2, 3 | Meat | Fierce | Well | Yes |
| Beak dog | Under goblins | Meat | Fierce | Fastest | Yes |
| Giant cave spider | Caverns 1, 2 | Meat | Dreadful | Fast | Yes |
| Cave dragon | Cavern 3 | Meat | Dreadful | Fast | Yes |

Plants are crops, seeds, berries, bamboo and mushrooms. A named beast from history cannot be trained, nor the beast that a tribe asks you to kill.

## Catching

A **cage trap** takes five iron bars, three planks and a tripwire hook. Put it where a wild animal will walk, such as between you and a bear that chases you. The first one that steps on it is caught, however big it is, and you read in the chat where. Animals that are already trained walk over it safely.

Break the cage to carry it, with the animal inside, and put it down where you like. Time stands still in it. **Use** it with an empty hand to look at the animal or to open it.

## Lessons

Hold out food that the animal eats and use it on the animal, or on its cage. Each lesson costs one piece and goes well or not. Then the animal rests for two and a half minutes.

- **Gentle** ones can be taught where you meet them. 3 in 4 first lessons go well.
- **Fierce** and **dreadful** ones need a cage for the first lesson. Half of them go well, or a quarter.
- Each stage is a little harder than the one before. The skill **Animal trainer** adds up to 50 points to the chance.

| Stage | What it does | Forgets after |
| --- | --- | --- |
| Semi-wild | Leaves people alone | 1 day |
| Trained | Obeys, carries you, can learn to fight | 2 days |
| Well trained | | 4 days |
| Expertly trained | | 7 days |
| Masterfully trained | | 12 days |
| Tame | Never forgets | |

Without a good lesson in that time, it falls back by one stage, and in the end it is wild again. You are warned before. A day is 20 minutes, and only counts while you are in the game and the animal is near someone. Turn off **Animals forget** in the [World settings](settings.md) if you do not want that.

Only the **young** become tame for good, with their first good lesson. So look for a cub, or let two trained animals of a kind have one. Elk birds, dralthas, pandas and olms do, with the food that their body wants in Minecraft: seeds, cactus, bamboo and tropical fish.

## Orders

**Sneak and use** your animal with an empty hand. It can follow you, stay, or roam around the place where it is. It keeps up with you like a tamed wolf, and comes along on [fast travel](travel.md). There you can also set it free, and see when it needs its next lesson. Food heals it.

## Riding

Use a trained animal with an empty hand to climb on, and steer it like a horse. None but the draltha needs a saddle. An animal trained for war also bites what attacks you while you ride it. Spiders climb walls with you on their back.

## War animals

Choose **Train it for war** among the orders. Its next good lesson makes a war animal of it, with half again as much bite and a third more health. It fights whoever attacks you or it, and whatever you attack. It never hurts players, villagers, your companions or other people's animals. Your own tamed wolf can learn this too, and never forgets it.

## The peoples

| People | Bring to war |
| --- | --- |
| Humans | Warhorses, a few war dogs |
| Goblins | Beak dogs, which they ride |
| Elves | Unicorns, a few war bears |
| Dwarves, gnomes | War dogs |

About a third of the soldiers in a [raid](living-world.md#raids) or a patrol on the road have one. Armies that besiege [your fortress](fortress.md) bring only those that walk. Kill the rider, and the horse is yours to ride. A beak dog fights on, but you can catch it. War dogs and bears run away without their master. Turn off **War animals** in the World settings to keep everyone on foot.

Elven [caravans](caravans.md) sometimes sell a well trained elk bird, bear or panda in its cage.

In your own fortress, an **animal trainer** gives your animals their lessons, with food from the stores, and starts with the wild ones in cages.

## Trying it

`/df animal bear` gives you a trained bear in a cage, and `/df animal bear wild` a wild one. The names are those of the first table with `_` for spaces, except `cave_bear` and `cave_crawler`. It needs cheats.

## For other parts of the mod

- The rules are in `core/.../husbandry`: `Species`, `Stage`, `Training` and `Mounts`. What an animal knows is saved with it.
- `Animals.isTrained(entity)`, `isOwnedBy` and `follows` tell what is whose. A trained animal has no role in `MobRoles`, so nobody hunts or fears it.
- `Cavalry.equip(level, soldier, civ, race, rides)` gives a soldier what their people ride, by chance. `Cages.with(level, species, training)` makes a cage with an animal in it.
- `tools/make_animals.py` writes the pictures, the recipe and the lists of food.
- Cage traps, stages that fade, the young who stay tame and which people rides what follow the Dwarf Fortress wiki on [training](https://dwarffortresswiki.org/index.php/Tame) and [mounts](https://dwarffortresswiki.org/index.php/Mount). The times, chances and the food are made up, and war training is open to more animals than there.
