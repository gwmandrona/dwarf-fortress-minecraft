# Hunting and the bestiary

Every kind of beast has weaknesses, and every world hands them out anew. A hunter watches a beast, finds out what it cannot stand, comes with the right weapon at the right moment, and cuts something useful out of it afterwards.

It covers Minecraft's creatures as well as the mod's: about sixty kinds that every world has, and besides them forgotten beasts, titans, demons, night trolls, experiments and werebeasts, which only one world has. People and tame animals are not hunted.

## What there is to know

The journal's tab **Beasts** has a page for each kind that the player has looked at. Everything on it is true: seen, tried, read, told, or the only possibility that is left.

| Fact | The same in every world? | How to learn it |
|---|---|---|
| Habits, with a hint at the weak moment | Habits yes | Watch: 12 points |
| Hide: how it stands up to blades, points and heavy things | Yes | Watch: 40 points |
| Weak moment | No | Watch: 90 points, or hit it at the right moment |
| Brew that does the most to it | No | Watching its habits leaves four. Try them with oils and flasks |
| Metal that it cannot bear | No | Hit it with weapons of different metals |
| Parts | Yes | Cut out each of them once |

A second of watching is one point, with a spyglass two, and unseen twice as much again. Watching works up to 32 blocks away, and 72 with a spyglass. A blow gives 2 points, a kill 6, a cut 10, and being hit 1.

Whoever hands out the hunters' work in a town tells a fact for 4 silver, or for 6 one about the beast that the player tracks. **Hunter's pages** tell two. They lie in hidden caches of dungeons, and trading halls sell some.

Beasts that are one of a kind have a page with their deeds and their lair, and a button to the legends library. Pages about dragons, hydras, rocs, colossi and giants name the worst three that live.

## Weaknesses

- **Weak moment**: from behind, just after its blow, before it notices, over food, in the head, in bright light, while wet, or from above. Each kind has one out of three to five that make sense for it. Damage times 1.4, from above times 1.2, because Minecraft already rewards that.
- **Hide**: between 0.65 and 1.4 times the damage, by weapon. The item tags `dfworlds:cutting`, `piercing` and `crushing` say what a weapon does. Pickaxes pierce and shovels crush. Arrows pierce.
- **Metal**: the clans of the dead, the night, the deep, giants, wyrms and fire share one each. Beasts that are one of a kind have their own, but those of stone, metal or anything else that is no flesh have none: what they are made of says what breaks them. Copper, iron, gold, silver or bronze. An alloy counts as every metal in it, see [Metals and smithing](metals-and-smithing.md). Damage times 1.4. Arrows carry no metal. Werebeasts keep the metals they had before.
- **Brew**: one of the world's eight. An oil or a flask of it works twice as long, even on great beasts, who shrug off some others.

Hide, moment and metal together do at most 2.2 times the damage.

The right metal and the right brew make a beast **reel** for 6 seconds: it is slow, does 30% less damage, does not heal, and uses none of its tricks. After that nothing makes it reel for 10 seconds.

## Bait and tracks

A musk gland with two pieces of meat, or with wheat and an apple, makes four baits. Bait on the ground draws up to three beasts with that diet from 40 blocks away, if they have no target. They eat for 8 seconds, and then not again for two minutes.

Whoever knows the habits of a kind can choose it as quarry in the journal. While they crouch, footprints that only they see lead to the nearest one within 64 blocks, and up to 160 with the skill. For a beast that is one of a kind, words tell where its lair is.

## Bodies and parts

Beasts killed by a player who carries a **skinning knife** stay where they fall for five minutes, at most twelve close together. Without a knife nothing changes. Young and tame ones, those from spawners and large slimes leave no body.

| Condition | Cuts | Chance for the finest part |
|---|---|---|
| Ruined | 1 | 5% |
| Torn | 2 | 20% |
| Good | 3 | 35% |
| Flawless | 4 | 55% |

One blow for every 8 health is what a beast usually takes. More blows spoil the body, and so do fire, explosions and poison. A last blow at the weak moment helps, and so does half as many blows as usual. Beasts with 100 health or more have twice as many cuts and give two of the usual parts at once.

The skill **Hunter** adds up to 35% to the chance for the finest part, and knowing all parts 10%.

There are 18 parts. Fourteen can be bound to gear with a sinew, one to each piece. Many work in the alembic. All can be sold, and hunters' tasks ask for some. Exact effects stand on the items.

## For developers

- Core package `hunt`: `Species` (read from `dfworlds/beasts.txt`, which explains its format), `Weaknesses`, `Bestiary`, `Pages`, `Part`, `Condition`.
- `Weaknesses` follows from the world's name. Nothing about it is saved. Every possibility gets a number of its own and the highest wins, so a new kind or metal leaves almost everything else as it was.
- A new kind of beast: a line in `beasts.txt`. A new part: a value in `Part`, a picture in `tools/make_hunt.py`, a price in `worth.txt`, a line on the guide's page. Other things can ask for parts with the item tag `dfworlds:beast_parts`.
- Game package `hunt`: `Quarries.of(entity)` tells what something is, `Wounds` does the damage and the reeling (`Wounds.isReeling` for tricks, `Wounds.struck` when a beast has struck), `HuntersBook` keeps what a player knows, `Carcasses` the bodies, `Baits`, `Tracks`, `Fittings`.
- With cheats: `/df hunt learn` fills the bestiary, `/df hunt gear` gives a knife, bait and a page, `/df hunt parts` gives every part.
