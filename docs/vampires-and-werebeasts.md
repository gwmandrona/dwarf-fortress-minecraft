# Vampires and werebeasts

Some of the people in your world are not what they seem. The export says who is under a curse, and those are the ones you meet. If a world has none to spare, one is made up, with a god who cursed them long ago.

## A vampire in town

A vampire lives in a town under a false name. By day they are like anyone else. At night they kill.

1. **Somebody is found dead**, without a drop of blood left. The chat tells you, and people talk about it.
2. **Ask around.** While it goes on, everyone in that town can be asked "What do you know about the deaths?". The journal keeps what you hear, under **Places and history**.
3. **Work out who lies.** The vampire is never seen to eat, has not aged in sixty years, or claims to have been with someone who says otherwise. Not everyone helps: people blame neighbours they cannot stand, and one innocent was outside that night. Somebody else can vouch for that one. The answer can always be found.
4. **Accuse them.** If you are right, the mask falls and they fight. If you are wrong, that person holds it against you, your standing drops, and nobody listens to you again until the next day.

You can also catch them in the act, by watching from less than 24 blocks away when they bend over a victim. That saves the victim. Striking a vampire unmasks them too, and is no crime. Striking anyone else still is.

An unmasked vampire is fast and strong, and heals with each blow they land. Killing them earns 12 emeralds, standing with the town, and the friendship of the victims' families. They leave a bottle of **Vampire's Blood**.

After four deaths or three wrong accusations, the vampire leaves. The same one can turn up again in another town, under another name.

The vampire never kills rulers, children, companions, or anyone you owe something. Friends of yours are only in danger when nobody else is left.

## The full moon

The moon is full one night in eight. The very first night of a world stays quiet. From then on, a werebeast can come at dusk:

- **Someone in town turns,** if they are cursed or were bitten before. At dawn they wake up at home and remember nothing. If you kill the beast, that person is dead.
- **One comes from outside,** in about seven of ten full moons in a town, and four of ten elsewhere. It is one from your world's history if any is alive.

| Beast | Looks like | Cannot stand |
|---|---|---|
| Werewolf | A huge wolf | Gold |
| Werebear | A large polar bear | Copper |
| Wereboar | A small ravager | Iron |

Weapons of the right metal hurt twice as much. Kinds that Minecraft has no body for, such as werelizards, take one of these three shapes.

One bite in five that gets past your shield curses you. Townspeople who survive a bite can be cursed as well.

## If you are cursed

| | Werebeast | Vampire |
|---|---|---|
| How | A bite | Drinking Vampire's Blood |
| Good | At the full moon you are bigger, faster and stronger, and you heal | Always stronger and faster. You see in the dark, breathe under water, and the undead leave you alone |
| Bad | At the full moon you cannot sleep or talk, you strike whatever comes near, and guards attack you | Food does nothing. You live on blood |

**To drink blood,** crouch and use a sleeping person or a farm animal with an empty hand. Each drink fills three shanks of the normal hunger bar and costs them three hearts, so do not take too much from one. If one of their people sees it, it is a crime.

**To be cured** of either, eat a golden apple while you have the Weakness effect. That is how Minecraft cures zombie villagers. Dying does not end a curse.

The **You** page of the journal says what you are.

## Settings

| Setting or command | What it does |
|---|---|
| `/gamerule dfworlds:vampires true` | Whether vampires hunt in towns near you |
| `/gamerule dfworlds:werebeasts true` | Whether the full moon does anything, to you as well |
| `/df vampire` | Starts a hunt in the town you are in. Needs cheats. |
| `/df moon` | Skips ahead to the evening of the next full moon. Needs cheats. |

## When it happens

- The first vampire hunts after 30 minutes spent in living towns, and each later one after 60 to 120 more. There is only one at a time, and it kills every second night.
- A town needs at least seven grown people with names, the vampire included. Goblin towns have none.
- The vampire only kills while a player is in town. If you stay away for more than 12 days, they move on.
- The town is safe from the rest of history while a vampire hunts there. See [The living world](living-world.md#what-is-safe-from-it).
- Vampires need history to go on, so they stop with `season_minutes 0`. The moon does not care.

## How it differs from Dwarf Fortress

- There, a vampire can be found out by looking through records. Here, you ask people.
- There, a werebeast's curse has no cure.
- There, every kind of animal can be a werebeast, each with a metal of its own.

## How it works

Code without Minecraft classes is in `core/.../curse`, and the game side is in `src/main/java/.../story` and `.../curse`.

1. `Curses` tells who is a vampire or a werebeast, from the figure's `active_interaction` or the event that cursed them.
2. `Masquerade` splits each exported vampire who lives in a town into two figures: the vampire, whose home nobody knows, and a townsperson with the false name, called the mask. So no story, quest or journal page can give them away. The false name is the one from the export's `identities`.
3. `Chronicler.disguise` sends a wandering or made-up vampire to a town. `vampire unmasked` and `vampire fled` are the events that end it.
4. `Casebook` decides what each person knows. It never changes during a hunt.
5. `Vampires` runs the hunt, and `VampireCase` is its saved state, in `CurseData`.
6. `Werebeasts` runs the full moon, and `Affliction` holds the curses of players.
