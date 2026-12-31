# The guide

**The Adventurer's Guide** walks you through everything this mod adds. Press **K** to open it, or use the book that you start with.

## Three tabs

- **Walkthrough:** what to do next, from the first conversation to a crown. It has eight stages of four to six steps, and each gets ticked off once you have done it, in any order. Each step leads to the page that explains it.
- **All pages:** 21 chapters with about 160 pages, with pictures and recipes. Type into the search field to find anything by its name or by what the pages say. If something with a page is in front of you, that page is at the top.
- **New:** pages about things that you have come across and not read about, and what the latest version of the mod added.

Gold words lead to other pages, and so do the items in a recipe. The arrows in the corner lead back to where you were. The left and right arrow keys go through all pages, and up, down and the mouse wheel scroll.

## Ways in

- **K** opens the guide where you closed it. You can change the key under Options, Controls.
- **K over an item** in your inventory or in a chest opens the page about that item.
- **When you come across something new,** a line in the lower right corner names its page for 15 seconds. K opens that page. There is at most one such line a minute.
- **The book** does the same as K. New characters start with one, and characters from before it existed get it when they next join. To craft another, put any log and any plank into a crafting grid.
- **The journal's page First steps** names people and places near you to begin with. Once you have done all that, it shows where you are on the walkthrough.

## What is sealed

A few things are more fun to find out, such as what helps against a curse. Those parts of a page are sealed, with a hint about how to open them, and open for good once you get there. A new character of yours knows what the last one knew. Nothing you need when you are stuck is sealed. If you would rather read it all, choose **Show sealed parts** under New.

## On lecterns and without the mod

There it is an ordinary Minecraft book: a list of contents to click on, and what each page says first.

## Adding to it

**Everything new in the mod needs a page, or a few lines on one that exists.** The text is in [`core/src/main/resources/dfworlds/guide/`](../core/src/main/resources/dfworlds/guide), one file for each chapter. [`contents.txt`](../core/src/main/resources/dfworlds/guide/contents.txt) explains the format. Give a new page the line `added:` with the day, and it is listed under New.

`./gradlew -p core test` fails with a list of what is missing if any of these is on no page:

- a block, item or creature of the mod, a role, a setting, a job, a tab of the journal or a key
- a file in `docs/`, or a package of the code, so that a new system cannot be forgotten
- a recipe, except for those that `GuideCoverageTest` leaves out on purpose

It also checks that links lead somewhere, that pictures exist, and that no picture is left over. What it can't check is whether a page is still true. If you change how something works, search the guide for it.

**Pictures** come from the client tests, which leave screenshots in `build/run/clientGameTest/screenshots`. Copy the ones you want into a folder, name them in [`tools/make_guide_pictures.py`](../tools/make_guide_pictures.py), and run it with that folder. It cuts and shrinks them to 400 x 225.

**A new step** for the walkthrough goes into `walkthrough.txt`. If nothing the game notices yet would tick it off, add a `Milestone`:

- `Milestones.of` for what can be seen by looking at a player, such as whether they have a home.
- `Progress.did` at the place in the code where something happens only for a moment, such as a sale.

## How it works

- **`core/.../guide/`** reads the text. `Guide` has the pages, `Walkthrough` the steps, `Search` finds pages, and `ShortBook` is what fits into Minecraft's own book. A `Mark` is something that a player can come across.
- **`Progress`** on the server looks once a second at what each player carries, what they look at, and what `Milestones` says about them. It saves that with the player, and tells their game.
- **`GuideKeys`** in the client keeps what the server told, and has all the ways in. **`GuideScreen`** draws the pages. `RecipePicture` reads recipes from the mod's own files, because servers don't send them.
- **`GuideBook`** is the item: a written book with a mark in its data, so that the mod needs no item of its own. Its pages are filled in only when Minecraft's own book screen needs them. The recipe `data/dfworlds/recipe/guide.json` has to make exactly what `GuideBook.create()` makes, and a test compares them.
