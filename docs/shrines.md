# Gods and shrines

The gods of your Dwarf Fortress world listen here too. Their names and what they are gods of come from the export.

## Where to pray

- **Temples** stand where the export says, each with the altar of its god.
- **Small shrines** stand in towns without a temple, for the god most of the people there pray to. A people without gods has none.
- Ask anyone **"Who do you pray to?"** to hear about their god and the way to the nearest altar. The journal lists the temples of each place you have visited, and what their gods think of you.

Right-click the altar, a block of white quartz between candles. The bar under the picture shows how much the god favors you.

## What you can do

| | |
|---|---|
| **Pray** | Once a day. The god gets to know you, and from the second day on you are blessed for a day. Prayer alone earns at most 40 favor. |
| **Offer** what you hold | Every god takes gold, emeralds, diamonds and other precious things, and each likes a few ordinary ones. A goddess of agriculture takes wheat. Offerings earn up to 20 favor a day. From 60 favor on, blessings last two days, and those that can be stronger are. Things that have been renamed or enchanted are never taken. |
| **Cast the die** | Once a week. It can bring a blessing, a gift, or a full recovery, but also nothing or bad luck. Ask again too soon and you are warned. Ask once more and you are cursed. |

A day is a Minecraft day, and nights you sleep through count.

A town can give its temple to another faith. Its altar then belongs to the god of that faith, and a banner hangs beside it. See [Living faiths](living-faiths.md).

## Blessings and curses

| Gods of | Blessing | Curse | Gift |
|---|---|---|---|
| War, valor, fortresses | Strength | Weakness | Iron sword |
| Metals, mountains, crafts | Haste | Mining fatigue | Iron |
| Plants, animals, birth | More health | Hunger | Golden carrots |
| Water, rain, fish | Water breathing | Slowness | Nautilus shell |
| Sun, fire, light | Fire resistance | Weakness | Blaze powder |
| Death, night, dreams | Night vision | Slowness | Ender pearls |
| Wind, sky, travelers | Speed | Slowness | Feathers |
| Mercy, justice, family | Resistance | Weakness | Golden apple |
| Luck, trade, art, lies | Better prices | Bad luck | Emeralds |

Most gods have several of these. The blessing follows what most of them have in common, or else the first one.

**Gods are offended** when you break their altar, kill one of the townspeople inside their temple, or cast the die after a warning. You lose all their favor and are cursed for three days. Milk only helps for a moment. Offerings to the same god end a curse early, once the god is no longer angry. If someone sees you break an altar, the town minds as well. A broken altar works again once a block of chiseled quartz is put back in its place.

## How it works

- `core/.../faith/Gods` works out who worships whom. Exports often leave this out, so it tries, in order, the temple's own god, the religion that runs it, the gods most residents pray to, those of the town's rulers and civilization, those of its religions, and last a god of the same race.
- `TownPlan` keeps the god of a temple as the owner of the plot. It adds a small shrine last, so no other building moves. If a town has no free spot, the shrine takes a house nobody owns.
- `Domain` sorts Dwarf Fortress's spheres into the nine rows above. `Devotion` holds the rules for favor, and `Offering` what things are worth.
- What people have come to believe since the export is up to [Living faiths](living-faiths.md). `Gods` reads it from the site and the person, and falls back on the export.
- On the server, `Shrine` is one visit to an altar, `Faith` saves what the gods think of each player, and `Temples` finds altars.

Towns are built as their land is first seen, so shrines and candles only appear in towns you have not been to yet. Temples you have already found work as they are.

The favor, the offerings and most of the effects are made up. The weekly die, the warning and the curse after it follow Dwarf Fortress's adventure mode. The gods' worst curses are in [Vampires and werebeasts](vampires-and-werebeasts.md).
