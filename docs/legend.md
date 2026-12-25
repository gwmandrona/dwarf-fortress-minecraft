# Your own legend

The world remembers what you do in it. People tell of you, sing of you and put up statues, and when a character retires or dies for good, you play on as someone new who can find what is left of the last one.

## Your deeds

Everything you do that changes history counts: beasts and enemies slain, towns defended, battles fought, villains and vampires found out, caravans brought home, towns helped through a [shortage](shortages.md), artifacts returned, places founded, the underworld sealed, evil driven from the land. Murder, robbery and opening the underworld count against you.

- **Your legend** in the journal lists your deeds, your statues and the characters you had before. It opens from the page You.
- **A byname** comes with fame, such as "the Dragonslayer". It follows from what you did most, and one dragon outweighs many caravans. Those who mostly do harm get one too.
- **People talk.** Those in a town you helped, or anywhere once word has spread, mention what you did. Friends and enemies speak of a character even after that character is gone.
- **Singers** in taverns sing of someone with a byname in every fourth piece.
- **Statues.** A town that owes you a lot puts one up in its square, with your face, and with something in its hand that fits your greatest deed there. Two slain beasts are enough, or a beast and a saved artifact. A town has four statues at most. You see it when you next come by. Use the statue's base or its sign to hear the story.

Monuments never replace anything you built. If something is in the way, the town waits until there is room.

## Retiring

Click **Retire** on the page Your legend, twice, or type `/df retire yes`. You cannot retire in a fight, in the underworld, or as a changed werebeast.

- Your character **lives on** in the town you are in, or else in your own fortress, your hometown, or the nearest town that would have you. They are a person like everyone there: they age, and one day they die.
- They **keep your things** for you. Visit them as your next character and ask for your old things.
- **Friends stay friends** with them, and those who hated them still do. The next character knows nobody, except that the old one likes them.
- **Your fortress** goes on as before, with nobody to give orders. Ring its bell, or choose it as your hometown, and you lead it.
- Companions go home. Promises, skills, standing, curses, blessings and what the journal knew are gone.
- Tamed animals, the ender chest and your own marks on the map stay yours.

Then you choose who comes next, on the same screens as the first time. A name is suggested that suits their people, and you can type another. No two adventurers in a world have the same name.

## When death is final

Normally you come back after you die, as in any Minecraft world. Turn on **Death is final** under [World settings](settings.md), and a character who dies stays dead:

- They are buried near where they fell, or outside the town if it happened in one. In the Nether, the End or the underworld, nobody can dig, so the grave is outside their hometown.
- Everything they had lies in the grave, in two barrels below the flower. With it is a book of what they knew.
- History records who or what killed them, and people mourn them or do not.
- You choose who comes next when you respawn.

A hardcore world keeps its own rules.

## Without the mod in your own game

A player who joins a server without the mod retires with `/df retire yes`, and goes on at once as an outsider with a suggested name.

## How it works

1. `Deed` and the events of the living world already record what players did, by name. `Legend` in the core reads them and works out feats, fame, byname and what each town owes. Nothing is counted twice or saved again.
2. `Chronicler.statues` decides once a season whether a town puts up a statue, and writes the event `statue raised`. `Chronicler.farewell` makes a past character a person in history, with the event `hero retired` or `hf died`. The field `hero` marks them, and `friends` and `foes` become relationships.
3. `Legends` handles names, retiring, final death and what people say. `LegendData` saves the names, the past characters, what they kept, and where monuments stand.
4. `Monuments` builds statues when `Upkeep` brings a town up to date, digs graves, and reads both aloud.
5. Whatever belongs to one character only is dropped with a `forget` method of its own class. Something new that is saved for each player needs one too, called from `Legends.clear`.

## Limits

- If history stands still, a retired character is remembered on the page Your legend, but is not a person you can meet.
- A statue looks like your player's skin, and needs the game to know it. Offline it has the usual one.
