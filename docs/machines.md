# Dwarven machines

Water wheels and windmills give power, axles and gear boxes carry it, and pumps and millstones use it. Mechanisms link a lever to a drawbridge on the other side of the mountain. Traps guard the way in, and minecarts haul by themselves.

Everything is made at a crafting table, and the recipe book shows how. Get stone and iron for the first **mechanisms**, and the rest follows. The guide book has a chapter **Machines** with the short form of this page. The machines work in every world, also without an export.

They go together with redstone. Whatever gives a signal can work a machine, and the plate and the alarm give ordinary signals to doors, lamps and pistons.

## Mechanisms

Four are made from 4 cobblestone (or the like) and an iron ingot.

1. Hold mechanisms and click a lever, button, pressure plate, target, or anything else that gives a signal.
2. Click what it should work. That uses up one mechanism. Click more things to link them too.

The other end acts as if a redstone signal had reached it, at most 128 blocks away, through rock and without any wire. That works for the machines here and for doors, trapdoors, fence gates, pistons, dispensers, droppers, lamps, copper bulbs, note blocks, bells, powered and activator rails, hoppers, crafters and TNT.

While you hold a mechanism you see all links around you. Click both ends again to take a link off, or sneak and click one end to take off all of its links. You get the mechanisms back, also when either end is broken.

## Power

| | Power | Needs |
| --- | --- | --- |
| Water wheel | gives 90 | 3 by 3 blocks of room, and a river or flowing water that touches it. Still water does nothing. |
| Windmill | gives 20, or 40 from 32 blocks above the sea and in rain | 7 by 7 blocks of room in front, and open sky |
| Axle | takes 1 | Runs straight |
| Gear box | takes 5 | Joins on all six sides |
| Screw pump | takes 10 | Joins on every side but the front and below |
| Millstone | takes 10 | Joins on all sides |

It is all or nothing, as in Dwarf Fortress: if the parts that hang together need more than they get, everything stands still. Click any part with an empty hand to see how much is in use, or why it does not turn. A **signal** takes a gear box out of the line, so one lever can switch off everything behind it.

## Water and lava

A **screw pump** lets a screw down until it meets water or lava, at most 16 blocks deep. Sneak and click it with an empty hand to choose what it does. A signal stops it.

- **Stream:** it pours out in front for as long as the pump runs. Good for a moat, or for lava at the gate.
- **Fill:** it fills the basin in front with still water, up to the height of the pump, at most 4,096 blocks. It does nothing if the basin has a hole.
- **Drain:** it empties what is below, layer by layer. It leaves whatever is larger than 4,096 blocks, such as the sea.

Water never runs out, as with a bucket. Lava is moved block by block, and a lake of it can be used up.

A **millstone** grinds what you or a hopper put in, one every 2.5 seconds. Take the result out with an empty hand, or with a hopper below.

| In | Out |
| --- | --- |
| Cobblestone | Gravel, and gravel gives sand |
| Sandstone | 4 sand |
| Bone, bone block | 5 or 12 bone meal |
| Blaze rod | 3 blaze powder |
| Sugar cane | 2 sugar |
| Flowers, cactus and other things to dye with | More dye than by hand |

## Gates and bridges

- **Floodgate:** put it above an opening. It lets down an iron grille until it meets the floor, at most 8 blocks. Water, lava, arrows and enemies stay out. A signal pulls it up.
- **Drawbridge:** put it at the edge of a moat. It lies down away from you until it meets the other side, at most 8 blocks. A signal pulls it up, and then it stands as a wall in front of the way in. Enemies on it are thrown off.

Those that stand side by side move as one, up to 32, and one lever is enough. Both strike enemies that they come down on.

## Traps

Traps, spikes, gates and bridges hurt **only those who would attack you or your settlers**. Settlers, traders, tame animals and passers-by walk over them unharmed, and so do you and other players.

- **Stone-fall trap:** holds 5 stones and drops one at a time. It also dazes. Hoppers can load it.
- **Weapon trap:** holds 5 weapons and strikes with all of them at once, with the damage of their metal and [quality](metals-and-smithing.md). They wear out. One kill in six jams it until someone clicks it.
- **Floor spikes:** a signal pushes them up. That is when they stab, so a signal that comes and goes is best. While they are up, enemies on them are slow.
- **Dwarven pressure plate:** click it to choose if it feels enemies, anyone, water or lava. With water, it can switch off a pump when a basin is full.
- **Siege alarm:** gives a signal, and rings, while [an army or a beast attacks](fortress.md#sieges) the place where it stands. Link it to your drawbridge, and the bridge goes up by itself.

What your traps kill counts as killed by you.

## Hauling

A **hauling stop** is a rail. Put it at both ends of a track, with chests beside them, and put a minecart with a chest on it.

- Click a stop with an empty hand to choose if it loads or unloads. The arrow on it shows which.
- Click it with a thing in your hand to move only that. Sneak and click with an empty hand to move everything again.

The cart is loaded from any chest, barrel or other container that touches the stop. It leaves when it is full, or when nothing more has come for 3 seconds. Then it goes on to the next stop by itself, uphill too and without powered rails. Where the track ends, it turns back. A signal holds it at the stop. Carts with a hopper work as well.

Like everything else in Minecraft, carts stand still in land that nobody is near.

## The mechanic

Give a settler of [your fortress](fortress.md#settlers) the job **mechanic**. They free jammed traps, load stone-fall traps with cobblestone from the stores, and otherwise make mechanisms from cobblestone and iron until there are 32.

## What there is not

No setting turns this off, because nothing happens unless you build it. Towns and raiders do not use machines. Settlers do not pull levers.

For those who work on the mod: pictures, models, recipes and names come from `tools/make_machines.py`. The rules are in the core package `machine`, and the blocks in the package `machine` of the mod.
