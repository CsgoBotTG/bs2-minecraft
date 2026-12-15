#!/bin/bash
# Exercise shot.sh in an isolated directory without Minecraft or game files.
set -eu
root=$(mktemp -d)
trap 'rm -rf -- "$root"' EXIT
mkdir -p "$root"/{tools/dev,bin,mod/run/gametestserver/gametestworld,mod/run/saves/bs2shot}
cp "$(dirname "$0")"/{shot,check-opening}.sh "$root/tools/dev/"
cd "$root"
export PATH="$root/bin:$PATH" SHOT_LOG="$root/shot.log"
template=mod/run/gametestserver/gametestworld
world=mod/run/saves/bs2shot
printf 'user data' > "$world/level.dat"
printf 'template' > "$template/level.dat"
heroes=dimensions/minecraft/overworld/data/bs2mc
mkdir -p "$template/$heroes"
printf 'mock' > "$template/$heroes/heroes.dat"
base64 -d > pixel.png <<'EOF'
iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aAx0AAAAASUVORK5CYII=
EOF
cat > bin/xvfb-run <<'MOCK'
#!/bin/bash
set -eu
printf '%s\n' "$@" > called
mkdir -p run/screenshots
cp ../pixel.png run/screenshots/bs2mc_front.png
case "$MODE" in
  ok) cp ../pixel.png run/screenshots/bs2mc_side.png ;;
  bad) echo text > run/screenshots/bs2mc_side.png ;;
  partial) ;;
  *) exit "$MODE" ;;
esac
MOCK
chmod +x bin/xvfb-run

check() {
  local rc=0
  MODE=$2 tools/dev/shot.sh "$3" >result 2>&1 || rc=$?
  if ((rc != $1)); then cat result; exit 1; fi
}

check 0 ok 52
grep -Fxq mock "$template/$heroes/heroes.dat"
test ! -e "$world/$heroes/heroes.dat"
grep -Fxq -- '-PshotMap=52' mod/called
grep -Fxq 'user data' mod/run/saves/bs2shot-backup.*/level.dat
grep -Fxq template "$world/level.dat"
echo previous > "$world/level.dat"
check 0 ok new
grep -Fxq -- '-PshotMap=-1' mod/called
grep -Fxq previous mod/run/saves/bs2shot-backup.*/level.dat
grep -Fxq template "$world/level.dat"
printf 'in battle' > "$world/level.dat"
printf 'player' > "$world/$heroes/heroes.dat"
mv "$template" saved-template
check 0 ok -1
grep -Fxq player "$world/$heroes/heroes.dat"
grep -Fxq -- '-PshotMap=-1' mod/called
grep -Fxq 'in battle' "$world/level.dat"
# Neither stale output from a previous run nor the log filter may hide a failure.
check 1 partial -1
check 1 bad -1
check 42 42 -1
check 124 124 -1
mv mod/called last-call
check 1 ok 52
grep -Fxq 'in battle' "$world/level.dat"
mv "$world" saved-world
check 1 ok -1
test ! -e mod/called
echo 'shot.sh checks passed'

# A combined room log must prove all three checkpoints in order. Never let
# an item count from the last checkpoint satisfy the earlier search.
cat > baseline <<'LOG'
devShot: action 1/78 map at tick 170 map 1 cell 20,60
BS2 story: map 1 event 6 (first)
BS2 story: map 1 event 6 (second)
BS2 story: map 1 event 6 (third)
[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 1000;
[CHAT] variable 6 = 2
[CHAT] variable 38 = 100
[CHAT] switch 27 = on
devShot: action 40/78 map at tick 510 map 1 cell 20,54
BS2 story: map 1 event 9 (decline)
BS2 story: map 1 event 9 (accept)
BS2 story: map 1 event 9 (repeat)
[CHAT] BS2: item 68 x1
[CHAT] variable 38 = 101
devShot: action 60/78 map at tick 704 map 1 cell 22,55
BS2: party to map 1 cell 15,43
[CHAT] BS2: item 68 x0
[CHAT] variable 38 = 101
[CHAT] switch 515 = on
devShot: done, closing
BUILD SUCCESSFUL
LOG

verify_room() {
  tools/dev/check-opening.sh --room-fast --verify . >result 2>&1
}
cp baseline room.log
verify_room || { cat result; exit 1; }
for change in '/action 40/d' '/event 9 (repeat)/d' 's/x1/x2/' '/item 68 x1/d; /item 68 x0/a [CHAT] BS2: item 68 x1' '/item 68 x1/p' '/party to map 1/p' '/switch 515/d' '/BUILD SUCCESSFUL/d'; do
  sed "$change" baseline >room.log
  if verify_room; then echo "Accepted broken room log: $change" >&2; exit 1; fi
done
echo 'Room log checks passed'

# Missing, duplicated and misplaced escape markers must fail without a client.
cat > baseline <<'LOG'
BS2: party to map 51 cell 38,34
BS2 story: map 51 event 15 (patrol)
BS2 story: battle with troop 3 (knight)
BS2 story: escaped map 51 event 15 through door 20 to map 54
BS2 story: map 51 event 20 (door)
BS2: party to map 54 cell 10,19
[CHAT] BS2: no story event runs
[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 1000;
BS2 story: map 54 event 3 (door)
BS2: party to map 51 cell 38,30
[CHAT] BS2: no story event runs
[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 1000;
devShot: done, closing
BUILD SUCCESSFUL
LOG

verify_escape() {
  tools/dev/check-opening.sh --escape --verify . >result 2>&1
}
cp baseline escape.log
verify_escape || { cat result; exit 1; }
for change in '/event 15 (/d' '/troop 3/p' '/escaped map/d' '/event 20 (/p' '/map 54 cell/p' '/event 3 (/d' \
              '/38,30/d' '/no story/p' '8s/1000/1048/' '12s/EXP 0/EXP 1/' '4{h;d;};5G'; do
  sed "$change" baseline >escape.log
  if verify_escape; then echo "Accepted broken escape log: $change" >&2; exit 1; fi
done
echo 'Escape log checks passed'
