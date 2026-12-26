#!/bin/bash
# Exercise shot.sh in an isolated directory without Minecraft or game files.
set -eu
root=$(mktemp -d)
trap 'rm -rf -- "$root"' EXIT
mkdir -p "$root"/{tools/dev,bin,mod/run/gametestserver/gametestworld,mod/run/saves/bs2shot}
cp "$(dirname "$0")"/{shot.sh,check-opening.sh,check-park.sh,check-ward.sh,check-world.sh,shot_check.py} "$root/tools/dev/"
cp "$(dirname "$0")"/../../mod/build.gradle "$root/mod/"
cd "$root"
unset SHOT_PREBUILT
mkdir -p out/maps
for id in 001 002 051 052 054; do echo map > "out/maps/Map$id.vox"; done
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
  save)
    grep -Fxq 'reference world' run/saves/bs2shot/level.dat
    grep -Fxq 'reference hero' run/saves/bs2shot/dimensions/minecraft/overworld/data/bs2mc/heroes.dat
    cp ../pixel.png run/screenshots/bs2mc_side.png
    printf 'client wrote here' > run/saves/bs2shot/level.dat
    printf 'launch\n' >> launches
    if [[ -n ${OPENING_LOG:-} ]]; then cat "$OPENING_LOG"; exit 0; fi
    ;;
  truncated)
    cp ../pixel.png run/screenshots/bs2mc_side.png
    echo 'BUILD SUCCESSFUL in 1m'
    exit 0 ;;
  interrupted)
    echo 'devShot: action 24/49 shot at tick 492 map 51 cell 23,59'
    echo 'devShot: incomplete play at action 25/49 (reply 0), tick 1250, screen none'
    echo 'BUILD FAILED in 1m 32s'
    exit 42 ;;
  bad) echo text > run/screenshots/bs2mc_side.png ;;
  partial) ;;
  *) exit "$MODE" ;;
esac
echo 'devShot: done, closing'
echo 'BUILD SUCCESSFUL in 54s'
MOCK
chmod +x bin/xvfb-run

check() {
  local rc=0
  MODE=$2 tools/dev/shot.sh "$3" >result 2>&1 || rc=$?
  if ((rc != $1)); then cat result; exit 1; fi
}

# Invalid inputs must leave the save, old log and screenshots intact.
mkdir -p mod/run/screenshots
echo previous > mod/run/screenshots/bs2mc_side.png
echo previous > "$SHOT_LOG"
reject_before_launch() {
  if MODE=ok "$@" >result 2>&1; then echo "Accepted $*" >&2; exit 1; fi
  test ! -e mod/called
  test ! -e mod/run/.bs2shot.lock
  grep -Fxq 'user data' "$world/level.dat"
  grep -Fxq previous mod/run/screenshots/bs2mc_side.png
  grep -Fxq previous "$SHOT_LOG"
}
reject_before_launch tools/dev/check-opening.sh --overlap --max-workers=4 --verify .
reject_before_launch tools/dev/check-opening.sh --overlap --verify=.
reject_before_launch tools/dev/shot.sh 53
reject_before_launch tools/dev/shot.sh new '-PshotCmd=bs2 hero;bs2 enter 53 5 4'
grep -Fq 'missing or empty map 53' result
reject_before_launch tools/dev/shot.sh new '-PshotPlay=cmd bs2 enter 53'
reject_before_launch tools/dev/shot.sh new '-PshotCmd=bs2 enter 51 18 1000'
reject_before_launch tools/dev/shot.sh new '-PshotCmd=bs2 tune'
grep -Fq 'use bs2 dev tune' result
reject_before_launch tools/dev/shot.sh new '-PshotPlay=cmd bs2 dev skill learn 35'
grep -Fq 'use bs2 skill' result
python3 tools/dev/shot_check.py new '-PshotPlay=cmd bs2 skill learn 35;cmd bs2 skill 35;stop'
python3 tools/dev/shot_check.py new '-PshotCmd=bs2 dev tune;bs2 enter 51 18 29'
reject_before_launch tools/dev/shot.sh -1 -PshotSideTck=500
grep -Fq 'unknown Gradle property' result
reject_before_launch tools/dev/shot.sh -1 -PshotAt=cell:1
reject_before_launch tools/dev/shot.sh -1 -PshotSideTick=200 -PshotSideTick=220
reject_before_launch tools/dev/shot.sh new '-PshotPlay=map 1;cell 53 5 4'
reject_before_launch tools/dev/shot.sh new '-PshotPlay=wait 61;shot'
grep -Fq 'need at least -PshotSideTick=201' result
for action in 'portrait 0' 'windup 0' 'guard -1' 'evade 1' 'hud yes' 'reloadpack all' 'terrain now' 'camera bogus' 'dash 0' 'dash 61' 'stop;shot' 'enemies 1,1' 'walkprompt 0' 'look 1' 'cell 1 4' 'walkto 6 -1 46' 'walkto 6 46' 'wait' 'shott' 'walk 61' 'drag 1 2 3' 'bar 0,1,2' 'bar 0,0,0,0,0,0,0,0,-1'; do
  reject_before_launch tools/dev/shot.sh new "-PshotPlay=$action"
