# The legends

Press **B** to look things up in the whole history of your world, as in Dwarf Fortress's own Legends mode. Change the key under Options, Controls. **Legends of this place** in the journal, under Places and history, and **Legends** beside anyone you have met, under Relationships, open the page of that place or person.

## Finding something

- **The tabs** are people, beasts, gods, places, peoples and groups, wars and battles, artifacts, writings, and the ages of the world.
- **The list** on the left starts with those that history has the most to tell about.
- **Search** takes part of a name, without accents, and words from the gray line, such as `dwarf queen` or `town ruins`.

## A page

- On top are the facts: family, home, offices, gods, victims, treasures, who holds a town, who fought in a war.
- Below is everything that happened, in order. A page with more than 40 events begins with the great ones, and a button shows all.
- **Names in gold** lead to their own page. The arrows at the top, or Backspace, take you back.
- **Show on map** is there for places that are on your map.

History goes on while you play, and the legends with it: new wars, births, deaths and artifacts, and what you did yourself.

## What is not in there

Some things are for you to find out, so the legends keep quiet about them until somebody has:

- The false name of a vampire, and where they hide
- Who is behind a crime or a plot, and who works for them
- Where a captive is

## How much you can read

With **Open legends** on, which is the usual, all of history can be read from the start, wherever you have been. Turn it off on the [World settings](settings.md) page, and the legends hold only what your character has come across:

- Places on your map, your hometown, and the peoples who hold them
- People you have talked with
- Events you have read about in books and engravings, or heard in songs, news and conversations, with everyone and everything in them
- What players did

Nothing is lost by switching. It only changes what is shown.

## How it works

- `core/.../archive` has no Minecraft code. `Archive` sorts the events of a `History`, `Dossier` writes the facts, and `Reader` says who may read what.
- `History.linked()` is the same history with every name marked as a link. `Teller` tells it as always, and `Archive` files each event under the names in its sentence. **So a new kind of event is in the legends, with its links, as soon as `Teller` can tell it.** Take names from `history.figureName`, `siteName`, `entityName`, `artifactName` and `titleOf`, because a name put together any other way is not a link.
- What `Teller` does not tell is not in the legends either. A new secret on a figure, site or group needs a check in `Dossier`, like the one for hidden vampires.
- `ReadingRoom` is the server's side. It makes the archive on another thread when somebody first looks, and again once history has moved on. Only the part on the screen is sent: 60 entries of a list or 40 events at a time.
- `LibraryScreen` draws it on `StoneScreen`, like the journal.

An export with 6,000 people and 30,000 events takes about half a second to sort the first time, and 0.2 seconds after that. A page takes 13 milliseconds at most.
