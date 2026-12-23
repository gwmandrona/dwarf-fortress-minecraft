# The adventurer's screens

Minecraft's own screen stays as it is. In a world made from an export, the mod adds three things to it.

| What | How to use it |
|---|---|
| **Journal** | Press **J** to open and close it. Change the key under Options, Controls. |
| **Conversations** | Right-click a named person. Pick a reply with the mouse or the number keys. They stand still and face you until you are done, unless something attacks them. |
| **Marks above the hotbar** | Gold marks on Minecraft's locator bar point to your open promises, and back to whoever asked once you have done it. Markers you follow show in their own color. While any show, the bar takes the place of the experience bar. |

The journal has these tabs:

- **You:** the people and hometown you picked at the start, your best skills, and what the civilizations that care most about you think.
- **Skills:** every skill with its rank, how far the next rank is, what it gives and how to practice it.
- **Party:** everyone who travels with you, with their health, gear and skills. Tell them to wait, to follow you, or part ways, as long as they are within 48 blocks. Hover over their gear to see what they give back when you part. For a companion you left behind, it says where you last saw them.
- **Promises:** what you agreed to do, who asked, and the way there. **Show on map** opens its place on the map.
- **Places and history:** every place you have seen or heard of, and the stories you know about it.
- **Wounds:** where you are hurt, and buttons to treat it. Only with [lasting injuries](injuries.md) on, which also show a small body beside the hotbar while you are wounded.
- **First steps:** who you are and what to try first. See [Making a character](embark.md#your-first-steps).
- **World map:** the whole land, with those same places on it. Click one to read about it. Colored borders show who holds the land. Point at it to see their name.

You can put your own markers on the map, up to 200 of them:

- Right-click a spot on the map, or press **Add a marker** and click the spot. **Where I stand** marks your own position, also deep in a cave. A marker put on a known place takes its name.
- Type a name, pick one of six colors, and press **Save** or Enter.
- Click a marker to follow it, edit it, move it (under **Edit**) or remove it.

Rumors you hear put a marker on the map too: red for a beast, orange for bandits, purple for a treasure and white for a ruin. It goes away once you have been there. At most three of them are followed at a time, unless you follow more yourself.

Markers are saved with the world, separately for each player.

A townsperson offers to trade only once they have taken up a Minecraft job. Players whose game lacks the mod still get conversations in the chat.

## How it works

- `core/.../ui` holds what the screens show, as plain records: `AdventurerView`, `TalkView` and `WorldSketch`, the drawn map.
- `src/main/.../ui` is the server's side. `AdventurerViews` gathers what a player knows, `Payloads` sends it, `MapMarkers` saves the markers, and `PromiseMarks` keeps the locator bar up to date. Every change made in the journal goes to the server, which checks it and sends the whole journal again. The server never sends a place the player has not found or heard of.
- `Territory` works out the borders, because Dwarf Fortress does not export any. Land belongs to the settlement that is nearest for its size: a town or dark fortress reaches 5 world tiles, a fortress, mountain halls or forest retreat 4, and smaller places 2.5. Camps and ruins hold none, and nobody rules the sea. Only settlements the player knows count, so an unknown neighbor leaves no gap in the map. The borders follow history: they change in the season a town is conquered or falls.
- `src/client/.../client` draws it. `tools/make_ui_textures.py` makes the stone frames.

`InterfaceClientTest` plays through the screens in a real client and saves pictures of them in `build/run/clientGameTest/screenshots`. Run it with `./gradlew runClientGameTest`. It is not part of `./gradlew build`.