done
reject_before_launch tools/dev/shot.sh new -PshotSize=0x720
reject_before_launch tools/dev/shot.sh new -PshotCmdTick=231 '-PshotCmd=bs2 hero'
mkdir 'custom maps'
echo map > 'custom maps/Map053.json'
python3 tools/dev/shot_check.py new '-Pbs2MapsDir=../custom maps' '-PshotPlay=cell 53 3 2;walkto 53 3 2;map 99;wait 57;stop'
: > 'custom maps/Map053.vox'
reject_before_launch tools/dev/shot.sh 53 '-Pbs2MapsDir=../custom maps'
SHOT_PREBUILT=1 python3 tools/dev/shot_check.py -1 '-PshotPlay=map 53' 2>result
grep -Fq 'assuming saved layout' result
python3 tools/dev/shot_check.py -1 '-PshotPlay=walk 60'
python3 tools/dev/shot_check.py -1 '-PshotPlay=wait 60;shot'
python3 tools/dev/shot_check.py -1 '-PshotPlay=sneak;strike;stand;portrait 17;windup 1;guard 25;evade;dash 12;hud off;camera back;terrain;shot;camera first;reloadpack;hud on;stop'
python3 tools/dev/shot_check.py -1 '-PshotPlay=walkprompt 400;reply -1;shot;stop'
python3 tools/dev/shot_check.py -1 '-PshotPlay=drag 210 226 240 184;bar 0,268,0,0,0,0,0,0,4;stop'
echo 'DevShot preflight checks passed'

check 0 ok 52
grep -Fxq mock "$template/$heroes/heroes.dat"
test ! -e "$world/$heroes/heroes.dat"
grep -Fxq -- '-PshotMap=52' mod/called
grep -Fxq 'user data' mod/run/saves/bs2shot-backup.*/level.dat
grep -Fxq template "$world/level.dat"
env -u SHOT_LOG MODE=ok tools/dev/shot.sh -1 >result
grep -Fq 'devShot: done, closing' mod/run/bs2mc-shot.log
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
check 1 truncated -1
grep -Fq 'missing devShot completion' result
cp "$SHOT_LOG" truncated.log
check 42 interrupted -1
grep -Fq 'action 25/49 (reply 0)' result
grep -Fq 'map 51 cell 23,59' result
if python3 tools/dev/shot_check.py --logs "$SHOT_LOG" truncated.log "$SHOT_LOG" >result; then exit 1; fi
grep -Fq '2 unique, 2 failed, Gradle 152s' result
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
cp baseline good-room
verify_room || { cat result; exit 1; }
for change in '/action 40/d' '/event 9 (repeat)/d' 's/x1/x2/' '/item 68 x1/d; /item 68 x0/a [CHAT] BS2: item 68 x1' '/item 68 x1/p' '/party to map 1/p' '/switch 515/d' '/BUILD SUCCESSFUL/d'; do
  sed "$change" baseline >room.log
  if verify_room; then echo "Accepted broken room log: $change" >&2; exit 1; fi
