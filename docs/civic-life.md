# Nobles, justice and taverns

What the rulers of your world's towns want, what happens when you break their laws, and where to spend the evening. Everything happens in conversation, by right-clicking people.

## What rulers demand

In about three weeks out of four, each ruler wants something brought to them. A week is seven Minecraft days. You hear of it when you enter the town, and the journal lists it under the places you know.

| | Asks for | If nobody brings it |
|---|---|---|
| **Luxury** | Something for the ruler alone, such as lanterns, a clock or a cake | Nothing |
| **Mandate** | Something for the town. Dwarves want tools and stone, elves bows and honeycomb, humans bread and wool | Someone in the town is blamed for it |

- Ask the ruler **"What do you demand?"**, and hand the things over when you have them. They pay 4 to 9 silver, and their people think better of you.
- You don't have to promise anything. If you do, the promise is in your journal, and breaking it costs you some of their trust.
- For three days after a mandate was not met, you can ask the ruler what will become of the person who got the blame. You can pay for them to go free, or plead for them once.

If a ruler has several things to discuss with you, choose **"I am here on town matters."**

## Crime and trial

If someone sees you steal, attack or kill townspeople, or break an altar, you are charged. Defending yourself against someone who struck first is no crime. The journal lists your charges. How far thieves are seen, and what a town does when things go missing, is told in [Guilds](guilds.md).

A ruler hears your case, or the most important person in a town without one. Anyone in the town can tell you who that is. If their people already count you as an enemy, you can turn yourself in to any of the town's named people.

- **"I did it."** You get the normal sentence.
- **"It was not me."** You may be believed, more likely if you are persuasive and well liked, and less likely the more you have done. If not, the sentence is half as bad again.

Then you choose how to pay for it:

| | |
|---|---|
| **A fine** | 3 silver for each point the crime weighs, 48 at most. Not for murder. |
| **The cells** | One to three days, which go by at once. History moves on as well. Only when you are alone in the game, because the clock belongs to everyone. |
| **The hammer** | Up to eight blows. It hurts and leaves you slow and weak for a while, but never kills. |

Whichever you choose, the charges are gone, half of the lost trust comes back, and the town's guards leave you alone.

Guards who would kill someone with charges against them arrest them instead. They take what they can of the fine and let you go in the town, with your things.

## Taverns

A town with a tavern has a bard, poet or singer, except among goblins. They perform there in the evening while you are inside, with [music of their own people](sound.md). Their songs are true: they tell what happened in this town, and sometimes elsewhere, and what you hear goes into your journal.

Talk to the performer to:

- ask for a song at any time of day,
- tell a tale of your own once a day. Your deeds in this world, your skill at persuading and being a little merry all help. A good one earns silver and trust,
- buy a round for 5 silver. The first one each day earns trust.

The [cook](cooking.md#cooks) of the town is often in the tavern, too.

The tavern keeper sells the drinks of their people for a silver coin each. Every drink does a little good for a short while. Too many in a row make the room turn, and more than that put you on the floor. It wears off by itself, and you never need to drink.

## How it works

- The rules are in `core/.../civic`: `Demand`, `Docket` (the charges), `Sentence`, `Ballad`, `Crowd` (how a tale is received), `Drink` and `Tipsiness`.
- A demand follows from the ruler and the date, so only what players do about it is saved.
- On the server, `Nobles`, `Justice` and `Taverns` handle one part each. `CivicData` saves charges, promises and demands met. Other code only uses `CivicModule`.
- `Crime.WITNESSED` is called for every crime someone sees.
- Performers carry the tag `dfworlds.busy`, which asks other code for daily routines to leave them alone.

Demands, mandates, hammerers and the drinks come from Dwarf Fortress. The amounts, the choice of sentence and what the drinks do are made up. Bans on exports are left out.
