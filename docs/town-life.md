# The lives of townspeople

People with a name have a life of their own: family and friends, things on their mind, and an opinion of you. The export decides whatever it can. This page tells what a player sees, and how other parts of the mod can use it.

## Getting to know someone

Ask anyone "Tell me about yourself." They say how they are and why. From there you can ask who is close to them, what they want most and what they like.

- **Something on their mind.** A person who lost someone, made an artifact, or saw their town conquered brings it up without being asked, about every other day.
- **Family, friends and rivals** come from the export: spouses, parents, children, childhood friends, grudges. It names few ties inside one town, so neighbors who are nothing to each other there have a small chance to be friends or rivals, always the same ones.
- **Moods** run from miserable to elated. They follow from what is on a person's mind and what they have gone without.

## A day in town

While you are in a town, its people go where their needs take them.

- **Mornings** belong to prayer, if the town has a temple, and to work at home. In the afternoon people look for friends and family. In the evening they fill the tavern, until bedtime or later.
- **People who meet talk.** Green sparkles mean neighbors, hearts mean family or friends, and storm clouds mean a quarrel. Chats slowly turn neighbors into friends, and quarrels make a grudge worse. The same two count once a day.
- **In between** nobody stands around for nothing. They work at their bench, stand in circles on the square, sweep their doorstep, tend the gardens, look at the sights, shop, or stay at home. Shopkeepers stay with their shop. When it rains, they go indoors. At night they sleep, or stay in a house if they have no bed.
- **They take notice of you** within 4 blocks, about every five minutes: a greeting in the way of their people, a nod, a cold look, or a few steps away from you. It depends on their character, their mood, and what they and their people think of you.
- **You overhear** some of it within 10 blocks, in gray in the chat. Friends tell each other what is on their mind. `/gamerule dfworlds:overhear false` turns this off.
- **You can end a quarrel.** Ask someone who is close to them, and if that includes a rival in the same town, you can ask them to make peace. Both have to be at least Friendly with you. Both like you better for it (+15).
- **People marry** as history goes on, and their children grow up and take over from them. See [Family lines](family-lines.md).

On a slope, every door has a few steps up or down to it, so that people and players get in. Towns from before this get them on your next visit after a season has passed.

Nobody runs errands in a conversation or when they are in danger.

## Character

Everyone is brave or timid, friendly or gruff, cheerful or solemn, restless or easygoing, curious or quiet, each from 0 to 100. `Nature` in core works it out from who they are, their people and their trade, so nothing is saved, and people in old saves have one too. The conversation screen shows the clearest one or two. They decide how someone talks, how fast they walk, what they like to do, and how they meet danger.

## Danger

People do not panic like Minecraft's villagers, who fear every mob with the body of a pillager. `Dread` tells who is a threat: whoever their people are at war with, monsters, and whoever is after them. `Alarm` then lets them stop and look, and `Fright` decides:

| Who | What they do |
|---|---|
| The brave, against one or two enemies of their size | Stand their ground and strike within reach, until they have lost half their health |
| Those of middling courage, if a guard is within 40 blocks | Run there, and bring the guard |
| Children with a parent within 32 blocks | Run to them |
| Everyone else | Goes into the nearest house, their own if it is not far |

They calm down 10 seconds after the last of them has seen danger. A fall or a burn frightens nobody. Whoever sees you strike or kill someone is afraid of you.

## Towns after a war

- **A plundered town** has broken windows and doors, scorched walls and holes in the roofs of about half its buildings, with broken goods in the streets. It takes about two years of history to repair. A town that was just conquered looks the same.
- **A conquered town** flies the banners of whoever took it, for as long as they hold it: on poles around the square, and beside the doors of the big buildings and a third of the homes. Goblin banners are black. Other peoples each have their own color.
- In mountain halls, only the gate is damaged, and the banners hang there and in the great hall.

As with other damage, a building that you changed is left alone, and `dfworlds:change_seen_towns` turns changes to towns you have seen off.

## What they think of you

Each person has their own opinion of you, apart from your standing with their people. The **Relationships** page of the journal (**J**) lists everyone you have talked with or hurt, with a bar for how much they like you. Click someone to see their mood, what they remember you for, and what they have told you about themselves. Once they told you who is close to them, **Family** shows their family tree.

Someone you never met may have heard of you at home. See [Family lines](family-lines.md).

| What you do | Friendship |
|---|---|
| Talk, once a day | +2 |
| Give a gift, once a day | +4, or +12 for what they like most. [Dishes](cooking.md#tastes) count by their taste |
| Take them along as a companion | +10 |
| Keep a promise to them | +30 |
| Bring one of the materials they need in a strange mood | +5 |
| Bring the last of them | +40 more, which makes even a stranger your friend |
| Keep a promise to someone else in their town, if they pass on the thanks | +8 |
| Kill whoever killed one of their family | +35 |
| Strike them | -20 |
| Kill their friend | -60 |
| Kill one of their family | -100 |

To give a gift, hold it in your main hand and ask them about themselves. Most food, flowers for elves, metal, gems and books are welcome.

| Rank | From | What changes |
|---|---|---|
| Close friend | 75 | A warm greeting |
| Friend | 40 | They will travel with you, even if their people hardly know you |
| Friendly | 15 | |
| Acquaintance | -9 | |
| Dislikes you | -49 | A cold greeting |
| Hates you | below -49 | They no longer talk with you, but still take a gift |

## For other parts of the mod

`Society` is the way in. Everything goes by the id of the historical figure.

| To | Call |
|---|---|
| Ask how someone feels | `moodOf`, `thoughtsOf` |
| Make them feel something for some days | `feel(level, figure, key, words, strength, days)`. A new feeling replaces an old one with the same key. |
| Ask who matters to them | `tiesOf`, `bond` |
| Bring two people closer, or apart | `changeBond` |
| Ask what they have gone without, or give it to them | `needsOf`, `needOf`, `satisfy` |
| Ask or change what they think of a player | `friendship`, `befriend(player, figure, delta, memory)` |

- `core/.../society` holds the rules and has no Minecraft code. `Ties` reads the export and fills its gaps. `Fortunes` turns the last two years of history into feelings, so events that the living world brings are felt too.
- `SocietyData` saves only what differs from that: feelings from play, changed bonds, needs, and what people think of each player.
- Ties and fortunes are worked out for one person when first asked for, and again when history moves on. Never do it for the whole world at once.

- `Routines` sends people on errands and lets them talk. Give a mob the tag `dfworlds.busy` to keep it out of this. `Errand` in the core decides who needs what at which time of day.
- `SiteFate.lookOf` and `SiteFate.conquerorOf` say what a town should look like. `Builder` wears down the buildings, and `Spoils` puts up banners and litter.

## What is made up

The export does not tell what people like, or most friendships inside a town. Needs belong to townspeople only. Players have none beyond Minecraft's own.
