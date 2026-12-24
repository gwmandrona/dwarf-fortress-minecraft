# The guide book

**The Adventurer's Guide** is a book that teaches how to play, by topic: people, travel, fighting, life in town, a place of your own, and the settings. About secrets such as vampires it gives hints, not answers.

- **New characters** start with it, on top of the goods they choose.
- **Characters from before it existed** find it in their pack the next time they join. If their pack is full, a line in the chat says how to make one.
- **To craft one,** put any log and any plank anywhere in the crafting grid. The small grid in your inventory will do.

Use it to open it. The tabs are chapters, the left side lists their topics, and the arrows, the arrow keys or the mouse wheel turn the pages through the whole book. It opens where you closed it.

The journal's page **First steps** is the other half: it names people and places near you to begin with, and marks what you have done. The guide says how things work, for everyone the same.

On a lectern, and for players whose game lacks the mod, it is an ordinary Minecraft book with the same text.

## Adding a page

All of the text is in [`guide.txt`](../core/src/main/resources/dfworlds/guide.txt), and the top of that file explains the format. Add a topic and it is in the book, with nothing else to change. Copies that players already own show the new text too.

- Say how to do a thing in plain words, in about 60 to 120 words. Around 60 fit on one page.
- Hint at surprises, and leave them for the player to find.
- `{journal}`, `{map}` and `{compass}` turn into the keys the player has set.

`./gradlew -p core test` checks that the format is right and that the text still fits into Minecraft's own book of 100 pages.

## How it works

- `core/.../guide/Guide` reads the text file.
- `GuideBook` is the item on the server: a written book with a mark in its data, so that the mod needs no item of its own. Its pages are filled in only when Minecraft's own book screen needs them.
- `GuideScreen` draws it on `StoneScreen`, like the journal.
- The recipe is `data/dfworlds/recipe/guide.json`. It has to make exactly what `GuideBook.create()` makes, and a test compares them.
