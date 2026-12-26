# Sound and music

The mod makes its own songs, horns, drums and town sounds while you play. It carries no sound files.

## What you can hear

- **Songs.** Performers play in taverns in the evening, and armies sing in their camps. They are slow and soft: warm chords, a round bass, a tune with much room in it, and a beat that is hardly there. Humans have a felt piano, dwarves an electric piano and low voices, elves glass and no drums, and goblins darker chords. Every civilization has its own key, scale and speed, and knows 16 songs. The same people always play the same song the same way.
- **Horns.** A horn sounds when a town is attacked, when two armies meet, when an army leaves its camp, and when someone has won. Every civilization has its own call, so you can learn to hear who is coming. If a lone beast attacks, the town blows its horn. Horns carry 160 blocks.
- **War drums** go on while enemies fight near you, with a rest of half a minute in between.
- **Towns.** Guests talk in the taverns from tick 11000 to 16000. Markets and smiths can be heard in working hours, temple bells ring at dawn and at dusk, and people talk in the streets. Elves hang chimes in their trees. Goblins beat a drum at night. All of it stops while enemies are in the town.
- **Below the ground.** Drops and wind in caves and caverns, and worse things in the underworld.
- **Background music.** Every four to eight minutes, a calm piece that fits the place, made of long chords that melt into each other and a few notes that fade in echoes: under the sky, in the evening, in mountain halls, in the caverns, in the underworld. Each one is new. It takes turns with Minecraft's own music and never plays over a song or a fight.

No single sound comes back for a while: a smith, for example, is quiet for 30 to 75 seconds after a few blows, and two single sounds are at least 6 seconds apart.

## Louder, quieter, off

Press **H** and choose **Sounds**. Songs, towns, horns and war drums, sounds below the ground, and background music each have a volume of their own. Click a bar to set it, or the name to turn it off or on. You hear a sample each time. Your choice counts in all worlds and is kept in `config/dfworlds-sound.properties`.

Minecraft's sliders count too: Jukebox/Note Blocks for songs, Ambient/Environment for towns and caves, Hostile Mobs for horns and drums, and Music for background music. Subtitles work for all of them except the background music.

Players without the mod on a server hear a harp in the taverns and Minecraft's raid horn.

## Where it comes from

Every note is worked out in code in this repository. Nothing is recorded, sampled or copied from Dwarf Fortress, Minecraft or anyone else, so there is nobody to credit. The methods are old and well known: sums of plain waves for pianos, horns, voices and bells, Chowning's frequency modulation for the electric piano, and Schroeder's echo.

## How it works

- `core/.../sound` needs no Minecraft. A `Piece` is a list of `Note`s, each for a `Voice` (an instrument). `Studio` plays a piece and gives a `Recording`.
- `Tradition` is how one civilization makes music. `Song` writes its songs, `HornCall` its horns and drums. `Score` writes the background music, `Harmony` the chords and tunes of both, and `Ambience` the sounds of places. `Director` decides when something is heard.
- `SoundModule` runs on the server. It tells each client who sings (`sing`), where a horn sounds (`horn`) and what is around the player (`Surroundings`). Only numbers are sent, and every client makes the same song from them.
- `Sounds` runs on the client. It makes sounds on a thread of its own, keeps about 20 MB of them, and plays at most five long ones at once, because Minecraft has room for eight.
- To add music for a new occasion, let someone sing with `SoundModule.sing(who, band, number)`. To add a sound to a place, add it to `Ambience` with its pauses, and to `SoundModule.spots`.
- `SoundTest` checks tuning, scales, chords, loudness and pauses, and that background music has no sudden or shrill notes. `SoundClientTest` listens in a real client. On a machine without speakers, set `ALSOFT_DRIVERS=null`, or use OpenAL's `wave` driver to write what the game plays to a file.
