# Alchemy

Plants, stones, metals and parts of beasts have hidden powers, and every world hands them out anew. An alchemist finds out what is in what, boils it in an alembic, and gets draughts, flasks to throw, oils for weapons and salves. Nothing about it is luck: whoever writes down what happened, and thinks, can work out the rest.

Minecraft's own brewing stand works as before. Its potions are safe and always the same. Alchemy has other effects, some of them stronger, and more ways to go wrong.

## The rules

They hold in every world. What they are filled with differs, and follows from the world's name.

1. There are **eight essences**, with names of their own in each world, such as Soot, Brine or Marrow.
2. Every **substance** holds one main essence. There are 106 of them, in eight families: flowers, fungi, herbs and seeds, stones, metals, parts of beasts, remains, and things from the water. Some rare ones are **potent**.
3. A whole **family** shares a trace of one more essence, its nature.
4. The essences come in four pairs of **opposites**, which destroy each other.
5. In a mixture, the main essence of a substance counts 2 (3 for a potent one) and its nature 1. What goes in first counts 1 more.
6. What is **strongest** at the end decides the power. What comes **second** decides the temper, such as lasting, spreading or patient.
7. From 5 points on, a brew has strength II, and from 7 points on III.
8. If two are **equally strong** at the top, they fight, and the still blows up. If almost nothing is left, you get gray water.

## Brewing

Make an **alembic** from three copper ingots, a glass bottle, two cobblestones and a campfire, or buy one in a trading hall. Use it, and click what you want to put in: two to four different substances, and what they are boiled with. That decides what you get.

| Boiled with | You get | What it does |
|---|---|---|
| A glass bottle | 2 draughts | The good side of the power, for two minutes |
| Honeycomb or a raw porkchop | 2 salves | The good side, weaker but three times as long. Also for companions, animals and villagers |
| Gunpowder | 3 flasks | The bad side for everyone within three blocks, for 8 seconds |
| A slimeball, a quarry bush or a sunflower | 2 oils | The bad side with each of the next 15 hits. Works on bows, too |

Then light it. The bellows make the fire hotter and the damper cooler, and the heat follows slowly. Every essence has a heat at which it **simmers**. Keep it there for twelve seconds. The better you do that, the longer the brew works: crude, plain, fine or pure.

Too hot, and it **spits**. If you do nothing about it for two and a half seconds, it blows up. That hurts and leaves you with a few seconds of what was in it, but it never kills you and breaks no blocks. If you walk away, the fire goes out after a while, and nothing is lost.

## Finding out

- **Taste** a substance by right-clicking it in the alembic's screen. It costs you one, tells you its essence, and does its worst to you for a few seconds, which tells you what that essence is good for. A beginner can do that once a day, and once more for every five levels of the skill.
- **Boil.** The smoke tells you which two essences are strongest. Whatever you brewed is written down.
- **Think.** Your notes draw every conclusion that must be true. For the rest, pencil in what you suspect. A full dot is certain, a ring is your guess.
- **Ask an apothecary.** They teach you something new for 3 silver, more as you know more. For 5 silver they tell you what is in the thing in your hand.
- **Read.** Old recipe pages lie in hidden places of dungeons, among the books of ruins, and in trading halls. An apothecary sells one for 15 silver. Each has a good recipe of this world, and teaches you what its parts hold.

Your notes open at the alembic, from the skill Alchemist in your journal, or with `/df brew`. They stay with you when you die. A new character starts with empty ones.

## Powers

A world has eight of these twelve, always with Mending.

| Good side | | Bad side | |
|---|---|---|---|
| **Mending** | Heals, and washes out all that is bad | **Wasting** | Less health, weaker hits |
| **Featherfoot** | High leaps, soft landings | **Unmooring** | They lose the ground under their feet |
| **Stoneflesh** | Armor, no knockback, slower feet | **Petrifying** | They cannot move |
| **Emberblood** | Fire cannot hurt you, and whoever hits you burns | **Burning Blood** | They burn, and it leaps to others |
| **Bloodthirst** | Your hits heal you | **Bleeding** | Every step hurts them |
| **Shadewalking** | Enemies notice you late | **Blinding** | They lose sight of you |
| **Fury** | Each hit makes the next one harder | **Madness** | They attack whoever is closest |
| **the Stormhand** | Every third hit throws lightning | **Conducting** | Every hit leaps on to their friends |
| **Earthsight** | You see ores and creatures through the ground | **Marking** | They glow, and their armor is worth less |
| **the Tide** | Breathe, swim and work under water | **Drowning** | They drown on dry land |
| **Frostwalking** | Water freezes under your feet, enemies near you get slow | **Freezing** | They get slow, and hits crack them |
| **Second Life** | You get up again if you die | **Doom** | If they die, they burst |

Nobody holds more than three good powers at once. Whoever has the good side of a power is safe from its bad side. Great beasts of 100 health or more shrug off Unmooring, Petrifying, Madness and Blinding, and suffer the rest for half as long.

| Temper | Draughts and salves | Flasks and oils |
|---|---|---|
| Lasting | Twice as long | Twice as long |
| Fierce | Stronger, half as long | Stronger, half as long |
| Spreading | Your side gets it too | Reaches further |
| Generous | Twice as many | Twice as many |
| Merciful | Heals two hearts at once | Spares you, your friends and townspeople |
| Patient | Waits until you have lost half your health | A flask lies in wait, an oil stays for twice as many hits |
| Venomous | Stronger, for two hearts | Poisons as well |
| Twofold | A second power | A second power |

## In the world

- Every town except those of goblins has an **apothecary**, usually in a temple, library or tavern. Every three days they need another brew and pay 12 to 21 silver for it, once. The notice board says which one.
- **Trading halls** sell brews, pages, alembics and some substances. They buy your brews for about a third of their worth.
- **Beast ichor** is potent. Beasts with 100 health or more leave it when a player kills them.
- About one bandit in six carries two flasks and throws them from a distance. They drop one if any is left.
- The skill **Alchemist** makes your brews last longer and the simmering heat easier to hold.

The setting **Risky alchemy** turns off what hurts: explosions and tasting do no harm, and bandits throw nothing.

Commands with cheats: `/df brew learn` (know everything), `/df brew page`, and `/df brew flask ember` (any form and power).

## How it works

- The core package `alchemy` holds the rules, without Minecraft. `Rules` deals out everything from the world's name, so nothing about it is saved. **Never change the order of its dice**, or the recipes of all worlds change. `Notes` holds what a player knows and draws conclusions. `Fire` is the heat.
- `dfworlds/substances.txt` lists the substances. To add one, append it to **the end of its family**. The lines before it decide what it holds.
- `Alchemy` registers everything in the game. `AlembicBlockEntity` is the still, `Workbench` checks what the screen asks for, and `Notebook` saves the notes with the player.
- `Powers` holds the 24 effects, and `Brewing` gives them. Other parts of the mod can call `Brewing.help` and `Brewing.harm`, for traps, blades or beasts of their own.
- `Samples` makes brews and pages for chests and shelves, `Orders` is what apothecaries need, and `Lessons` what they teach. The apothecaries are in `civic/Apothecaries`.
- `tools/make_alchemy.py` draws the pictures and writes models, names and the recipe.
- `AlchemyTest` checks the rules, `AlchemyGameTest` brews, throws and tastes on a server, and `AlchemyClientTest` does so in a real client and takes pictures.
