# Scars of history

Battles, beasts and murders of the exported history leave traces in the land and in what people say. Nothing here is made up: every place, number and name comes from the export, or from the history that goes on after it.

## What there is to find

| Place | Where | What lies there |
| --- | --- | --- |
| Siege | Outside the town that was attacked, on the side the enemy came from | All battles fought over that town, with the bloodiest in the middle |
| Field battle | On its tile of the world map | The same, without the defenders' line |
| Trail of a beast | Outside a town that a great beast destroyed, or where one was slain | Its footprints, felled trees, whoever it killed, and its skeleton if it died there |

On a battlefield:

- The victors put up a monument the way their people build, and buried their dead in rows. Every named grave belongs to someone who died in that battle.
- The losers could not come back for their dead, who still lie where they fell.
- Those without a name in the export share burial mounds, which grow with their number.
- Bodies that the victors impaled, hung up or threw on a heap are still there. Only exports with DFHack's extra file say so.
- Stakes and ditches, carts, cold campfires, standards and burned stone throwers mark the lines.

After 30 years stones have moss and stakes have fallen over. A place has no room for everyone: at most 30 graves and 22 unburied, and first those whose family is still alive.

## What a player can do

- Use anything there with an empty hand to read who lies there, who killed them, and which relative is alive and where.
- Ask people "What have you lived through?" on the page about themselves. Veterans tell of their battles. Families tell of those who fell, or were murdered or killed by a beast. The place goes on the map.
- Promise a relative to look for someone who was never buried. The journal and the compass lead there. A shovel frees the bones and leaves a cairn. Whoever is related to the dead thanks the player, and history records it.
- Bones without any living family are laid to rest on the spot.

## New battles and old saves

Battles and beasts after the export leave the same marks, once no player is within 48 blocks. A town gets at most two more fields. Where a player saw two armies meet, the field lies there.

In land that was explored before this was added, everything appears the first time a player comes near, but only on natural ground. If something else stands in the way, that piece is left out.

## How it works

- `core` package `scar`: `Battles` reads the export and the later events, `Scars` looks for a dry and gentle spot, `ScarPlan` decides what lies where, `Remembrance` has the words. The drawings are in `building/Memorial`.
- `Battleground` turns a plan into blocks. `TownPlacer` writes them into new land, and `Bygones` into old land. `Bygones` also handles reading, digging, talk and promises, and `ScarData` saves them.
- A scar has to come out the same each time it is worked out, because only its id is saved. So nothing in `ScarPlan` may depend on what happened after the scar's own year.
- `ScarTest` checks the plans against The Realms of Soul, `ScarGameTest` checks new and old land on a real server, and `ScarClientTest` takes pictures.
