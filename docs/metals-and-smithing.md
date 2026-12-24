# Metals and smithing

Three metals of Dwarf Fortress join Minecraft's own. You mine, smelt and craft with them as you always have.

| Metal | How you get it | What it is good for |
| --- | --- | --- |
| **Bronze** | One copper ingot and one tin ingot make two bars. Tin ore lies in stone and in deepslate | As good as iron, and lasts half again as long |
| **Steel** | Iron ingot, coal or charcoal, and a flux stone (calcite or dripstone) make pig iron. Smelt that into steel | Digs what diamond digs, obsidian too, but lasts a little less long |
| **Adamantine** | Only in the obsidian spires of the magma sea, and only with steel, diamond or better. Smelt it into strands, and three strands make a wafer | Better than netherite, and fireproof |

Each metal makes a sword, spear, axe, pickaxe, shovel and hoe, and a full set of armor, with the usual recipes. Nine bars make a block. Netherite is still where Minecraft has it.

The spires are where [the underworld](underworld.md) begins, so mind how deep you dig.

## Land you explored before

Land from before this version gets the new ores the next time you are near it. They take the place of rock that nobody has touched. What you built, dug out or placed stays as it is.

## How good it is

Every metal weapon, tool and piece of armor you craft gets a quality, once you take it from the grid. The better you are as a [metalsmith](creatures-and-combat.md#skills), the better it gets.

| Mark | Quality | Lasts longer by | Weapon damage | Digging | Armor toughness |
| --- | --- | --- | --- | --- | --- |
| none | Ordinary | | | | |
| - | Well-crafted | 20% | +0.5 | +1 | +0.2 |
| + | Finely-crafted | 40% | +1 | +2 | +0.4 |
| * | Superior | 60% | +1.5 | +3 | +0.6 |
| ≡ | Exceptional | 80% | +2 | +4 | +0.8 |
| ☼ | Masterwork | 100% | +2.5 | +5 | +1 |

A beginner's work is ordinary five times out of six. About one in four things a legendary smith makes is a masterwork. Digging works like levels of the Efficiency enchantment, but adds less.

- Minecraft's own metal gear has quality too, from copper to netherite.
- Two damaged things put together are as good as the worse of the two.
- A netherite upgrade and an anvil keep the quality.

## Having something made

Every town has a smith: whoever knows the most about metal there. Their name plate says so when you talk, and the journal names them under **Places and history**.

Choose **I want something made to order.** Pick a sword, battle axe, spear, pick, helm or breastplate, and then the metal. You bring the bars and pay in emeralds. Better smiths cost more, and people who respect you ask half.

It takes half a day. Sleeping and [travelling](travel.md) count. You get a message when it is ready, and the order is under **Promises** in your journal. The smith gives it a name of its own. If you have slain someone the world remembers, their image is on it.

- Dwarves work every metal, adamantine too. Humans and others work bronze and iron, and elves only bronze.
- A trained smith's order is always at least superior.
- One order at a time in each town. If the smith is gone, someone else there keeps it for you.

Weaponsmiths, armorers and toolsmiths in towns also sell tin, bronze and ready-made gear. Among dwarves, that is steel.

## In the rest of the world

- Smiths of [your own fortress](fortress.md) smelt copper and tin too, and make bronze, and steel once there is iron to spare and flux in the stores.
- [Caravans](caravans.md) carry the new metals, and [strange moods](strange-moods.md) can ask for them.
- The mod now has blocks and items of its own, so everyone who joins a server with it needs the mod too.

## How it works

- `core/.../smithing` has the rules: `Quality`, `Metal`, `Arms` and `Smith`.
- `Metals` registers blocks and items. `Workmanship` is the data component `dfworlds:workmanship`, and `Forge` decides it when a player takes something.
- What counts is the item tag `dfworlds:metalwork`. Flux stones are the item tag `dfworlds:flux`.
- `DfTerrain.newOres` lists what a chunk made before this version lacks. `Veins` puts it there once, and notes that in the chunk.
- `Smiths` takes orders and stocks shops. `OrderData` saves the orders.
- `tools/make_metals.py` draws the pictures and writes the models, recipes, tags and names. Change it there and run it again.
