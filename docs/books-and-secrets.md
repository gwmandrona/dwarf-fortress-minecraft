# Books and secrets

Your world's books tell what really happened in it. Some of them teach what nobody should know.

## Where books are

| Place | What you find |
|---|---|
| **Libraries** | Shelves with the books of your export, those written in that town first, and records that every library keeps: the town's annals, its people's wars, the life of their ruler, the beasts nearby and a list of ruins. |
| **Halls and keeps** | A lectern with the town's records. |
| **Ruins** | "The Last Days of ..." among what is left in the chest, and a few works if the town had a library. |
| **Necromancers' towers** | A lectern with the necromancer's notes, or with the slab itself. |

Use a book on a shelf or lectern to read it there. **Take Book** is theft if someone sees it. The keeper of a library sells copies for four emeralds and a blank book each, and the records they sell go up to the current year.

What a book tells of goes into your journal, like the stories people tell you. Books and scrolls that are artifacts can be read as well.

## Slabs, and becoming a necromancer

Gods of death once gave slabs with the secrets of life and death to those who wanted to live forever. Whoever holds one now usually lives in a tower. People tell rumors about such towers. The dead guard them, and the necromancer drops the slab when killed.

The last page of a slab, or of a book that teaches the same, has the words **[Say the words]**. Click them and you are a necromancer. This cannot be undone.

- **Raise the dead.** Use a bone on the ground within ten blocks of where a person died in the last five minutes, and they rise and follow you. Without a body it takes eight bones, and a skeleton comes. You can have up to six.
- **Command them.** They fight whoever attacks you or is attacked by you, and monsters. Use one with an empty hand to make it wait or follow. Sneak and use it to let it rest for good. They come along on fast travel.
- **Need less.** Hunger stops before it hurts you, but you still have to eat to heal. Phantoms do not come for you, however long you stay awake.
- **The dead leave you alone**, and so do other necromancers, until you attack them.

**What it costs.** Anyone but goblins who sees you raise the dead, or walk with them, is horrified. Their people think 30 points less of you each time, you are charged with raising the dead, and those who saw it like you less and talk about it. Guards strike your servants down. Two or three times are enough to make you an enemy.

## How it works

- The export names each book, its author, form and style, and what it is about, but not what it says. `core/.../lore/Scribe` writes the text from the history of whatever the book is about, up to the year it was written. A biography tells a life, a chronicle goes year by year, a poem names a few moments. If the export does not say what a book is about, it tells of the place where it was written.
- `Library` chooses which books stand where, always the same ones for the same history. `Pages` breaks text into pages with the widths of Minecraft's font.
- A text teaches if the export links it to an `INTERACTION`, if someone learned a secret from it, or if it is a slab. Slabs whose description speaks of something else, such as a demon bound to a vault, only tell what is carved into them.
- On the server, `Shelves` puts books in place, `ReadingMenu` opens a town's book, `Books` makes the items, and `Necromancers` holds everything about players who raise the dead.
- To hear when people see a player with the dead, use `Necromancers.SEEN`.

Towns are built as their land is first seen, so shelves and lecterns with books only appear in towns you have not been to yet. Books you own stay as they are. A new copy from the keeper has the newest events.

As in Dwarf Fortress, necromancers need no food or sleep and the dead ignore them. The bones, the limit of six and the numbers above are made up.
