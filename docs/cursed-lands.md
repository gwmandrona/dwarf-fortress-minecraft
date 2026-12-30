# Cursed lands

Every evil land in the world has a curse of its own, as in Dwarf Fortress: foul rain, clouds that creep over the ground, dead who get up again, or two of these. No two lands next to each other in size have the same one. The export does not say what the curses are, so they follow from the world's name and the number of the region. They are the same in every save of a world.

Your screen names the curse under the name of the land. The first time you come to one, the chat tells you what it does and what helps.

## What can happen

A spell comes about every 15 to 20 minutes and lasts two and a half to three and a half minutes. Half a minute before, you get a warning in the chat and hear a sound.

| Curse | What it does |
|---|---|
| **Rain of blood** | Nothing. It is only disgusting. |
| **Rain of slime, ichor, goo, filth, ooze or mucus** | One of these, depending on the land: hunger, blisters, slow hands and feet, weakness, or bad sight. Blisters never take you below three hearts. |
| **Clouds** of murk, fog, dust, ash, miasma or gloom | The same, or they make husks. |
| **Clouds that make husks** | After ten seconds in one you feel weak and slow, after twenty it hurts. If it kills you, something with your name gets up. Your things drop as usual. |
| **Restless dead** | Whoever falls there gets up once, after 20 to 30 seconds: people, animals and the dead themselves. During a spell, up to five more claw their way out of the ground around you, and crumble when it is over. |

Clouds gather upwind, about 60 blocks away, and creep past at a third of your walking speed. They reach nine blocks up and cannot leave the cursed land.

A cloud that makes husks also takes wild animals, and nameless goblins, bandits, soldiers and caravan guards. They keep their weapons. It never takes villagers, anyone with a name in history, animals that are tamed, trained or named, or any animal close to a house.

Where a necromancer has spread evil, the dead are always restless. Around an open way to the underworld, hot cinders drift instead of the usual cloud.

## What helps

- **A roof.** Trees keep the rain off, but no clouds. The dead do not come out of the ground while you are under a roof, or near houses.
- **A waxed hood** keeps off more than half, and each piece of armor a tenth. It wears out after four minutes of bad weather, and honeycomb repairs it. Make it from three leather, two honeycomb and a string, or buy it in a town near a cursed land.
- **Water.** What is on your skin wears off within a minute, or in four seconds in water. Ordinary rain works too.
- **Fire or a shovel.** Whoever burns stays down. So does whoever you bury: use a shovel on the ground where they fell.
- **Asking.** People in towns up to four world tiles away tell you where the cursed land is, what it does, and when it comes next. They are right.

Nothing here breaks or changes what you have built or planted.

## Why go in

**Sliver barbs** only grow on cursed land. Up to three come up around you when a spell ends and you are still there. They wither if you leave them. A barb is worth 9 silver in a trading hall, of which you get a third, like for other goods.

Three barbs and a glass bottle make **gutter cruor**. For three minutes after drinking it, the dead take you for one of their own, everywhere in the world. Those you hit fight back.

## Towns and roads

While there is bad weather over a town, its people go home and stay there. Caravans and armies wait outside a cursed land until it is over. If it catches them inside, they hurry on, and a cloud can take their soldiers.

## Setting and commands

**Cursed lands** on the [World settings](settings.md) page: off, half as often, usual, more often. On Peaceful, nobody dies of it, no clouds turn anyone, and nobody gets up.

With cheats, on cursed land: `/df land rain`, `/df land cloud`, `/df land dead`, and `/df land stop`. `/df wild evil` can turn other land evil near a necromancer's tower.

## Where things are

- `blight` in `core`: `Blights` deals the curses, `Forecast` says when, `Exposure` how much. Never change the order of the dice in `Blights`, or old saves get other curses. `BlightTest` checks both worlds that come with the mod.
- `blight` in the mod: `CursedLands` runs the spells, clouds and warnings, `Exposed` does the harm, `Restless` raises the dead, `Growths` has the barbs, the cruor and the hood, `Neighbors` is what towns know. `Turned` in `creature` makes the bodies.
- `CursedSky` in the client draws rain, clouds and haze. The server tells it the color of the rain, and where clouds began.
- `tools/make_blight.py` draws the pictures and writes recipes and names.
- `CursedGameTest` stands in all of it on a server. `CursedClientTest` does so in a real client and takes pictures.
