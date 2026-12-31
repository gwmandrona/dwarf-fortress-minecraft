# Publishing on CurseForge

Once the mod is on CurseForge, anyone can install it from the app and play. Fabric API comes along by itself, and the mod makes a new world for every game. The text for the page is in [curseforge-page.md](curseforge-page.md), and the logo is [images/logo.png](images/logo.png).

## The first time

1. Sign in to the CurseForge website with the account you want to publish under, and [create a project](https://support.curseforge.com/en/support/solutions/articles/9000197241) for Minecraft in the class **Mods**.
2. Fill in the name, a one-line summary, the description, the license (a custom one, with the text of [LICENSE](../LICENSE)), a category such as World Gen or Adventure and RPG, and the logo. Add the pictures under **Images**.
3. Under the project's relations, add **Fabric API** as a **required** dependency. This is what makes the app install it.
4. Under **Files**, upload `dfworlds-<version>.jar`. It has to be the `.jar` itself and not a zip. Choose Minecraft **26.4** and **26.4.1**, **Fabric**, and Java 25, for client and server.
5. Set the type to **Release**. The app only offers beta files to people who asked for them, so a beta would not reach most players. The page says that it is an early version.
6. Wait for the moderators. They can approve the project, reject it or ask for changes.

## Each update

1. Raise `version` in `gradle.properties` and build.
2. Try an old save with the new version.
3. Upload the new `.jar` with a list of what changed. CurseForge asks for that list.

If anything that makes [new worlds](world-generator.md) or the living world changed since the last release, raise `Genesis.VERSION` by one. Once is enough for each release. Otherwise the same number makes different worlds for people with different versions.

Never change or remove a world that came with a release, because saved games are made from it. Adding one is fine: put the zip of the export in `core/src/main/resources/dfworlds/worlds`, name it in `list.txt` there, and add a world preset of the same name for servers.

## What the rules say

Looked up in December 2026:

- [CurseForge](https://support.curseforge.com/en/support/solutions/articles/9000197279) wants names without a game's name in them, a logo of 400 x 400 pixels without other people's artwork, and permission for anything made by others. The [logo](../tools/make_logo.py) and [sounds](sound.md) are made in code.
- [Minecraft's guidelines](https://www.minecraft.net/en-us/usage-guidelines) want a clear line that this is no official product. The page ends with one.
- For Dwarf Fortress, we found no published rule on sharing exported worlds or on using the name in a description. The [older license](https://metadata.ftp-master.debian.org/changelogs/non-free/d/dwarf-fortress/stable_copyright) keeps all rights that it does not give away, and does not mention exports. The mod contains none of the game's files, only a world that it generated. Asking Bay 12 Games or Kitfox Games first is the safe way.