done
sed -E '
  s/variable ([0-9]+) =/V\1  СЕН (пороги 70, 30, 0) =/
  s/switch ([0-9]+) =/S\1  Flag =/
  s/BS2: item 68 x1/Key (item 68) · shared bag 1 → 1 (max 99)/
  s/BS2: item 68 x0/Ключ (item 68) · в общей сумке 0 → 0 (предел 99)/
  s/Hero: actor 3, Lv 1 \(EXP 0\), souls 1000;/Герой: актёр 3, ур. 1 (опыт 0), души 1000;/
' baseline >room.log
verify_room || { cat result; exit 1; }
sed -i 's/→ 1 /→ 2 /' room.log
if verify_room; then echo 'Accepted wrong localized item count' >&2; exit 1; fi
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
cp baseline good-escape
verify_escape || { cat result; exit 1; }
for change in '/event 15 (/d' '/troop 3/p' '/escaped map/d' '/event 20 (/p' '/map 54 cell/p' '/event 3 (/d' \
              '/38,30/d' '/no story/p' '8s/1000/1048/' '12s/EXP 0/EXP 1/' '4{h;d;};5G'; do
  sed "$change" baseline >escape.log
  if verify_escape; then echo "Accepted broken escape log: $change" >&2; exit 1; fi
done
echo 'Escape log checks passed'

# Both runs need exactly two encounters in order and a client check for live enemies.
cat > baseline <<'LOG'
BS2: party to map 51 cell 18,33
BS2 story: battle with troop 1 (Headless Hollow)
BS2 story: battle with troop 4 (Werewolf)
BS2 story: patrols active map 51 events 14,16
devShot: action 8/12 enemies at tick 263 map 51 cell 18,29
devShot: action 10/12 shot at tick 267 map 51 cell 18,29
devShot: done, closing
devShot: action 12/12 stop at tick 274 map 51 cell 18,29
BUILD SUCCESSFUL
LOG
cp baseline overlap.log
sed 's/18,33$/18,28/; 2{h;d;}; 3G; s/events 14,16/events 16,14/' baseline >overlap-reverse.log
cp overlap.log good-overlap-forward
verify_overlap() {
  tools/dev/check-opening.sh "--$1" --verify . >result 2>&1
}
for mode in overlap overlap-reverse; do
  verify_overlap "$mode" || { cat result; exit 1; }
  cp "$mode.log" good-overlap
  for change in '1d' '2p' '3p' '3d' '2{h;d;}; 3G' 's/events 14,16$/events 16,14/; t; s/events 16,14$/events 14,16/' \
                '/patrols active/d' '/patrols active/p' '/enemies at tick/d' '/enemies at tick/s/map 51/map 52/' \
                '/enemies at tick/{h;d;}; /shot at tick/G' '/shot at tick/d' '/stop at tick/d' '/BUILD SUCCESSFUL/d'; do
    sed "$change" good-overlap >"$mode.log"
    if verify_overlap "$mode"; then echo "Accepted broken $mode log: $change" >&2; exit 1; fi
  done
done
echo 'Patrol overlap log checks passed'

