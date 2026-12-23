# Fast travel

In a world made from an export, you can cross the land from the journal's world map.

1. Press **J**, open **World map**, and click a place or one of your own markers.
2. Press **Travel here**. You see the way, how long it takes, when you arrive, how dangerous it is and who comes along.
3. Press **Set out**.

## Where you can go

- **The first visit is on foot.** You can travel to places you have been to, and to markers on land you have already seen. Hearing about a place is not enough.
- In a friendly town, you arrive in the middle, or in front of the gate if the people live underground. Lairs, camps and hostile towns are dangerous, so you stop about 40 blocks outside. You stop just outside ruins too.
- Water is only crossed if you carry a boat, except for short fords.
- You can't leave while you are underground, in the air, in a boat or minecart, or while enemies are after you. If you are hurt before you are gone, you stay.

## What it costs

- **Time.** A journey takes as long as the walk would. Roads are quicker, and mountains, swamps and forests are slower. On a horse or another mount you are 1.6 times as fast. The sun moves on, and so does [history](living-world.md). When several people play together, the clock stays as it is, because it belongs to everyone.
- **Food.** You get as hungry as on a walk, but never so hungry that you can't run.
- **Danger.** Something may ambush you: wild animals, bandits near their camps, patrols of peoples who hate you, and the dead in evil lands. Longer ways are more dangerous, roads are safer, and the Ambusher skill helps you to stay unseen. After an ambush you are out in the wild. Once you are safe, open the map to travel on.

There are no ambushes in creative mode or on peaceful difficulty.

## Who comes along

Companions who follow you, within 48 blocks. Pets that don't sit, within 24 blocks. Animals on your lead, and whatever you ride. Everyone else stays where they are.

## Settings

| Game rule | Normally | What it does |
| --- | --- | --- |
| `/gamerule dfworlds:fast_travel` | true | Whether there is fast travel at all |
| `/gamerule dfworlds:travel_unseen` | false | Whether you can travel to places you have only heard of, and to land you have not seen |
| `/gamerule dfworlds:ambushes` | true | Whether anything can stop you on the way |

## How it works

- `core/.../travel` holds the rules: `Pathfinder` finds the way from tile to tile of the Dwarf Fortress map, `Danger` works out what may happen on each stretch, and `Hours` puts time into words.
- `src/main/.../travel` is the server's side. `Plan` decides whether a journey is possible and what it is like. It is worked out again when the player sets out. `Journeys` loads the land at the other end while the player still stands at the start, then moves everyone in `Company`. `Ambush` picks where a journey is stopped and who is waiting there.
- A journey moves history on by at most one more season, so a long trip never makes the game stand still.
- `TravelScreen` shows the map while the land loads.
