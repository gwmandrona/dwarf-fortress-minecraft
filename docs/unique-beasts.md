# One-of-a-kind beasts

Forgotten beasts, titans and demons are made up anew for each Dwarf Fortress world, and no two are alike. Each has a body, a skin, a voice, a trick and a weakness of its own here, and people describe it as it is.

## What you see

The first time you see one, the chat describes it in the game's own manner:

> A towering three-eyed scorpion composed of salt. It has lacy wings and curving tusks, and it moves deliberately. Beware its webs!

Everything in that text is really there. It has the three eyes, the wings and the tusks, it is made of salt, and it shoots webs. People who send you after it, or tell you where it lives, say the same in fewer words, together with what helps against it.

A beast never changes. It follows from the world's name, its race and its id, so nothing has to be saved, and everyone who asks gets the same answer. If the game described it, that description decides: see [Bring the real looks along](playing.md#optional-bring-the-real-looks-of-the-beasts-along). Without it, the export still says whether a beast flies, bleeds, burns and has hands, and what the demons are called. The rest is up to dice.

## The trick

It rears up for a second before each one, so there is time to react.

| Beware its | What happens | What helps |
|---|---|---|
| fire | A stream of fire, 11 blocks far | Run sideways, a wall, a shield |
| poisonous vapor | The same with poison | The same |
| poisonous gas | Poison hangs in the air for 10 seconds, where you stand and on the way there | Move on |
| deadly dust | Everyone within 6 blocks is hurt and thrown back | Step away when it rears up |
| deadly spittle | Three shots, up to 24 blocks far | Keep moving, a shield |
| webs | Slows you, and leaves cobwebs where you stand | Shears or a sword |
| noxious secretions | It leaves a trail of poison, and whoever strikes it from close by falls ill | A spear, a bow |
| poisonous bite, poisonous sting | Its blows make you ill. A sting is quicker and reaches farther. | A shield, armor |
| hunger for warm blood | It heals 4 hearts with each hit | Do not let it hit anyone |
| nothing | It hits harder, and throws you farther | |

Every poison does something else, and always the same for one beast: a fever makes you weak and hungry, numbness slow, rot wounds you like a wither, and there are dizziness, blindness and blisters.

Those with wings fly up and come down on you, also on a wall or a pillar. All of them breathe under water.

## What it is made of

| Material | Strong against | Weak against |
|---|---|---|
| Flesh | | |
| Stone | Blades (half), arrows (40%), fire | Pickaxes, 2.5 times the damage, and explosions |
| Metal | The same | A mace, 1.6 times, and explosions |
| Gems | Blades, arrows | A mace, explosions |
| Glass | | A mace, explosions |
| Salt, coal, amber, coral | | Pickaxes, explosions |
| Ice, snow | | Fire, 3 times |
| Mud, filth, ash, water, steam | Arrows go right through | It has less health |
| Flame | Fire. Its blows set you on fire. | Water, and bottles of it |

Poison does nothing to any of them but those of flesh. It leaves a few of what it was made of, and one piece with its name and description on it.

## Where they are

- **In the caverns.** A forgotten beast finds a player who spends time in a cavern, after ten minutes on average. See [Creatures](creatures-and-combat.md#megabeasts).
- **Above ground.** About every other year, one climbs out of the caverns for good, or a titan comes out of the wild. It takes an empty lair or a ruin, claims [land to hunt on](wild-lands.md), and attacks towns like other great beasts. There are never more than three of them this way. One that you have met below stays there.
- **In the underworld.** The master of the black hall is one.

The setting [Forgotten beasts](settings.md) turns the first two up, down or off.

## Try it

`/df beast` puts one before you. `/df beast a huge one-eyed crab composed of ruby. It has two long, curved horns. Beware its fire!` makes that one. Both need cheats.

## How it works

Everything is in `core/.../beast`, without any Minecraft in it, and all of it follows from one record:

1. `Forms` finds the `Form` of a figure from history. `Reading` understands descriptions and the names of demon kinds.
2. `Telling` puts a form into words.
3. `Bones` puts its body together from boxes, for 15 body plans, and says how each part moves. `Hide` paints the skin.
4. `Behemoth` is the creature in the game, and `BeastTricks` what it does. `BehemothRenderer` and `BehemothModel` draw it.

**Never change the order in which `Forms.invent` throws its dice.** It would give every beast in every world another body. `FormsTest` watches over that. New kinds of parts can go at the end.

Beasts that an older version of the mod gave the body of a ravager get their own when they load. They keep their wounds and their story.

## Limits

- Dragons, hydras, rocs, giants and colossi are not made up by the game. They have [bodies of their own](legendary-monsters.md) too, but one for each kind.
- The body follows from 130 animals that the mod knows. Any other animal gets four legs, and keeps its name.
- The script for the real descriptions has been tested against a stand-in for the game, but not yet in Dwarf Fortress itself.
