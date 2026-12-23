# The lives of townspeople

People with a name have a life of their own: family and friends, things on their mind, and an opinion of you. The export decides whatever it can. This page tells what a player sees, and how other parts of the mod can use it.

## Getting to know someone

Ask anyone "Tell me about yourself." They say how they are and why. From there you can ask who is close to them, what they want most and what they like.

- **Something on their mind.** A person who lost someone, made an artifact, or saw their town conquered brings it up without being asked, about every other day.
- **Family, friends and rivals** come from the export: spouses, parents, children, childhood friends, grudges. It names few ties inside one town, so neighbors who are nothing to each other there have a small chance to be friends or rivals, always the same ones.
- **Moods** run from miserable to elated. They follow from what is on a person's mind and what they have gone without.

## What they think of you

Each person has their own opinion of you, apart from your standing with their people. The **Relationships** page of the journal (**J**) lists everyone you have talked with or hurt, with a bar for how much they like you. Click someone to see their mood, what they remember you for, and what they have told you about themselves.

| What you do | Friendship |
|---|---|
| Talk, once a day | +2 |
| Give a gift, once a day | +4, or +12 for what they like most |
| Take them along as a companion | +10 |
| Keep a promise to them | +30 |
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

## What is made up

The export does not tell what people like, or most friendships inside a town. Needs belong to townspeople only. Players have none beyond Minecraft's own.
