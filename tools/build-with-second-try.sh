#!/usr/bin/env bash
# Builds the mod and runs all in-game tests, as "./gradlew build" does. GitHub's check uses this.
#
# Many in-game tests depend on chance. If up to three of them fail, each runs once more, alone and in a new world.
# One that fails again fails the check. One that passes is named in the run's summary, and still needs its cause found:
# a rare fault of the mod looks the same as an unsteady test.
set -uo pipefail
cd "$(git rev-parse --show-toplevel)"

most=3
logs=build/reports/in-game-tests
rm -rf "$logs"
mkdir -p "$logs"

./gradlew build 2>&1 | tee "$logs/first-try.log" && exit 0

# Only failed tests get a second try, not a crash, a hang or code that does not compile.
failed=$(sed -nE 's/.*\(Minecraft\) +- (dfworlds-test:[a-z0-9_]+): .*/\1/p' "$logs/first-try.log" | sort -u)
count=$(sed -nE 's/.*\(Minecraft\) ([0-9]+) required tests failed.*/\1/p' "$logs/first-try.log" | tail -1)
if [ -z "$count" ] || [ "$count" -gt $most ] || [ "$(grep -c . <<< "$failed")" != "$count" ]; then exit 1; fi

result=0
notes=()
for test in $failed; do
	why=$(sed -nE "s/.*\(Minecraft\) +- $test: (.*)/\1/p" "$logs/first-try.log" | head -1 | tr -d '`' | cut -c 1-300)
	log=$logs/second-try-${test#*:}.log
	echo "Second try of $test"
	if JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dfabric-api.gametest.filter=$test" ./gradlew runGameTest > "$log" 2>&1 \
		&& grep -q ' 1 GAME TESTS COMPLETE' "$log"; then
		echo "::warning title=Unsteady test::$test failed first and passed the second time: $why"
		notes+=("- Passed the second time: \`$test\`, first \`$why\`")
	else
		echo "::error title=Failed twice::$test: $why"
		notes+=("- **Failed twice:** \`$test\`, first \`$why\`")
		result=1
	fi
done
{
	echo "### In-game tests that failed the first time"
	printf '%s\n' "${notes[@]}"
	echo
	echo "Find the cause also of those that passed the second time."
} | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
[ $result = 0 ] || exit 1

# The first build stopped at the failed tests. This does what was left.
./gradlew build -x runGameTest
