# Lasting injuries

A setting, off by default. Turn it on with `/gamerule dfworlds:injuries true`, or under the game rules when you create a world. While it is off, nothing on this page happens. Turning it off again heals everyone.

Hearts, weapons and armor keep working as in Minecraft. On top of that, a hard hit can leave a wound.

## Getting hurt

- Only a hit that costs 2 hearts or more, after armor, can wound. The chance is 12% at 2 hearts and rises to 60% at 6.
- Armor over the part that was hit halves the chance. For a fall, that means boots.
- Blades and arrows mostly cut. Maces, golems, ravagers, hoglins and wardens mostly break bones. A fall always breaks a leg. Fire, hunger, poison and magic leave no wounds.
- You get at most one wound in 10 seconds, and four in all.

| Where | Broken bone | Cut |
|---|---|---|
| Leg | Walk 30% slower, 40% at most with both | Walk 12% slower |
| Sword arm | Hit and dig 25% weaker | 10% weaker |
| Shield arm | Blocking a hit drops the shield for 1.5 seconds | For half a second |
| Head | Strike 20% slower | 8% slower |
| Body | 2 hearts less | 1 heart less |

A cut also bleeds for a minute: half a heart every 6 seconds, but never below 2 hearts, so bleeding alone does not kill.

## Getting better

| How | What it does |
|---|---|
| Wait | A cut heals in 20 minutes of play, a broken bone in an hour. |
| Sleep through a night | Takes 10 more minutes off, for you and the companions near you. |
| Treat it yourself | Stops the bleeding, halves the effect and at least halves the time left. Costs 1 wool, 2 string or 2 paper, and 2 sticks more for a broken bone. |
| Find a healer | Cuts close at once and bones mend within 5 minutes, for you and the companions near you. Costs 2 emeralds a wound, or nothing where you are respected. |

Treat wounds on the **Wounds** page of the journal (**J**), or with `/df treat`. Treating wounds trains the *Wound dresser* skill, which makes them heal up to twice as fast again.

Every living town with grown people in it has a healer: whoever learned the most about healing in Dwarf Fortress, or someone who does their best. While you are hurt, ask anyone in town who can treat a wound.

## Who can be wounded

Players and their companions. Ask a wounded companion to let you see to their wounds. Enemies, animals and other townspeople are not wounded, which keeps fights as they are in Minecraft.

Dying clears your wounds.

## How it works

- `core/.../injury` holds the rules and all the numbers: `Blow` decides whether a hit wounds, `Wound` and `Wounds` what that does. `core/.../story/Healers` picks a town's healer.
- `src/main/.../injury`: `Injuries` listens for damage and applies the effects as attribute modifiers, `Treatment` handles materials and healers. `Injuries.isOn(player)` and `Injuries.of(entity)` are for other code. A client knows only its own player's wounds.
- To try it out, `/df wound` gives you a random wound. It needs cheats.

The numbers are guesses that nobody has tested in long play.
