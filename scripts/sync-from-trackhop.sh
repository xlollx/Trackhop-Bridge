#!/usr/bin/env bash
# Copies the web connectors from a Trackhop checkout into this repository, unchanged but for the
# app's name. Trackhop is where the connectors are developed: its :bridge library (WebView sign-ins,
# players, BridgeCore) and its :ytm module (the YouTube Music client without Android) are built
# into its GitHub/F-Droid build, and this app serves the same code to its Google Play build through
# BridgeProvider. Never edit android/bridge or android/ytm here: fix them in Trackhop, then run
#
#   scripts/sync-from-trackhop.sh [PATH_TO_TRACKHOP]     # default: ../Trackhop
#
# and commit the result together with the updated android/UPSTREAM.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
src=$(cd "${1:-$root/../Trackhop}" && pwd)
[ -f "$src/android/bridge/build.gradle" ] && [ -f "$src/android/ytm/build.gradle" ] ||
  { echo "$src is not a Trackhop checkout (android/bridge, android/ytm missing)" >&2; exit 1; }

# The tests of the two modules also read this of Trackhop's core module: the player of recorded cases, and
# the cases they name. Only those cases come over (core has many more, for tests that are not here).
shared=android/core/src/test/diyfind/shared
cases=android/core/src/test/resources/diyfind/cases

# The copy is made of the files as they are on disk: a change not committed in Trackhop would ship in
# the Bridge without being in any Trackhop commit, while UPSTREAM names a clean one. Refuse it.
if ! git -C "$src" diff --quiet HEAD -- android/bridge android/ytm $shared $cases; then
  echo "$src has uncommitted changes in what is copied from it: commit or stash them, then sync again" >&2
  exit 1
fi
# Where the copy comes from: the release's tag (vX.Y.Z) when the checkout is on one, else its branch. A
# release has other tags on the same commit (builds-vX.Y.Z), never named here.
from=$(git -C "$src" tag --points-at HEAD --list 'v[0-9]*' --sort=-v:refname | head -n 1)
[ -n "$from" ] || from=$(git -C "$src" rev-parse --abbrev-ref HEAD)

for m in bridge ytm; do
  rm -rf "$root/android/$m"
  mkdir -p "$root/android/$m"
  (cd "$src/android/$m" && git ls-files -z . | xargs -0 cp --parents -t "$root/android/$m")
done

# The cases are named in DiyCasesTest: play("name", ...) and CasePlayer("name", ...).
rm -rf "$root/android/core"
if [ -d "$src/$shared" ]; then
  names=$(find "$root/android/bridge/src/test" "$root/android/ytm/src/test" -name DiyCasesTest.kt -exec cat {} + |
    grep -oE '(play|CasePlayer)\("[a-z0-9-]+"' | cut -d'"' -f2 | sort -u || true)
  [ -n "$names" ] || { echo "no case named in DiyCasesTest: has the test changed?" >&2; exit 1; }
  mkdir -p "$root/$cases"
  (cd "$src" && git ls-files -z "$shared" | xargs -0 cp --parents -t "$root")
  for n in $names; do cp "$src/$cases/$n.json" "$root/$cases/"; done
fi

# The one difference: messages that send the user to this app name it as it is called here.
grep -rlZ 'Songport Bridge' "$root/android/bridge" "$root/android/ytm" | xargs -0 -r sed -i 's/Songport Bridge/Trackhop Bridge/g' || true

# The last Trackhop commit that touched the two modules, the one to compare against next time.
rev=$(git -C "$src" log -1 --format=%H -- android/bridge android/ytm)
cat > "$root/android/UPSTREAM" <<NOTE
android/bridge and android/ytm are copies of Trackhop's modules of the same name, made by
scripts/sync-from-trackhop.sh. Do not edit them here: change Trackhop, then sync again. android/core,
where there is one, holds only the test files of Trackhop's core module that their tests read.

Source: https://github.com/xlollx/Trackhop
Last change: $rev ($(git -C "$src" log -1 --format=%cs "$rev"))
Synced from: $from
Change: "Songport Bridge" reads "Trackhop Bridge" in the copied messages.
NOTE
echo "Synced android/bridge and android/ytm from $src ($from) at $rev"
