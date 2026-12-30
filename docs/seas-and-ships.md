# Seas and ships

Towns by the sea have a harbor. You can buy a ship there or build your own, walk about on her while she sails, carry freight, travel with traders, and fight pirates.

## Harbors

Towns, castles and fortresses get a large harbor with three piers, a warehouse, a crane, market stalls and a lighthouse. Hamlets, hillocks and mountain halls get a small one with a single pier. Goblins have harbors of black stone. Ruins have what is left of theirs. A road leads to the town.

A town has a harbor if there is deep water close by. In The Realms of Soul, about 50 places do, and all of them can be reached by sea. Land that you visited before the mod had harbors gets them too, except where somebody built something.

The **harbormaster** stands on the quay of every harbor where people live:

- **Sells ships.** Yours lies at the pier as soon as you pay.
- **Repairs** a damaged ship of yours at the piers.
- **Freight:** crates that have to go to another harbor. Put them in your hold or in your pockets, and the harbormaster over there pays you, more for long ways. You can have three jobs of this kind. Lose a crate, and you lose its share. With crates on you, you can neither use fast travel nor book a passage.
- **Passage:** for a few silver you wake up in another harbor, with your companions. Time passes meanwhile.
- **News:** which ships are expected.

| Ship | Price | Length | Hull | Good for |
| --- | --- | --- | --- | --- |
| Cutter | 25 gold | 15 blocks | 60 | Fast, two barrels, no ballista |
| Cog | 120 gold | 25 blocks | 160 | Eight barrels, a cabin, a ballista |
| Carrack | 400 gold | 39 blocks | 320 | A deep hold and four ballistas. Only large harbors sell her. |

## Sailing

Use any part of the ship to climb aboard. You walk, jump and climb on her as on land, also below deck, where it is dry. Any number of players can be on board.

- **Use the helm** to steer. W and S set the sails: back, anchor, oars, half, full. A and D are the rudder. Jump lets go of the helm, and then she stops.
- **Barrels, chests, doors and the crafting table** work as usual.
- **Ballistas** shoot where you look. They need ballista bolts, and a moment to wind up again.
- **Planks**, used on her, mend 8 points of the hull each.
- **A name tag** on the helm gives her another name.
- **Companions, pets and animals on a lead** come aboard when you do.
- Your ship is marked on your map, wherever you leave her.

Running aground at speed hurts the hull. When nothing is left of it, she sinks, and what was in the hold floats up.

### What a ship cannot do

- You can't sleep on board.
- You can't place or break blocks while she sails. Moor her first: sneak and use the helm twice, in open water, and she turns into real blocks.
- She can't go over land, through shallows, reefs or thick ice. Thin ice breaks.
- Text on signs is not shown, and beds, furnaces and redstone do nothing until she is moored.
- On deck, a double tap does not make you sprint (the sprint key does), and there are no critical hits.

## Building your own

Build any hull of up to 5,000 blocks that floats free, one block away from land and quays, with a deck above the water. Put a **ship's helm** on it, facing the bow, and use it. Wool makes the sails: more sail for less wood is faster. Mooring a bought ship and rebuilding her works too. Recipes for the helm, the ballista and its bolts are in the recipe book.

## Trading ships

Up to five ships at a time sail between the harbors around you, for towns that trade with each other. They have a captain and sailors, lie in port for a few minutes, and sail home. Use the captain to talk:

- **Trade**, as with [caravans](caravans.md).
- **Sail along** for free.
- **Guard them.** You are paid when they arrive, if you were there for at least half of the way. Pirates come more often than not.
- **Rob them.** They fight, unless they would lose. Everyone hears of it.

## Pirates

On the open sea, far from harbors, pirates may find you. Every minute there is a chance, larger with freight on board, and never twice within 7 minutes. They are the bandits and goblins of the world, from their nearest camp by the sea.

They sail up beside you, shoot with ballistas, throw grappling hooks and jump over. They want your freight, so they stop shooting before you sink. Run for a harbor, shoot, or fight on deck.

If you beat them, their coins are yours, and so is their ship: take her helm. The captain sometimes carries a **treasure map**. Sail to the red cross and dig.

## Settings

- **Pirates** on the [World settings](settings.md) page. None come on Peaceful.
- **Caravans** turns off trading ships as well.
- `/df ship cog` puts a ship on the water before you, with cheats on. `cutter` and `carrack` work too.

## Limits

- Peoples do not fight wars at sea, and nothing large lives in it yet.
- Ships far from every player stay where they are.
- Prices, pay and the number of pirates are first guesses, and have not been tried in long play.
- Several players on one ship have not been tried on a real server.

## How it works

- `core/.../ship` works without Minecraft: `HarborFinder` finds the place for a harbor, `SeaChart` the way over deep water, `Course` where a ship is on it, and `building/Shipyard` and `Waterfront` draw.
- `Ship` is one entity that carries a `Hull` of real block states. Everyone on board is a passenger with a place of their own on deck, and `DeckBody` moves them there. Mixins let players walk, aim and hit on deck.
- `Shipwright` turns blocks into a ship and back. `Harborside` builds harbors with the land, or later in old land.
- `SeaTrade` keeps voyages going, once a second. Within 118 blocks of a player, `Crew` gives one a real ship. `Raider` steers pirates. `SeaData` saves voyages, freight and treasure.
- `ShipGameTest` and `HarborGameTest` try it on a server, and `ShipClientTest`, `HarborClientTest`, `SeaClientTest` and `PirateClientTest` in a real client, with pictures.