make_rewards_log() {
  cat <<LOG
BS2: party to map 51 cell 18,33
BS2 story: map 51 event 14 (敵) starts
BS2 story: battle with troop 1 (Headless Hollow)
BS2 story: map 51 event 16 (敵) starts
BS2 story: battle with troop 4 (Werewolf)
BS2 story: patrols active map 51 events 14,16
devShot: action 8/25 enemies at tick 270 map 51 cell 18,30
[CHAT] Нанесено 999.0 урона $4
[CHAT] BS2: map 51 event $1 command #1 (301) depth 1, in a battle, answered by player
[CHAT] Герой: актёр 3, ур. 1 (опыт 0), души $2;
[CHAT] BS2: item 3 x$3
[CHAT] Нанесено 999.0 урона $5
[CHAT] BS2: no story event runs
[CHAT] Герой: актёр 3, ур. 1 (опыт 0), души 1386;
[CHAT] BS2: item 3 x1
[CHAT] variable 39 = 0
[CHAT] switch 28 = off
devShot: action 24/25 shot at tick 331 map 51 cell 18,30
devShot: done, closing
devShot: action 25/25 stop at tick 332 map 51 cell 18,30
BUILD SUCCESSFUL
LOG
}
make_rewards_log 14 1338 1 'Оборотень' 'Безголовый полый' >good-patrol-rewards
make_rewards_log 16 1048 0 'Безголовый полый' 'Оборотень' >good-patrol-rewards-hollow-first
verify_rewards() {
  tools/dev/check-opening.sh "--$1" --verify . >result 2>&1
}
for mode in patrol-rewards patrol-rewards-hollow-first; do
  cp "good-$mode" "$mode.log"
  verify_rewards "$mode" || { cat result; exit 1; }
  sed -e 's/Нанесено 999.0 урона /Applied 999.0 damage to /' -e 's/Безголовый полый/Headless Hollow/' \
      -e 's/Оборотень/Werewolf/' -e 's/Герой: актёр 3, ур. 1 (опыт 0), души/Hero: actor 3, Lv 1 (EXP 0), souls/' \
      "good-$mode" >"$mode.log"
  verify_rewards "$mode" || { cat result; exit 1; }
  for change in '1p' '3p' '5p' '6d' '7d' '8d' '8{h;d;}; 12G' '9s/(301)/(302)/' \
                '9s/event 1[46]/event 15/' '10s/1338\|1048/1386/' '11s/x[01]/x2/' \
                '13d' '14s/1386/1434/' '15s/x1/x2/' '15p' '16s/= 0/= 1/' '17s/off/on/' '19d' '21d'; do
    sed "$change" "good-$mode" >"$mode.log"
    if verify_rewards "$mode"; then echo "Accepted broken $mode log: $change" >&2; exit 1; fi
  done
done
echo 'Patrol reward log checks passed'

# Copy a closed reference save even when the GameTest template is unavailable.
reference="$root/reference save"
mkdir -p "$reference/$heroes" "$world"
printf 'reference world' > "$reference/level.dat"
printf 'reference hero' > "$reference/$heroes/heroes.dat"
printf 'active world' > "$world/level.dat"
MODE=save tools/dev/shot.sh -1 --from-save "$reference/" -PshotSize=640x480 >result 2>&1 || { cat result; exit 1; }
grep -Fxq -- '-PshotMap=-1' mod/called
grep -Fxq -- '-PshotSize=640x480' mod/called
grep -Fxq 'active world' mod/run/saves/bs2shot-backup.*/level.dat
grep -Fxq 'client wrote here' "$world/level.dat"
grep -Fxq 'reference hero' "$world/$heroes/heroes.dat"
grep -Fxq 'reference world' "$reference/level.dat"
grep -Fxq 'reference hero' "$reference/$heroes/heroes.dat"

reject_save() {
  if MODE=save tools/dev/shot.sh "$@" >result 2>&1; then
    echo "Accepted invalid save input: $*" >&2
    exit 1
  fi
}
mkdir -p "$world/child"
printf 'child save' > "$world/child/level.dat"
ln -s -- "$reference" linked-save
ln -s -- "$root" linked-parent
ln -s -- "$reference/level.dat" "$reference/link"
reject_save -1 --from-save "$reference"
rm -- "$reference/link"
reject_save -1 --from-save "$root/linked-save/"
reject_save -1 --from-save "$root/linked-parent/reference save"
reject_save -1 --from-save "$root/$world"
reject_save -1 --from-save "$root/$world/child"
reject_save -1 --from-save "$root/mod/run/saves"
reject_save -1 --from-save "$root/absent"
mkdir -- empty-save
touch -- empty-save/level.dat
reject_save -1 --from-save "$root/empty-save"
reject_save -1 --from-save ''
reject_save -1 --from-save
reject_save -1 --from-save 'reference save'
reject_save -1 --from-save "$root/linked-parent/../reference save"
reject_save new --from-save "$reference"
reject_save -1 --from-save "$reference" --from-save "$reference"
reject_save -1 -PshotSize=640x480 --from-save "$reference"
mv "$world" held-world
ln -s -- "$reference" "$world"
reject_save -1 --from-save "$reference"
test -L "$world"
rm -- "$world"
mv held-world "$world"
cat > bin/cp <<'MOCK'
#!/bin/bash
if [[ $1 == -a ]]; then
  mkdir -- "$4"
  echo partial > "$4/level.dat"
  exit 1
