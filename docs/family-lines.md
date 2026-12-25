# Family lines

Children grow up, learn a trade, inherit offices, and carry on their parents' quarrels. You meet it in people: the smith's daughter runs the smithy now, and the child of a ruler you killed has not forgotten.

## What a player sees

- **Children grow up.** At 18 they take up work, and their body grows with them. Many follow a parent. If that parent is dead, they always do.
- **Trades are handed on.** When someone with a trade dies, a grown child may go on with it, and knows the craft as well as they did. The old hand over their work and rest.
- **Offices are inherited.** The eldest child comes first, then grandchildren, then brothers and sisters. If a ruler's child is too young, somebody else rules until they are grown.
- **Quarrels are inherited too.** Some children take up a parent's grudge. If the enemy is dead, the enemy's eldest child has to answer for it. This is how a feud outlives those who began it.
- **They have heard of you.** Someone you never met starts with part of what their parents think of you, and says so. If you killed their mother or father, they hate you, and they tell you how old they were.
- **People tell how they got there.** Ask "Tell me about yourself", then who is close to them: whose work they do, whose office they hold, or for whom they keep it.
- **The family tree.** After that, click **Family** on the page Relationships in the journal (**J**).
- **News of people you know.** When friends, enemies or their children come of age, marry, take over or have a falling out, you hear of it in yellow in the chat, at most twice a season.

Children have no part in fights. Nobody attacks them, nothing hurts them, they do not travel with you, and no promise is about them. The children of goblins and bandits stay out of sight until they are grown.

## How fast it goes

Ages are real. A year is four seasons, and a season is an hour of play, so someone born today is grown up after 72 hours of play. You do not have to wait for that, because an export has children of every age, and some come of age every year. In a world with 1,300 children, that was about 75 a year, or one every few minutes of play somewhere in the world.

To see generations pass, make time go faster on the journal's [World settings](settings.md) page, or type `/df pass 40` for ten years at once (needs cheats).

## Numbers

| What | How often |
|---|---|
| Births | 12% per season in a town that has room and a couple who can have a child. At least 2 years apart, 6 at most |
| Following a living parent's trade | 60% |
| Handing on work in old age | 8% per season, from 45, or 80 for dwarves. Elves and goblins never grow old |
| Leaving a trade of their own for a parent's | 30% |
| Taking up a parent's quarrel | 25% on coming of age, 50% when the parent dies. Nobody carries on more than two |
| Hearing about you at home | 40% of the opinion of the parent who feels most strongly |
| You killed a parent | -80 |
| You killed a grandparent, brother or sister | -40 |

An inherited quarrel makes a murder no likelier than any other grudge does.

## For developers

- Core `living/Families` decides births, coming of age, legacies and feuds, once a season. `Chronicler.successions` fills offices.
- Events: `came of age`, `trade passed on`, `grudge inherited` and `heir born`. An `add hf entity link` can name whose heir someone is, or for which child they rule.
- `society/Kin` finds relatives. `society/Lineage` holds what they say, what they think of a player at first, and the family tree.
- `Society.regardOf` works out what a stranger has heard at home. It is only saved once the two have dealt with each other.
- `Inhabitants.grow` makes a body as old as its figure, and gives it the same trade. `creature/Childhood` keeps children out of fights.
- Saves from before keep everything that happened. Only what happens from now on follows these rules.

## Limits

- Players cannot marry or have children.
- An export does not name every parent, so some people stand alone.
- Of everyone in a town, up to 24 people have a body. The rest are still part of its history.
