# Making a character

The first time you enter a world made from an export, a welcome page tells you about the world and what you are about to choose. Then a screen asks who you are. Each player in a shared world gets their own. It has four tabs, and each is filled in from the start. Point at a skill or an item to read what it does.

| Tab | What you choose |
|---|---|
| **Your people** | A civilization that still holds a town, or an outsider who belongs nowhere |
| **Your hometown** | One of its living towns. You start in the middle of it, or before the gate if it lies inside a mountain. |
| **Skills** | Up to level 5 in each |
| **Goods** | Tools, simple arms, food, supplies, a dog or a cat |

Skills and goods are paid from the same 50 points, as when embarking in Dwarf Fortress. Level 1 of a skill costs 1 point, level 2 costs 2 more, and so on. Points you don't spend are lost. Armor and tools are stone and leather at best, so mining and smithing are still ahead of you.

Escape opens the game menu. The choice waits until you come back, even if you leave the world.

## What your people change

| | Your standing at the start |
|---|---|
| Your own civilization | +25, Respected. Its people may join you as companions right away. |
| Civilizations at war with it | -50, Enemy. Guards warn you to keep 7 blocks away, and attack if you do not. Villagers won't trade. One good deed for them is a first step out of it. |
| Peoples who would fight each other on sight, such as goblins and elves | -15, Distrusted |
| Everyone else, and everyone if you are an outsider | 0 |

Goblins normally attack every player. They spare you if you are one of them, or if your people are at peace with theirs. Hit one, and its whole civilization fights back for two minutes.

Your first character has the name of your account unless you type another on the first page. Later ones get a name that suits their people. See [Your own legend](legend.md).

You know a few stories of your hometown, and you return there when you die without a bed. An outsider starts where the world begins.

## Your first steps

Once you set out, the journal opens on its page **First steps**. The left side says who you are. The right side has a few things to try, with names from your own world: someone to talk to, someone who needs help, how to find company, and the nearest town that will welcome you. Each gets a green mark once you have done it. The page stays in the journal, so press **J** to read it again. How things work in general is in [the guide book](guide.md), which you carry.

A character from before this page existed gets a line in the chat that points to it.

## Who does not see it

- Players who already played in a world before this step existed. With cheats on, `/df embark` opens it for them. It moves them to the hometown and adds the goods to what they carry.

A people with no living town can't be chosen. If no people has one, only the outsider is left. That is also the case for exports without DFHack's `legends_plus.xml`, which says who holds each town.

## How it works

- `core/.../embark` holds the rules: `Good` with its prices, `Loadout` with the points, and `Peoples`, which finds homes and first impressions.
- `src/main/.../embark` is the server's side. It checks every choice again, because a town can fall while a player is still choosing. `Origins.of(player)` tells other parts where a player comes from.
- `Narrator` writes the first steps, and `Descriptions` the texts about peoples and towns. `FirstSteps` keeps track of what a player has done.
- `EmbarkScreen` draws it on `StoneScreen`, which any screen in the same look can build on.