fi
exec /bin/cp "$@"
MOCK
chmod +x bin/cp
reject_save -1 --from-save "$reference"
rm -- bin/cp
test -z "$(find mod/run/saves -maxdepth 1 -name '.bs2shot.*' -print -quit)"
[[ $(wc -l < mod/launches) == 1 ]]
grep -Fxq 'client wrote here' "$world/level.dat"
grep -Fxq 'reference world' "$reference/level.dat"

{
  echo '[CHAT] switch 457 = on'
  echo '[CHAT] switch 458 = off'
  echo 'BS2: party to map 52 cell 18,7'
  echo 'BS2 story: map 52 event 18 (EV018) starts'
  echo 'BS2: party to map 2 cell 70,26'
  for ((i=1; i<=17; i++)); do echo "devShot: action $i/48 shot at tick $i map 2 cell 70,26"; done
  echo '[CHAT] switch 458 = on'
  echo 'devShot: done, closing'
  echo 'BUILD SUCCESSFUL'
} >good-flyover
for edit in '/event 18/d' '/action 16/d' 's/70,26/70,27/' '/458 = on/d' '/map 2 cell 70,26$/p'; do
  sed "$edit" good-flyover > flyover.log
  if tools/dev/check-opening.sh --flyover --verify . >result 2>&1; then
    echo "Accepted bad flight log for $edit" >&2
    exit 1
  fi
done
echo 'Flyover log checks passed'

# Each eligible opening mode consumes just one pristine copy.
for spec in flyover:good-flyover room-fast:good-room escape:good-escape overlap:good-overlap-forward overlap-reverse:good-overlap \
            patrol-rewards:good-patrol-rewards patrol-rewards-hollow-first:good-patrol-rewards-hollow-first; do
  MODE=save OPENING_LOG="$root/${spec#*:}" tools/dev/check-opening.sh "--${spec%:*}" --from-save "$reference" >result 2>&1 || { cat result; exit 1; }
done
for mode in room rematch intro; do
  if MODE=save tools/dev/check-opening.sh "--$mode" --from-save "$reference" >result 2>&1; then
    echo "Accepted --from-save with --$mode" >&2
    exit 1
  fi
done
if MODE=save tools/dev/check-opening.sh --overlap --from-save "$reference" --verify . >result 2>&1; then
  echo 'Accepted --from-save with --verify' >&2
  exit 1
fi
[[ $(wc -l < mod/launches) == 8 ]]
grep -Fxq 'reference world' "$reference/level.dat"
grep -Fxq 'reference hero' "$reference/$heroes/heroes.dat"
echo 'Reference save checks passed'

cat > stand.log <<'LOG'
devShot: action 4/11 windup at tick 191 map 51 cell 18,33
devShot: swing start E1 #42 skill=58 start=11 tick=11 duration=1.00s radius=3.90 distance=2.83 inside=true hp=20.00
devShot: swing release E1 #42 skill=58 start=11 tick=31 duration=1.00s radius=3.90 distance=2.83 inside=true hp=20.00
devShot: swing after E1 #42 skill=58 start=11 tick=31 duration=1.00s radius=3.90 distance=2.83 inside=true hp=15.00
devShot: action 11/11 stop at tick 300 map 51 cell 18,33
devShot: done, closing
BUILD SUCCESSFUL
LOG
sed '/tick=31/s/2.83 inside=true/6.18 inside=false/;s/hp=15.00/hp=20.00/;1a devShot: action 6/11 back at tick 197 map 51 cell 18,33' stand.log > back.log
tools/dev/check-opening.sh --swing --verify . >result
cp back.log valid-back
for change in '/swing after/s/#42/#44/' '/swing release/s/false/true/' '/swing after/s/hp=20/hp=15/' '/swing after/s/start=11/start=12/'; do
  sed "$change" valid-back >back.log
  if tools/dev/check-opening.sh --swing --verify . >result 2>&1; then echo "Accepted broken swing: $change"; exit 1; fi
