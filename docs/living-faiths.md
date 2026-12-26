# Living faiths

What people believe changes, and it changes history. Prophets win over towns, towns take their temple away from one god and give it to another, rulers convert or drive believers out, and some wars are about nothing else.

It all begins with what your export says: its gods, its religions and temples, and who worships whom. Everything after that is made by the simulation of [the living world](living-world.md).

## Faiths

Each faith worships one god, and goes one of five ways. The way decides what it asks of people, and what it does to others.

| The way of | It asks | What that leads to |
|---|---|---|
| **The sword** | Fight for the god, and take back what is holy | Twice as many holy wars, and little patience with others |
| **Shared bread** | Feed whoever is hungry | Its towns send food to hungry neighbors, who then listen. Hardly any wars. |
| **The open road** | Carry the word to those who have not heard it | It spreads fastest |
| **The old hearth** | Keep what your parents kept | It spreads slowly, but prophets have a hard time where it has the temple |
| **The veil** | Speak of it to nobody who has not sworn | Gods of death and night, and those who hide |

A faith of the export goes the way that fits its god. A prophet can hear something else.

In each town, a share of the people follows each faith. The largest one gets the temple once it has 45 of 100 people and is clearly ahead. An empty temple goes sooner.

## What happens

- **Prophets rise,** most often in towns that have been attacked or go hungry. Where one faith holds many towns, somebody can break away from it. A prophet goes from town to town, and wins more people where times are bad. Some settle, and that town becomes holy. Others are killed, or give up.
- **Neighbors talk,** and faiths creep from town to town.
- **Rulers convert** when most of their people believe something else. That makes it the faith of the realm.
- **Rulers drive believers out.** Most of those who are left hide what they believe, and those who flee carry it to other towns.
- **Holy wars** begin because a prophet was killed, believers were driven out or a holy town was taken, and sometimes out of zeal alone. Others of the same faith can join. Whoever conquers a town brings their faith along.
- **Cults** begin where people live close to a beast. They feed it in secret, now and then with a neighbor, and it leaves the town alone. In time they are found out, or become so many that nobody can stop them.
- **Faiths die** when nobody is left who follows them.

All of it is told in rumors and news, and stands in the [legends](legends.md). Those have the faith and the god of each town, and the towns of each faith.

## What you see

- A prophet **preaches on the square** in the morning and in the late afternoon. People stop to listen, and a banner of the faith stands there. The screen tells you when there is one.
- Where the temple changed hands, a **banner** hangs beside the altar, and the altar belongs to the new god. Those are the only things that change: buildings stay as they are.
- A cult **meets at night** around a blue fire, outside its town. You see it only if you go and look. People who live there may mention the light.

## What you can do

- **Follow a faith.** Ask people who they pray to, or listen to a prophet, and say that you want to follow. You get its banner.
- **Win people over.** Ask someone who they pray to, and tell them about yours. Persuasion, friendship and bad times help. The same person listens again after three days.
- **Do what the faith asks.** Its god notices, and thinks better of you. For the sword that is fighting in battles, for bread helping hungry towns, for the road guarding caravans and winning people over, for the hearth defending and reclaiming towns.
- **Found a faith of your own.** A god that has chosen you, at 60 favor (see [Gods and shrines](shrines.md)), lets you found one in its name. You pick its way.
- **Argue with a prophet** on the square. If you win, some of the listeners walk away. If not, they laugh at you.
- **Ask a ruler for mercy.** One who trusts you may promise to leave the faithful alone for three years.
- **Decide about a cult.** Once you have seen the fire, you can talk to its people about it, take money for your silence, join them, or tell the town. A cult that is found out loses its leader, but its beast may come for what it was promised. Those who join are left alone by that beast.

The journal has it all: open the page **You** and press **Faith** for your faith, the prophets you have heard of, holy wars, and the faiths you know. **Faiths on the map** colors the towns you know by their temple. Click the switch in the corner of the map to go back to realms.

A ruler who is a player decides about faith and war alone: no holy war is begun in your name.

## Settings

Under [World settings](settings.md):

- **Living faiths** can be switched off. Everybody then keeps the faith they have.
- **Cults** have a strength, like other dangers. Off means that none begin.

Towns that you play in are treated gently. A prophet is not killed there, and a cult is only found out by you.

## Trying it out

With cheats on:

| Command | What it does |
|---|---|
| `/df faith` | Shows the page. Needs no cheats. |
| `/df faith prophet` | Someone in this town, or close to it, hears a god |
| `/df faith sermon` | The prophet of this town comes to the square now |
| `/df faith cult` | A cult begins here or close by, if a beast lives near enough |
| `/df faith rite` | It meets now. The chat tells you where. |
| `/df faith war` | Two peoples go to war over a faith |

## How it works

- `core/.../faith/Creed` is a faith, `Tenet` its way, and `Following` what the people of a town believe. Creeds below zero are the old worship of a god that the export has no religion for.
- `core/.../living/Beliefs` keeps the state, which comes from the export and the events alone. `Preachers` makes those events once a season, and does what players ask for through `Calling`. `Faiths` is what the rest of the mod may read.
- A person's own faith is not saved. It follows from the shares of their town, so that few people change their mind when the shares move a little.
- Secret cults are never in the world's groups, and nothing outside `Faiths` can see them. `FaithsTest` checks that nobody gives one away.
- On the server, `story/Creeds` has the conversations, the page and the news, and `story/Rites` the sermons and the meetings at night. People on the square are the residents themselves. The banners and the fire are displays, so no block changes.

The five ways, the cults that feed beasts, and all numbers are made up. Prophets, religions that split, and persecution are part of Dwarf Fortress's own world generation.
