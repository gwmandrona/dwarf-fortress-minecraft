# The adventurer's screens

In a world made from an export, the mod redraws the screen you see while you play, and adds screens of its own. Other worlds keep Minecraft's screen.

| What | How to use it |
|---|---|
| **The screen during play** | Shows how your character is doing. Press **H** to choose what it shows. |
| **Journal** | Press **J** to open and close it. Change the key under Options, Controls. |
| **Guide** | Press **K** to open and close it, also over an item in your inventory. See [The guide](guide.md). |
| **Legends** | Press **B** to look things up in the history of the world. See [The legends](legends.md). |
| **Conversations** | Right-click a named person. Pick a reply with the mouse or the number keys. They stand still and face you until you are done, unless something attacks them. |
| **Compass** | The strip at the top of the screen. It points to your open promises, the places you pinned and the enemies you know of. |
| **Mini-map** | The land around you, in the top right corner. Press **M** to zoom out, hide it and bring it back. |

## The screen during play

It stays quiet while all is well, and speaks up when something needs you.

| Where | What it shows |
|---|---|
| Bottom | Health, food, armor, air, your mount's health and experience as slim bars, above a see-through hotbar. |
| Left | What is going on with you, only while there is something: wounds (with [lasting injuries](injuries.md) on), an attack on the town you are in, crimes you are wanted for there, a god's curse, a werebeast's coming full moon, a vampire's hunger, drink, and worn gear about to break. Below that, the health of your companions and how many animals or raised dead follow you. |
| Right, below the mini-map | Where you are, who rules it, what they think of you, the season and the time of day. Below that, the promises nearest to you, each with its distance and an arrow. Promises you only have to report back on come first. |
| Bottom right | How far a skill is, for a moment after you practice it. |
| Top | The compass, potion effects with the time they have left, and the name of a place when you first arrive there. |

**H** opens a list where you can hide each part. Without **Slim bars** you get Minecraft's own hearts, food and hotbar back. Your choice counts in all worlds and is kept in `config/dfworlds-client.properties`. **Sounds** at its end opens a second list, for [how loud everything is](sound.md).

## Compass and mini-map

On the **compass**, gold diamonds are your promises. Once you have done what you promised, they point back to whoever asked. Pinned places are diamonds in their marker's color, and enemies are red triangles. Look toward one to see its name and how far it is. An arrow at either end stands for something behind you, on the side that is quicker to turn to. To hide the compass, give **Show or Hide Compass** a key under Options, Controls.

The **mini-map** starts empty and fills in up to 80 blocks around you as you travel. It is kept with the save, so it is still there the next time you play. North is up. The white arrow is you, blue dots are people within 48 blocks, green dots are your companions, and red dots are enemies. In a cave or a hall the map goes dark, and nothing is added to it until you are back outside.

An enemy shows only once you have seen it or it has hurt you, and for ten seconds after you lose sight of it. In the dark, you see them only within 16 blocks. Kobolds, bogeymen and ambushers can still surprise you.

## The journal

The journal has these tabs:

- **You:** the people and hometown you picked at the start, your best skills, and what the civilizations that care most about you think.
- **Skills:** every skill with its rank, how far the next rank is, what it gives and how to practice it.
- **Party:** everyone who travels with you, with their health, gear and skills. Tell them to wait, to follow you, or part ways, as long as they are within 48 blocks. Hover over their gear to see what they give back when you part. For a companion you left behind, it says where you last saw them.
- **Relationships:** everyone you have talked with, how much they like you and why, their mood while they are near, and what they told you about themselves. See [The lives of townspeople](town-life.md).
- **Cooking:** use a cooking pot, or open the skill Cook on the skills page for your cookbook. See [Cooking and brewing](cooking.md).
- **Runes:** use a rune chisel, or open the skill Rune carver on the skills page. See [Runes](runes.md).
- **Beasts:** every kind of beast you have looked at, what you know about its weaknesses, and how to find out the rest. See [Hunting and the bestiary](hunting.md).
- **Faith:** opened from the page You. What you believe, the prophets and holy wars you have heard of, and the faiths you know. **Faiths on the map** colors the world map by faith instead of by realm. See [Living faiths](living-faiths.md).
- **Guilds:** opened from the page Work. The guilds you belong to, what they asked you for, the secrets you know, what towns say of you, and the nearest guilds of each craft. See [Guilds](guilds.md).
- **The great threat:** only there while one exists. Its stage, what you found out about it, its seat and footholds, who stands against it, and the ways to end it. See [The great threat](endgame.md).
- **Promises:** what you agreed to do, who asked, and the way there. **Show on map** opens its place on the map.
- **Places and history:** every place you have seen or heard of, and the stories you know about it. **Legends of this place** opens its page in the [legends](legends.md).
- **Wounds:** where you are hurt, and buttons to treat it. Only with [lasting injuries](injuries.md) on, which also show your wounds on the screen during play.
- **Your fortress:** how to found a place of your own, and then how it fares: its people, food, rooms and stores, and who does what work. See [Your own fortress](fortress.md).
- **World settings:** how harsh the world is, and how fast its history moves. See [World settings](settings.md).
- **First steps:** who you are and what to try first. See [Making a character](embark.md#your-first-steps).
- **World map:** the whole land, with those same places on it. Click one to read about it. Colored borders show who holds the land. Point at it to see their name. **Travel here** takes you to a place you know. See [Fast travel](travel.md).

You can put your own markers on the map, up to 200 of them:

- Right-click a spot on the map, or press **Add a marker** and click the spot. **Where I stand** marks your own position, also deep in a cave. A marker put on a known place takes its name.
- Type a name, pick one of six colors, and press **Save** or Enter.
- Click a marker and press **Pin to compass** to put it on the compass, travel there, or edit it, move it (under **Edit**) or remove it.

**Pin to compass** also works on any place on the map, which puts a white marker on it.

Rumors you hear put a marker on the map too: red for a beast, orange for bandits, purple for a treasure and white for a ruin. It goes away once you have been there. At most three of them are followed at a time, unless you follow more yourself.

Markers are saved with the world, separately for each player.

A townsperson offers to trade only once they have taken up a Minecraft job. Everyone on a server needs the mod, since it has [blocks and items of its own](metals-and-smithing.md).

## How it works

- `core/.../ui` holds what the screens show, as plain records: `AdventurerView`, `TalkView` and `WorldSketch`, the drawn map.
- `src/main/.../ui` is the server's side. `AdventurerViews` gathers what a player knows, `Payloads` sends it, `MapMarkers` saves the markers, `PromiseMarks` tells the compass where to point, and `Lookout` decides whom the player is aware of. Every change made in the journal goes to the server, which checks it and sends the whole journal again. The server never sends a place the player has not found or heard of.
- `HudWatch` looks at each player twice a second and sends a `HudView` when something changed: where they are, what is going on with them, their promises and their party. What the client knows by itself, such as health and gear, is not sent. To show a new kind of trouble, add a `Condition` in `HudWatch.conditions`. The client's `Vitals`, `StatePanel`, `PlacePanel`, `EffectChips` and `Notices` draw it, and `HudOptions` keeps what the player hides.
- `Territory` works out the borders, because Dwarf Fortress does not export any. Land belongs to the settlement that is nearest for its size: a town or dark fortress reaches 5 world tiles, a fortress, mountain halls or forest retreat 4, and smaller places 2.5. Camps and ruins hold none, and nobody rules the sea. Only settlements the player knows count, so an unknown neighbor leaves no gap in the map. The borders follow history: they change in the season a town is conquered or falls.
- `ExploredLand` is the mini-map's memory. The client draws it from the chunks it has anyway, two each tick, and saves it in tiles of 256 x 256 blocks in the save's `dfworlds-minimap` folder. On a server, it is in the `dfworlds-minimap` folder of the player's own game.
- `src/client/.../client` draws it. `tools/make_ui_textures.py` makes the stone frames.

`InterfaceClientTest` plays through the screens in a real client and saves pictures of them in `build/run/clientGameTest/screenshots`. Run it with `./gradlew runClientGameTest`. It is not part of `./gradlew build`.