done
echo 'Swing checks passed'

cat >park.log <<'LOG'
BS2: party to map 4 cell 49,3
BS2: party to map 6 cell 37,73
BS2 story: map 6 event 3 (EV003) starts
[CHAT] Использовано Мастер-ключ ×1
devShot: action 28/59 walkto at tick 950 map 6 cell 5,48
devShot: action 30/59 walkto at tick 1086 map 6 cell 59,48
BS2 story: map 6 event 12 (EV012) starts
BS2: party to map 8 cell 36,71
[CHAT] V11  Story progress = 1
devShot: action 59/59 stop at tick 1906 map 8 cell 36,71
devShot: done, closing
BUILD SUCCESSFUL
LOG
tools/dev/check-park.sh --verify park.log >result
for change in '/Мастер-ключ/p' 's/×1/×2/' '/cell 59,48/d' '/event 12/d' 's/progress = 1/progress = 10/'; do
  sed "$change" park.log >broken.log
  if tools/dev/check-park.sh --verify broken.log >result 2>&1; then echo "Accepted broken park route: $change"; exit 1; fi
done
echo 'Park checks passed'

cat >ward.log <<'LOG'
BS2: party to map 66 cell 21,43
BS2 story: map 66 event 24 (EV024) starts
BS2: party to map 67 cell 53,23
[CHAT] S84 Lever = off
[CHAT] V11 Progress = 0
BS2 story: map 67 event 21 (EV021) starts
[CHAT] S84 Lever = on
[CHAT] S42 A = on
[CHAT] S34 B = on
[CHAT] V11 Progress = 0
BS2 story: map 67 event 7 (EV007) starts
BS2: party to map 66 cell 40,34
BS2 story: map 66 event 46 during pursuit
[CHAT] S225 Flash = on
BS2 story: map 66 event 25 (EV025) starts
BS2: party to map 68 cell 10,9
BS2 story: map 68 event 2 (EV002) starts
BS2: party to map 69 cell 5,18
BS2 story: map 69 event 10 (EV010) starts
BS2: party to map 67 cell 148,23
BS2 story: map 67 event 34 (EV034) starts
BS2: party to map 68 cell 40,28
[CHAT] V38 SEN = 100
[CHAT] S224 House = off
BS2 story: map 68 event 6 (EV006) starts
BS2: party to map 20 cell 19,41
devShot: action 158/158 stop at tick 4000 map 20 cell 19,41
devShot: done, closing
BUILD SUCCESSFUL
LOG
tools/dev/check-ward.sh --verify ward.log >result
sed 's/during pursuit/(EV046) starts/' ward.log >ordinary.log
tools/dev/check-ward.sh --verify ordinary.log >result
for change in '/S225/s/on/off/' '/event 10/d' '/event 46/d' '/S84.*off/d' 's/Progress = 0/Progress = 1/' 's/148,23/148,24/' 's/SEN = 100/SEN = 99/' '/S224/s/off/on/'; do
  sed "$change" ward.log >broken.log
  if tools/dev/check-ward.sh --verify broken.log >result 2>&1; then echo "Accepted broken ward route: $change"; exit 1; fi
done
echo 'Ward checks passed'

