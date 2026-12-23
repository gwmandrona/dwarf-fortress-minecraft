# The adventurer's screens

Minecraft's own screen stays as it is. In a world made from an export, the mod adds three things to it.

| What | How to use it |
|---|---|
| **Journal** | Press **J** to open and close it. Change the key under Options, Controls. |
| **Conversations** | Right-click a named person. Pick a reply with the mouse or the number keys. |
| **Marks above the hotbar** | Gold marks on Minecraft's locator bar point to your open promises, and back to whoever asked once you have done it. While any show, the bar takes the place of the experience bar. |

The journal has these tabs:

- **You:** skills, and what the civilizations that care most about you think.
- **Promises:** what you agreed to do, who asked, and the way there. **Show on map** opens its place on the map.
- **Places and history:** every place you have seen or heard of, and the stories you know about it.
- **Wounds:** where you are hurt, and buttons to treat it. Only with [lasting injuries](injuries.md) on, which also show a small body beside the hotbar while you are wounded.
- **World map:** the whole land, with those same places on it. Click one to read about it.

A townsperson offers to trade only once they have taken up a Minecraft job. Players whose game lacks the mod still get conversations in the chat.

## How it works

- `core/.../ui` holds what the screens show, as plain records: `AdventurerView`, `TalkView` and `WorldSketch`, the drawn map.
- `src/main/.../ui` is the server's side. `AdventurerViews` gathers what a player knows, `Payloads` sends it, and `PromiseMarks` keeps the locator bar up to date. The server never sends a place the player has not found or heard of.
- `src/client/.../client` draws it. `tools/make_ui_textures.py` makes the stone frames.

`InterfaceClientTest` plays through the screens in a real client and saves pictures of them in `build/run/clientGameTest/screenshots`. Run it with `./gradlew runClientGameTest`. It is not part of `./gradlew build`.
