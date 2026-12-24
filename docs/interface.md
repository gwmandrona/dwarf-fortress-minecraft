# The adventurer's screens

Minecraft's own screen stays as it is. In a world made from an export, the mod adds four things to it.

| What | How to use it |
|---|---|
| **Journal** | Press **J** to open and close it. Change the key under Options, Controls. |
| **Conversations** | Right-click a named person. Pick a reply with the mouse or the number keys. They stand still and face you until you are done, unless something attacks them. |
| **Compass** | The strip at the top of the screen. It points to your open promises, the places you pinned and the enemies you know of. |
| **Mini-map** | The land around you, in the top right corner. Press **M** to zoom out, hide it and bring it back. |

On the **compass**, gold diamonds are your promises. Once you have done what you promised, they point back to whoever asked. Pinned places are diamonds in their marker's color, and enemies are red triangles. Look toward one to see its name and how far it is. An arrow at either end stands for something behind you, on the side that is quicker to turn to. To hide the compass, give **Show or Hide Compass** a key under Options, Controls.

The **mini-map** starts empty and fills in up to 80 blocks around you as you travel. It is kept with the save, so it is still there the next time you play. North is up. The white arrow is you, blue dots are people within 48 blocks, green dots are your companions, and red dots are enemies. In a cave or a hall the map goes dark, and nothing is added to it until you are back outside.

An enemy shows only once you have seen it or it has hurt you, and for ten seconds after you lose sight of it. In the dark, you see them only within 16 blocks. Kobolds, bogeymen and ambushers can still surprise you.

The journal has these tabs:

- **You:** the people and hometown you picked at the start, your best skills, and what the civilizations that care most about you think.
- **Skills:** every skill with its rank, how far the next rank is, what it gives and how to practice it.
- **Party:** everyone who travels with you, with their health, gear and skills. Tell them to wait, to follow you, or part ways, as long as they are within 48 blocks. Hover over their gear to see what they give back when you part. For a companion you left behind, it says where you last saw them.
- **Relationships:** everyone you have talked with, how much they like you and why, their mood while they are near, and what they told you about themselves. See [The lives of townspeople](town-life.md).
- **Promises:** what you agreed to do, who asked, and the way there. **Show on map** opens its place on the map.
- **Places and history:** every place you have seen or heard of, and the stories you know about it.
- **Wounds:** where you are hurt, and buttons to treat it. Only with [lasting injuries](injuries.md) on, which also show a small body beside the hotbar while you are wounded.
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

A townsperson offers to trade only once they have taken up a Minecraft job. Players whose game lacks the mod still get conversations in the chat, and marks on Minecraft's locator bar instead of the compass.

## How it works

- `core/.../ui` holds what the screens show, as plain records: `AdventurerView`, `TalkView` and `WorldSketch`, the drawn map.
- `src/main/.../ui` is the server's side. `AdventurerViews` gathers what a player knows, `Payloads` sends it, `MapMarkers` saves the markers, `PromiseMarks` tells the compass where to point, and `Lookout` decides whom the player is aware of. Every change made in the journal goes to the server, which checks it and sends the whole journal again. The server never sends a place the player has not found or heard of.
- `Territory` works out the borders, because Dwarf Fortress does not export any. Land belongs to the settlement that is nearest for its size: a town or dark fortress reaches 5 world tiles, a fortress, mountain halls or forest retreat 4, and smaller places 2.5. Camps and ruins hold none, and nobody rules the sea. Only settlements the player knows count, so an unknown neighbor leaves no gap in the map. The borders follow history: they change in the season a town is conquered or falls.
- `ExploredLand` is the mini-map's memory. The client draws it from the chunks it has anyway, two each tick, and saves it in tiles of 256 x 256 blocks in the save's `dfworlds-minimap` folder. On a server, it is in the `dfworlds-minimap` folder of the player's own game.
- `src/client/.../client` draws it. `tools/make_ui_textures.py` makes the stone frames.

`InterfaceClientTest` plays through the screens in a real client and saves pictures of them in `build/run/clientGameTest/screenshots`. Run it with `./gradlew runClientGameTest`. It is not part of `./gradlew build`.
