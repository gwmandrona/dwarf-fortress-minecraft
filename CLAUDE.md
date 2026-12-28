# Checking changes

GitHub doesn't check pull requests or `main`. `tools/check.sh` does the same work here, so nothing is checked unless you run it.

| What changed | What to run |
| --- | --- |
| Only text, such as `docs/` or a README | Nothing |
| Anything else | `tools/check.sh` once, on the finished commit, before the pull request |
| Screens, the HUD, rendering or sound | Also the tests ending in `ClientTest` that cover the change |
| Before a public release | Also all tests ending in `ClientTest`, about 80 minutes |
| Pull requests were merged | `tools/check.sh origin/main` once, after the last one of the group |

Keep it cheap, because the user pays for what you read and not for the minutes a test runs:

- While working, run only the tests that the change touches. Keep the full check for the end.
- Start the check in the background and wait for it in one go, 10 to 25 minutes. Don't look at it in between.
- It prints a short summary. The full logs are in `build/check`; search them for the failing test and don't read them whole.
- Don't repeat a check that passed on the same commit.

If a test fails, find out why before running it again. Many in-game tests depend on chance, so passing the second time doesn't show that nothing is wrong. Put the summary in the pull request, with any failure and its cause. If `main` fails after a merge, tell the user and fix it.

Don't start the workflow on GitHub without asking the user, because its minutes are limited.
