#!/usr/bin/env bash
# The full check, the same as GitHub does for every pull request and every merge.
# Only the second try of failed in-game tests is missing here.
#
#   tools/check.sh                 checks the last commit of this branch, merged with the newest main
#   tools/check.sh origin/main     checks main itself, after a merge
#
# It works on a fresh copy, so files that somebody forgot to commit are missing there too.
# It takes 10 to 25 minutes, and needs Java 25. The logs, the reports and the mod end up in build/check.
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"
top=$PWD
out=$top/build/check
want=${1:-HEAD}

if [ "$want" = HEAD ] && [ -n "$(git status --porcelain)" ]; then
	git status --short
	echo "Commit these files first, because only commits are checked."
	exit 1
fi

if [ -z "${JAVA_HOME:-}" ] || ! "$JAVA_HOME/bin/java" -version 2>&1 | grep -q 'version "25'; then
	for home in /usr/lib/jvm/*25*; do
		if [ -x "$home/bin/javac" ]; then export JAVA_HOME=$home; fi
	done
fi
if ! "${JAVA_HOME:-/usr}/bin/javac" -version 2>&1 | grep -q '^javac 25'; then
	echo "Java 25 is missing. On Ubuntu: apt-get update && apt-get install -y openjdk-25-jdk-headless"
	exit 1
fi

git fetch --quiet origin main
commit=$(git rev-parse --verify "$want^{commit}")
main=$(git rev-parse origin/main)

copy=$(mktemp -d)
trap 'rm -rf "$copy"' EXIT
git clone --quiet --no-checkout "$top" "$copy/mod"
cd "$copy/mod"
git fetch --quiet "$top" "$commit" "$main"
git checkout --quiet --detach "$commit"
if ! git -c user.name=check -c user.email=check@localhost merge --quiet --no-edit "$main"; then
	echo "FAILED: ${commit:0:7} has conflicts with main."
	exit 1
fi
echo "Checking ${commit:0:7} together with main at ${main:0:7}"

# Gradle's own starter is a program inside the repository. When Gradle is updated, put the new sum here:
# https://gradle.org/release-checksums/
echo "621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8  gradle/wrapper/gradle-wrapper.jar" | sha256sum --check --quiet

rm -rf "$out"
mkdir -p "$out"
result=0
./gradlew --no-daemon -p core test > "$out/core.log" 2>&1 & core=$!
./gradlew --no-daemon build > "$out/build.log" 2>&1 & build=$!
wait $core || { result=1; echo "FAILED: tests of the core, see build/check/core.log"; }
wait $build || { result=1; echo "FAILED: build or in-game tests, see build/check/build.log"; }

for kept in build/libs build/reports core/build/reports; do
	if [ -d "$kept" ]; then mkdir -p "$out/$kept" && cp -r "$kept/." "$out/$kept/"; fi
done

# Keep what is printed short. A run in which the game never got to its tests must not count as a good one.
grep -E '^[A-Za-z]+Test > .* FAILED' "$out/core.log" | sed -n 1,20p || true
if ! grep -E 'GAME TESTS COMPLETE|required tests|\)    - dfworlds-test' "$out/build.log" | sed 's/^.*(Minecraft) //' | cut -c 1-400 | sed -n 1,20p; then
	result=1
	echo "FAILED: the in-game tests did not finish."
	grep -E '^(java\.lang|Caused by|Description:)|error:' "$out/build.log" | cut -c 1-400 | sed -n 1,5p || true
fi
echo "Core tests: $(cat core/build/test-results/test/*.xml 2>/dev/null | grep -o '<testcase ' | wc -l)"

if [ $result = 0 ]; then echo "PASSED: ${commit:0:7} together with main at ${main:0:7}"; fi
exit $result