cat >cottage.log <<'LOG'
BS2: party to map 68 cell 40,29
[CHAT] V38 SEN = 100
[CHAT] S224 House = off
BS2 story: map 68 event 6 (EV006) starts
BS2: party to map 20 cell 19,41
devShot: action 29/118 walkto at tick 800 map 20 cell 17,26
BS2 story: map 20 event 8 (EV008) starts
BS2: party to map 21 cell 9,29
BS2 story: map 21 event 2 (EV002) starts
BS2: party to map 20 cell 17,25
BS2 story: map 20 event 2 (EV002) starts
BS2: party to map 67 cell 148,23
BS2 story: map 67 event 34 (EV034) starts
BS2: party to map 68 cell 40,28
[CHAT] V38 SEN = 99
[CHAT] S224 House = off
BS2 story: map 68 event 6 (EV006) starts
BS2: party to map 70 cell 14,28
BS2 story: map 70 event 3 (EV003) starts
BS2: party to map 67 cell 148,23
BS2 story: map 67 event 34 (EV034) starts
BS2: party to map 68 cell 40,28
[CHAT] V38 SEN = 100
[CHAT] S224 House = on
BS2 story: map 68 event 6 (EV006) starts
BS2: party to map 70 cell 14,28
devShot: action 118/118 stop at tick 2500 map 70 cell 14,15
devShot: done, closing
BUILD SUCCESSFUL
LOG
tools/dev/check-ward.sh --cottage --verify cottage.log >result
for change in '/S224/s/on/off/' '/map 21/d' 's/SEN = 99/SEN = 100/' 's/14,28/14,27/' '/event 34/d' '/event 3 /d'; do
  sed "$change" cottage.log >broken.log
  if tools/dev/check-ward.sh --cottage --verify broken.log >result 2>&1; then echo "Accepted broken cottage route: $change"; exit 1; fi
done
echo 'Cottage checks passed'

cat >world.log <<'LOG'
devShot: action 5/6 shot at tick 338 map 80 cell 15,28
devShot: step_4 -> Saved screenshot as bs2mc_step_4.png
devShot: action 6/6 stop at tick 339 map 80 cell 15,28
devShot: done, closing
BUILD SUCCESSFUL
LOG
tools/dev/check-world.sh rooms --only 80 --verify world.log >result
for change in 's/map 80/map 77/' 's/15,28/15,26/' '/step_4/d' '/step_4/p' 's/step_4.png/step_2.png/' 's/SUCCESSFUL/FAILED/'; do
    sed "$change" world.log >broken.log
    if tools/dev/check-world.sh rooms --only 80 --verify broken.log >result 2>&1; then
        echo "Accepted broken map screenshot: $change" >&2
        exit 1
    fi
done
if tools/dev/check-world.sh rooms --verify world.log >result 2>&1; then
    echo 'Accepted a partial set of maps' >&2
    exit 1
fi
echo 'World checks passed'

cat >sea.log <<'LOG'
BS2: party to map 26 cell 7,38
devShot: action 5/48 shot at tick 341 map 26 cell 7,38
devShot: step_4 -> Saved screenshot as bs2mc_step_4.png
BS2 story: map 26 event 4 (EV004) starts
BS2: party to map 28 cell 22,13
devShot: action 11/48 shot at tick 522 map 28 cell 22,13
devShot: step_10 -> Saved screenshot as bs2mc_step_10.png
BS2 story: map 28 event 78 (EV078) starts
BS2: party to map 117 cell 48,52
devShot: action 23/48 shot at tick 871 map 117 cell 48,52
devShot: step_22 -> Saved screenshot as bs2mc_step_22.png
BS2 story: map 117 event 6 (EV006) starts
BS2: party to map 118 cell 33,9
devShot: action 47/48 shot at tick 1446 map 118 cell 33,9
devShot: step_46 -> Saved screenshot as bs2mc_step_46.png
devShot: action 48/48 stop at tick 1447 map 118 cell 33,9
devShot: done, closing
BUILD SUCCESSFUL
LOG
tools/dev/check-world.sh sea --verify sea.log >result
for change in '/event 6 /d' 's/event 78 /event 79 /' '/party to map 117/p'; do
    sed "$change" sea.log >broken.log
    if tools/dev/check-world.sh sea --verify broken.log >result 2>&1; then
        echo "Accepted broken Oyster Sea route: $change" >&2
        exit 1
    fi
done
echo 'Sea checks passed'
