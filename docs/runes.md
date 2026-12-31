# Runes

Runes are a small language. It has the same words in every world, but every world writes them with other signs and has other habits. Players find old inscriptions, work out what the signs mean, and then write their own into weapons, armor and stones.

## The language

There are 24 signs, on three kinds of stave with eight signs each. Every stave carries words of one kind only. 20 signs mean something, four mean nothing and are never found.

| Kind | Words |
|---|---|
| Powers | fire, frost, storm, stone, wind, life, shadow, road |
| Moments | strike, wound, slaying, peril, stillness, landing |
| Prices | blood, hunger, rust, patience, memory, tribute |

The rules hold everywhere:

- A power works at the moment beside it. On one side it goes out to others, on the other side it comes to the bearer.
- A price can stand anywhere, and makes everything stronger.
- Two powers side by side share the work, burst while they are carved, or become one of nine great words.
- Without a price, the runes take the one that their first power likes, and give nothing for it.

What differs per world, by its name: which sign means what, what the signs are called, on which side a power goes outward, which powers hate each other, and what each takes if no price is named.

## Numbers

A power alone has all its force. Two that share the work have 65% each, three 50%. Two moments in one inscription: times 0.75. The prices multiply, up to 2.25.

| Moment | When | Force | Rests |
|---|---|---|---|
| Strike | The bearer hits somebody | 1 | 6 s |
| Wound | Somebody hurts the bearer | 1 | 8 s |
| Slaying | The bearer kills an enemy | 1.4 | 5 s |
| Peril | 30% of health or less is left | 2 | 90 s |
| Stillness | Crouched and unmoved for 2 s | 1.2 | 25 s |
| Landing | A fall of 3 blocks or more. It does no damage | 1.2 | 12 s |

| Price | What it takes | Force |
|---|---|---|
| Blood | 3 health, never the last | 1.5 |
| Patience | Rests three times as long | 1.5 |
| Memory | 15 experience points | 1.3 |
| Tribute | 5 copper | 1.3 |
| Hunger | 3 food | 1.25 |
| Rust | 10 uses of the thing | 1.25 |

Whoever can't pay everything pays nothing, and nothing happens. Each enchantment on the same thing raises the price by 25%.

Lapis is the plain filling. Gold halves the price. Beast ichor makes runes 35% stronger. The skill **Rune carver** adds up to 50%, and gives room for three runes from level 2 and four from level 6.

At most three inscriptions work for a body at once, plus the nearest carved runestone within 12 blocks, which has 75% of its force. Creatures only use what is in their hand, and pay nothing. Beasts with 100 health or more can't be moved, and shake effects off in half the time.

## How players learn it

- **Old stones** stand near each place of the world's history, and in the wild, where about 45% of the squares of 320 blocks have one. They appear while players are too far away to see it, also in old saves. Beside the runes stand plain words, in no order, and usually with one missing.
- **Altars** show runes after a prayer that is heard. **Gates** with levers have runes on their bars, and open for whoever reads them aloud. **Rubbings** lie in ruins and hidden caches, and are sold in trading halls.
- The notes work out what follows from all of that. In 80 worlds it took 22 inscriptions on average to be certain of everything without guessing, and 37 at most.
- Players can pencil in what they think and read an inscription aloud. If all of it is right, it is certain. If not, it costs 3 health and 20 seconds of silence.
- Whoever watches runes at work knows all that they say, and sees the direction. A burst shows which powers hate each other.
- **Rune carvers** live in every town but those of goblins. Lessons cost 5 silver, the direction 8, reading a thing 4 for each unknown rune, a rubbing 6.

Leaders carry a named weapon with runes one time in four, and so do rare finds.

## For developers

- Core package `rune`: `Sense` (the words), `Script` (what differs per world, by its name), `Reading` (what an inscription does), `Great`, `Cipher` (what a player knows and what follows from it), `Inscriptions` (what people of old wrote), `Inlay`.
- **Never change the order of the dice in `Script`**, or every world gets another script. `RuneTest` pins one.
- Game package `rune`: `Bearers` listens for the moments and takes the price, `Workings` does what runes do, `Runestones` puts up old stones, `Runebook` keeps what a player knows, `Workbench` carves, `Carving` is the component `dfworlds:runes` on items.
- `Runes.inscribe(level, stack, random)` gives a weapon or a piece of armor runes that work. `RubbingItem.create(level, random)` makes a rubbing.
- A new power needs a value in `Sense`, its effects in `Workings`, its words in `Reading`, and lines in the guide. It changes the script of every world, so it can only come with new worlds.
- Pictures, names and recipes come from `tools/make_runes.py`.
- With cheats: `/df rune learn` makes everything certain, `/df rune gear` gives a chisel, lapis, stones, rubbings and two things with runes, `/df rune stone` tells where the nearest old stone is.
