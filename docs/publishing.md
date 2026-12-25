# Publishing on CurseForge

You don't need this to play. The mod's `.jar` file is the whole mod, so you can keep it, back it up or give it to a friend. Publishing puts it on CurseForge for everyone to find.

## Decide first

- **A name.** CurseForge asks for names without the game's name in them, so "Dwarf Fortress in Minecraft" would probably need to change. A name of its own also avoids looking like an official product.
- **A license.** It says what others may do with the mod. The project doesn't have one yet, and it belongs in the GitHub repository too.
- **A logo.** It must be 400 x 400 pixels and not use other people's artwork, including art from either game.

The built-in sample world is made up, so the mod contains no files from Dwarf Fortress. Its [sounds and music](sound.md) are made in code, so they need no license from anyone. Don't upload anyone's exports without asking them.

## Upload it

1. Sign in on the CurseForge website, [create a project](https://support.curseforge.com/en/support/solutions/articles/9000197241-creating-and-submitting-a-project) for Minecraft, and choose mods as its class.
2. Fill in the name, summary, description, license, category and logo. The description must be in English and explain what the mod does. Say that it is an unofficial fan project.
3. In the project's **Files** tab, upload the `.jar`. Mark it for Minecraft 26.4 and 26.4.1, Fabric and Java 25, and add **Fabric API** as a required dependency.
4. Choose a release type. CurseForge says a project appears in the app only once it has at least one file marked **Release**.
5. Wait for its moderators to review it. They can approve it, reject it or ask for changes.

For each update, raise `version` in `gradle.properties`, build, and upload the new file with a list of what changed.

See also CurseForge's [moderation rules](https://support.curseforge.com/support/solutions/articles/9000197279).
