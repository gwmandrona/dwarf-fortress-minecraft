# Checking changes

GitHub runs the full check on every pull request and on every merge into `main`: the core tests, the build and the in-game tests, 15 to 35 minutes. Don't run the same check here as well.

Before you push, make sure the check has a good chance to pass, because the user gets an email for every failed one:

| What changed | What to run before pushing |
| --- | --- |
| Only text, such as `docs/` or a README | Nothing |
| Anything else | `./gradlew -p core test` and `./gradlew compileGametestJava compileClientJava`, a few minutes |
| Something the in-game tests cover | Also those tests |
| Screens, the HUD, rendering or sound | Also the tests ending in `ClientTest` that cover the change, because GitHub doesn't run them |
| Before a public release | Also all tests ending in `ClientTest`, about 80 minutes |

- Push finished work, not every step, so that one check covers it.
- After opening a pull request, wait for GitHub's result instead of asking for it again and again. Ask for a merge only when it passed.
- `tools/check.sh` does the same as GitHub's check. Use it only when GitHub can't, or for a risky change such as a new Minecraft version. Start it in the background and wait for it in one go, 10 to 25 minutes. Its full logs are in `build/check`; search them for the failing test and don't read them whole.

If a test fails, find out why before running it again. Many in-game tests depend on chance, so passing the second time doesn't show that nothing is wrong. GitHub's check gives up to three failed in-game tests a second try and names them in the run's summary, so look there after a green check too. Put any failure and its cause in the pull request. If `main` fails after a merge, tell the user and fix it.

# The guide in the game

Every change to what players see or do also goes into the guide, in the same pull request:

- Something new gets a page, or lines on one that exists, in `core/src/main/resources/dfworlds/guide/`. Add a step to `walkthrough.txt` if new players should try it. `contents.txt` explains the format.
- If you change how something works, search the guide for it and correct what it says.
- `./gradlew -p core test` lists blocks, items, creatures, settings, keys, documents and packages that no page covers. Write about them. Only put something on the test's list of exceptions if players never meet it.

`docs/guide.md` tells how to add pictures and milestones.

# Private details

The repository is public. Keep secrets, email addresses, real names and other private details out of files, commit messages and pull requests.
