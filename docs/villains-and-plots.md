# Villains and plots

Somebody in your world wants something they cannot ask for: a throne, revenge, a treasure, or a town for the enemy. They never get their own hands dirty. You follow the trail from town to town until you stand in front of them.

## Finding a villain

1. **There is a crime.** A treasury is robbed, stores burn down, somebody is found murdered or disappears. If it happens near you, word reaches you, with the way there. People also tell you about crimes when you ask for rumors.
2. **Ask around there.** Everyone with a name can be asked what they know. Those who saw something tell you one thing about whoever did it: their work, their god, what they like, someone close to them, or the first letter of their name. Those who saw nothing send you to somebody who did.
3. **Find the one it fits.** Talk to the people in town about their lives. The clues that a town holds always fit exactly one of them. The journal's page **The trail** keeps the clues, says how many people you have asked, and marks the way on your compass.
4. **Tell them to their face.** You need at least two clues, or nobody listens. If you are right, they talk: who paid them, in which town, and one thing about that person. Let them go, and they are grateful. Hand them to the guards, and the town is.
5. **Do it again** in the next town. Whoever did it was paid by a go-between, and the go-between takes orders from the villain. By then you also learn what it is all about.
6. **Stand in front of the villain.** They offer you 32 emeralds to look away. Take it, and the plot goes on without you. Refuse, and they fight, with two cutthroats at their side.

A wrong accusation costs 5 standing and 25 friendship, and nobody listens to you again until the next day. After three, everyone knows whom you are looking for, and the trail ends.

Once the first one has talked, the villain knows about you. Hired killers come for you from time to time when you are outside. They carry a clue.

If someone you are looking for dies, the trail goes on with what they had on them. If a witness dies, a neighbor knows what they saw. Only time ends a trail: after six seasons without a step forward it goes cold.

Stopping a villain earns 24 emeralds, 250 experience, 20 standing with their town, and the friendship of the families they hurt. Whoever they held captive goes home.

## What they are after

The villain is a real person of your world with a reason from its history.

| Plan | Who | In the end |
|---|---|---|
| Take the throne | Children of former rulers, veterans nobody thanked | The ruler is murdered and they take the office |
| Revenge | People whose family was killed, and those with an old grudge | Their enemy is murdered |
| A treasure | Whoever made it, or their children, and thieves | The artifact is stolen |
| Open the gates | People in a conquered town, or in a town at war | The town goes to the enemy, and they govern it |

If Dwarf Fortress recorded a plot for somebody and the export has it, that one comes first.

## Whether you look or not

Villains are part of the [living world](living-world.md). In a world with eight towns or fewer there is one at a time, and up to three in a larger one. They win over people within 12 world tiles, by money, fear, family or an old grudge. Each season, one of these can commit a crime. After four crimes, the villain reaches for the goal.

Some get what they want. Others make a mistake, and are found out and executed without you. What happened is in the news either way.

Not in danger are the towns and people you follow a trail to, anyone you travel with or owe something, and people in a town while you are in it. There, only coffers and barns are.

## Settings

| Setting or command | What it does |
|---|---|
| `/gamerule dfworlds:villains true` | Whether anyone schemes. Off also ends the trail you are on. |
| `/gamerule dfworlds:villain_strength usual` | `low`, `usual` or `high`: how often they act, and how many killers come |
| `/df plot` | Has a villain strike near you at once. Needs cheats. |

The first crime near you comes after 40 minutes of play near towns, and the next ones 80 to 150 minutes apart. Villains need history to go on, so they stop with `season_minutes 0`.

## How it differs from a vampire hunt

- A vampire hunt is over in one town, and the liar gives themselves away. Here nobody lies about others, and you work out whom the clues fit.
- Nobody dies because you are slow.
- There are three people to find, and you decide what happens to each.

## How it differs from Dwarf Fortress

- There, networks can grow for centuries and over many layers. Here there are always three: villain, go-between, and one or two who do the work.
- There, you interrogate people in your justice screen or meet agents in adventure mode. Here, people tell you what they know if you ask.
- Villains there also corrupt your own fortress. Here they leave places that you own alone.

## How it works

Code without Minecraft classes is in `core/.../plot` and `core/.../living`, and the game side is in `src/main/java/.../story`.

1. `Schemers` runs the plots, one season at a time, as part of `Chronicler`. A plot is made of ordinary events of the history: hidden ones for who works for whom, and the usual ones for the crimes, with two extra fields that say who was behind them. `Present` puts the plots together again from these.
2. `Intrigue` reads the plots that the export recorded.
3. `Trail` picks the clues for one town. It checks that together they fit one person only, and that the person who did it is not among the witnesses.
4. `Plots` is what a player sees and does, and `PlotCase` is its saved state, in `PlotData`.
5. `InquiryPage` draws the journal's page. It is only sent what the player has heard.
