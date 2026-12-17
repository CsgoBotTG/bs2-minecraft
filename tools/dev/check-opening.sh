#!/usr/bin/env bash
# Adventure from newgame through the locked door. Four client launches in a disposable world.
# --intro stops on map 1. On separate copies of that save, --room resumes with three
# launches and --room-fast runs the same interactions without restarting the client.
# Use --cheshire for the full meadow route, the stairs and the gift across seven launches.
# Use --arena after --cheshire, then --boss (both resume the disposable save).
# Use --lutwidge or --nod after winning on 52 or --library after a first loss (see prerequisites in CODEX-CLOUD.md).
# Use --rematch for a diagnostic loss and immediate movement through the fog after rejoining.
# Use --overlap and --overlap-reverse on separate --intro copies for the two patrol orders.
# Use --patrol-rewards or --patrol-rewards-hollow-first on separate --intro copies to inspect the two payouts.
# Use --flyover after --intro to frame the forced bird encounter through the real 52/e18 door.
# Use --from-save /absolute/path with an eligible single-client scenario to copy a closed save.
# Use --reload for three launches interrupted at two prologue rewards/transfers.
# Keep screenshots, saves and logs local. See docs/dev/CODEX-CLOUD.md.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
cheshire=false
meadow=false
reload=false
resume=
case ${1:-} in
  --meadow) meadow=true; shift ;;
  --cheshire) meadow=true; cheshire=true; shift ;;
  --intro|--room|--room-fast|--flyover|--swing|--escape|--overlap|--overlap-reverse|--patrol-rewards|--patrol-rewards-hollow-first|--arena|--fog|--rematch|--boss|--lutwidge|--nod|--library) resume=${1#--}; shift ;;
  --reload) reload=true; shift ;;
esac
save_args=()
if [[ ${1:-} == --from-save ]]; then
  case $resume in
    flyover|swing|escape|overlap|overlap-reverse|patrol-rewards|patrol-rewards-hollow-first|room-fast) ;;
    *) echo '--from-save requires --flyover, --swing, --escape, --overlap, --overlap-reverse, --patrol-rewards, --patrol-rewards-hollow-first or --room-fast' >&2; exit 2 ;;
  esac
  [[ ${2:-} == /* ]] || { echo '--from-save requires an absolute path' >&2; exit 2; }
  save_args=(--from-save "$2")
  shift 2
  for arg in "$@"; do
    case $arg in
      --verify|--verify=*|--from-save|--from-save=*) echo 'Use --from-save once, without --verify' >&2; exit 2 ;;
    esac
  done
fi
verify=false
if [[ ${1:-} == --verify ]]; then
  [[ $# == 2 && -d $2 ]] || { echo "usage: $0 [--meadow|--cheshire|--intro|--room|--room-fast|--flyover|--swing|--escape|--overlap|--overlap-reverse|--patrol-rewards|--patrol-rewards-hollow-first|--arena|--fog|--rematch|--boss|--lutwidge|--nod|--library|--reload] --verify LOG_DIR" >&2; exit 2; }
  logs=$2
  verify=true
else
  for arg in "$@"; do
    case $arg in
      --verify|--verify=*|--from-save|--from-save=*) echo 'Put --verify or --from-save immediately after the scenario' >&2; exit 2 ;;
    esac
  done
  logs=$(mktemp -d)
fi
opts=("$@")
echo "Opening logs: $logs"

require_line() {
  if ! grep -Fq -- "$1" "$log"; then
    echo "Missing '$1' in $log" >&2
    exit 1
  fi
}

require_value() {
  if ! awk -F'\\[CHAT\\] ' -v wanted="$1" '$2 == wanted {ok=1} END{exit !ok}' "$log"; then
    echo "Wrong or missing '$1' in $log" >&2
    exit 1
  fi
}

# Keep saved logs untouched. Assertions also accept pre-localization command output.
normalized=$(mktemp)
trap 'rm -f -- "$normalized"' EXIT

run_stage() {
  log="$logs/$1.log"
  shift
  if [[ $verify == false ]]; then
    local map=$1
    shift
    SHOT_LOG="$log" "$here/shot.sh" "$map" "${save_args[@]}" "$@" "${opts[@]}"
  else
    python3 "$here/shot_check.py" --logs "$log"
  fi
  sed -E '
    s/\[CHAT\] V([0-9]+)  .* = (-?[0-9]+)$/[CHAT] variable \1 = \2/
    s/\[CHAT\] S([0-9]+)  .* = (on|off)$/[CHAT] switch \1 = \2/
    s/\[CHAT\] .* \(item ([0-9]+)\) · (shared bag|в общей сумке) [0-9]+ → ([0-9]+) \((max|предел) 99\)$/[CHAT] BS2: item \1 x\3/
    s/\[CHAT\] Герой: актёр ([0-9]+), ур. ([0-9]+) \(опыт ([0-9]+)\), души ([0-9]+);/[CHAT] Hero: actor \1, Lv \2 (EXP \3), souls \4;/
  ' "$log" > "$normalized"
  log=$normalized
}

if [[ $resume == swing ]]; then
  if [[ $verify == false && ${#save_args[@]} == 0 ]]; then
    echo '--swing needs --from-save with a closed intro copy for both attempts' >&2
    exit 2
  fi
  start='cmd bs2 enter 51 18 33;cell 51 18 33;enemy 1;windup 1'
  for trial in stand back; do
    move='wait 4;shot'
    if [[ $trial == back ]]; then move='wait 5;back 12'; fi
    run_stage "$trial" -1 -PshotSideTick=900 "-PshotPlay=$start;$move;wait 115;shot;cmd bs2 hero;wait 10;stop"
    require_line "devShot: action 4/11 windup"
    require_line "devShot: action 11/11 stop"
    if [[ $trial == back ]]; then require_line "devShot: action 6/11 back"; fi
    python3 - "$trial" "$log" <<'PY'
from pathlib import Path
import re
import sys

trial, path = sys.argv[1:]
lines = Path(path).read_text(errors="replace").splitlines()
first = {}
for line in lines:
    match = re.search(r'devShot: swing (start|release|after) E1 (#\d+) skill=58 (.*)', line)
    if not match:
        continue
    phase, entity, fields = match.groups()
    values = dict(re.findall(r'(\w+)=(\S+)', fields))
    key = entity, values["start"]
    if not first:
        if phase != "start":
            break
        opening = key
    if key == opening:
        first[phase] = values
    if phase == "after" and key == opening:
        break
if set(first) != {"start", "release", "after"}:
    sys.exit(f"{trial}: incomplete first E1 swing")
start, release, after = first["start"], first["release"], first["after"]
damage = float(release["hp"]) - float(after["hp"])
print(f"{trial}: {start['duration']} radius={start['radius']} distance={start['distance']} -> {release['distance']} HP loss={damage:.2f}")
if start["inside"] != "true" or start["hp"] != "20.00":
    sys.exit(f"{trial}: unexpected initial state")
if trial == "stand" and (release["inside"] != "true" or damage <= 0):
    sys.exit("standing target was not hurt")
if trial == "back" and (release["inside"] != "false" or damage != 0 or float(release["distance"]) <= float(start["distance"])):
    sys.exit("retreat did not clear the swing")
PY
  done
  exit 0
fi

if [[ $resume == flyover ]]; then
  # Force a winning lottery flag on a disposable copy. The actual door still executes its own 201.
  play='cmd bs2 switch 14 off;cmd bs2 switch 457 on;cmd bs2 switch 458 off;cmd bs2 enter 52 18 7;cell 52 18 7;wait 170;look 180 0;wait 10;shot;walk 8;cell 2 70 26;wait 12;shot;wait 14;shot;wait 14;shot'
  for ((i=0; i<13; i++)); do play+=';wait 6;shot'; done
  play+=';wait 30;shot;cmd bs2 switch 458;wait 12;stop'
  run_stage flyover -1 -Pbs2Diagnostics=true -PshotSideTick=900 "-PshotPlay=$play"
  awk '
    function step(n) { if (++pos != n) bad=1 }
    /\[CHAT\] switch 457 = on$/ { step(1) }
    /\[CHAT\] switch 458 = off$/ { step(2) }
    /BS2: party to map 52 cell 18,7$/ { step(3) }
    /BS2 story: map 52 event 18 / { step(4) }
    /BS2: party to map 2 cell 70,26$/ { step(5) }
    /devShot: action .* shot at tick .* map 2 cell 70,26$/ { if (pos != 5) bad=1; frames++ }
    /\[CHAT\] switch 458 = on$/ { step(6) }
    END { exit (bad || pos != 6 || frames != 17) }
  ' "$log" || { echo "Wrong flyover transfer, frame count or completion in $log" >&2; exit 1; }
  echo 'Opening flyover events passed. Check camera markers and inspect the captured frames.'
  exit 0
fi

if [[ $resume == escape ]]; then
  # Restore a disposable copy of --intro. Wait for the real patrol before moving.
  play='cmd bs2 enter 51 38 34;map 51;wait 45;look 180 5;enemy 3;shot;walk 31;map 54;wait 75;shot;cmd bs2 story;cmd bs2 hero;wait 15;look 0 8;walk 8;map 51;wait 85;shot;cmd bs2 story;cmd bs2 hero;wait 20;stop'
  run_stage escape -1 -PshotSideTick=1150 "-PshotPlay=$play"
  # Check the whole sequence, including repeats, rather than matching isolated lines.
  awk '
    function step(n) { if (++pos != n) bad=1 }
    /BS2: party to map 51 cell 38,34$/ { step(1) }
    /BS2 story: map 51 event 15 \(/ { step(2) }
    /BS2 story: battle with troop / { if (!/troop 3 \(/) bad=1; step(3) }
    /BS2 story: escaped map / { if (!/escaped map 51 event 15 through door 20 to map 54$/) bad=1; step(4) }
    /BS2 story: map 51 event 20 \(/ { step(5) }
    /BS2: party to map 54 cell 10,19$/ { step(6) }
    /\[CHAT\] BS2: no story event runs$/ { step(pos == 6 ? 7 : 11) }
    /\[CHAT\] (Hero: actor|Герой: актёр)/ {
      if (!/(Hero: actor 3, Lv 1 \(EXP 0\), souls 1000;|Герой: актёр 3, ур. 1 \(опыт 0\), души 1000;)/) bad=1
      step(pos == 7 ? 8 : 12)
    }
    /BS2 story: map 54 event 3 \(/ { step(9) }
    /BS2: party to map 51 cell 38,30$/ { step(10) }
    END { exit (bad || pos != 12) }
  ' "$log" || { echo "Wrong escape, return or rewards in $log" >&2; exit 1; }
  echo 'Opening escape passed'
  exit 0
fi

if [[ $resume == overlap || $resume == overlap-reverse ]]; then
  # Expect a fresh disposable copy of --intro for each order.
  if [[ $resume == overlap ]]; then
    entry=33 first=1 second=4 events=14,16
    route='enemy 1;wait 30;look 180 5;wait 8;walk 23'
  else
    entry=28 first=4 second=1 events=16,14
    route='look 0 5;enemy 5;wait 12;walk 22'
  fi
  play="cmd bs2 enter 51 18 $entry;map 51;$route;enemies 1,5;wait 3;shot;wait 6;stop"
  run_stage "$resume" -1 -PshotSideTick=560 "-PshotPlay=$play"
  awk -v entry="$entry" -v first="$first" -v second="$second" -v events="$events" '
    function step(n) { if (++pos != n) bad=1 }
    /BS2: party to map / {
      if ($0 !~ ("BS2: party to map 51 cell 18," entry "$")) bad=1
      step(1)
    }
    /BS2 story: battle with troop / {
      troop = (pos == 1 ? first : second)
      if ($0 !~ ("BS2 story: battle with troop " troop " \\(")) bad=1
      step(pos == 1 ? 2 : 3)
    }
    /BS2 story: patrols active map 51 events / {
      if ($0 !~ ("BS2 story: patrols active map 51 events " events "$")) bad=1
      step(4)
    }
    /devShot: action [0-9]+\/[0-9]+ enemies at tick [0-9]+ map 51 cell / { step(5) }
    /devShot: action [0-9]+\/[0-9]+ shot at tick [0-9]+ map 51 cell / { step(6) }
    /devShot: done, closing/ { step(7) }
    /devShot: action [0-9]+\/[0-9]+ stop at tick [0-9]+ map 51 cell / { step(8) }
    END { exit (bad || pos != 8) }
  ' "$log" || { echo "Wrong patrol order, repeated battle or missing live opponents in $log" >&2; exit 1; }
  echo "Opening patrol overlap passed ($events)"
  exit 0
fi

if [[ $resume == patrol-rewards || $resume == patrol-rewards-hollow-first ]]; then
  # Both fights begin by walking. Forced damage selects which encounter resolves first.
  if [[ $resume == patrol-rewards ]]; then
    offset=-12 remaining=14 souls=1338 vials=1
  else
    offset=12 remaining=16 souls=1048 vials=0
  fi
  play="cmd bs2 enter 51 18 33;cell 51 18 33;enemy 1;wait 30;look 180 5;wait 8;walk 23;enemies 1,5;cmd execute positioned ~ ~ ~$offset run damage @e[type=bs2mc:enemy,sort=nearest,limit=1] 999 minecraft:generic;wait 7;cmd bs2 story;cmd bs2 hero;count 3;wait 7;cmd execute as @e[type=bs2mc:enemy] run damage @s 999 minecraft:generic;wait 22;cmd bs2 story;cmd bs2 hero;count 3;wait 7;cmd bs2 var 39;cmd bs2 switch 28;wait 7;shot;stop"
  run_stage "$resume" -1 -PshotSideTick=975 "-PshotPlay=$play"
  awk -F'\\[CHAT\\] ' -v remaining="$remaining" -v souls="$souls" -v vials="$vials" '
    function step(n, valid) { if (++pos != n || !valid) bad=1 }
    /BS2: party to map / { step(1, /BS2: party to map 51 cell 18,33$/) }
    /BS2 story: map 51 event [0-9]+ \(.*\) starts$/ {
      if (pos == 1) step(2, /event 14 /)
      else step(4, /event 16 /)
    }
    /BS2 story: battle with troop / {
      if (pos == 2) step(3, /troop 1 \(/)
      else step(5, /troop 4 \(/)
    }
    /BS2 story: patrols active / { step(6, /map 51 events 14,16$/) }
    /devShot: action [0-9]+\/[0-9]+ enemies at tick [0-9]+ map 51 cell / { step(7, 1) }
    $2 ~ /^(Applied 999(\.0)? damage to |Нанесено 999(\.0)? урона )/ {
      wolf = (pos == 7 ? remaining == 14 : remaining == 16)
      expected = (wolf ? "(Werewolf|Оборотень)$" : "(Headless Hollow|Безголовый полый)$")
      step(pos == 7 ? 8 : 12, $2 ~ expected)
    }
    $2 ~ /^BS2: map .* command / {
      step(9, $2 ~ ("^BS2: map 51 event " remaining " command #[0-9]+ \\(301\\) depth [0-9]+, in a battle, answered by "))
    }
    $2 == "BS2: no story event runs" { step(13, 1) }
    $2 ~ /^(Hero: actor|Герой: актёр)/ {
      total = (pos == 9 ? souls : 1386)
      expected = "^(Hero: actor 3, Lv 1 \\(EXP 0\\), souls |Герой: актёр 3, ур\\. 1 \\(опыт 0\\), души )" total ";"
      step(pos == 9 ? 10 : 14, $2 ~ expected)
    }
    $2 ~ /^BS2: item 3 / {
      count = (pos == 10 ? vials : 1)
      step(pos == 10 ? 11 : 15, $2 == "BS2: item 3 x" count)
    }
    $2 ~ /^variable 39 = / { step(16, $2 == "variable 39 = 0") }
    $2 ~ /^switch 28 = / { step(17, $2 == "switch 28 = off") }
    /devShot: action [0-9]+\/[0-9]+ shot at tick [0-9]+ map 51 cell / { step(18, 1) }
    /devShot: done, closing/ { step(19, 1) }
    /devShot: action [0-9]+\/[0-9]+ stop at tick [0-9]+ map 51 cell / { step(20, 1) }
    /^BUILD SUCCESSFUL/ { step(21, 1) }
    END { exit (bad || pos != 21) }
  ' "$log" || { echo "Wrong patrol victory order, rewards or flags in $log" >&2; exit 1; }
  echo 'Opening patrol rewards passed'
  exit 0
fi

if [[ $resume == rematch ]]; then
  # Use a fresh world and the original e22/e23. Stop on the battle, rejoin, force defeat and let CE11 complete.
  run_stage first new -PshotCmdTick=60 '-PshotCmd=gamemode adventure;bs2 enter 52 18 29;bs2 story;bs2 hero' \
    -PshotSideTick=535 '-PshotPlay=map 52;look 180 5;wait 15;walk 10;reply 0;wait 50;shot;walk 15;wait 120;shot'
  require_line 'BS2 story: battle with troop 174 '
  run_stage loss -1 -PshotCmdTick=200 '-PshotCmd=bs2 story;bs2 hero;damage @s 100 minecraft:generic' \
    -PshotSideTick=680 '-PshotPlay=map 52;look 180 5;shot;reply 0;wait 195;shot;wait 48;shot'
  require_line 'BS2 story: resuming troop 174 at map 52 event 23'
  require_line 'BS2: party to map 101 cell 21,32'
  # No pause after the choice. This used to cross the one-cell trigger during the fade of CE40.
  run_stage repeat -1 -PshotCmdTick=60 '-PshotCmd=bs2 story;bs2 var 39;bs2 switch 56;bs2 enter 52 18 29' \
    -PshotSideTick=530 '-PshotPlay=map 52;look 180 5;wait 15;shot;walk 10;reply 0;walk 55;wait 135;shot;wait 35;shot'
  require_value 'BS2: no story event runs'
  require_value 'variable 39 = 1'
  require_value 'switch 56 = off'
  for marker in 'map 52 event 22 ' 'map 52 event 23 ' 'battle with troop 174 '; do
    [[ $(grep -Fc "BS2 story: $marker" "$log") == 1 ]] || { echo "Expected exactly one $marker" >&2; exit 1; }
  done
  echo 'Boss rematch passed'
  exit 0
fi

# Continue only on a copy of the test save left by the preceding run.
if [[ $resume == lutwidge || $resume == nod ]]; then
  run_stage north -1 -PshotSideTick=635 -PshotCmdTick=560 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 switch 7;bs2 switch 56;bs2 var 11;bs2 var 4;bs2 switch 457;bs2 switch 459' \
    '-PshotPlay=map 52;look 180 5;wait 14;shot;walk 95;wait 15;shot;walk 16;wait 40;shot;map 2;wait 96;shot'
  require_line 'BS2 story: map 52 event 18 '
  require_line 'BS2: party to map 2 cell 70,26'
  require_value 'switch 56 = on'
  require_value 'variable 11 = 1'
fi
if [[ $resume == nod ]]; then
  run_stage ashes -1 -PshotSideTick=690 -PshotCmdTick=610 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 item 67 0;bs2 switch 28;bs2 switch 127;bs2 switch 128;bs2 var 11;bs2 var 39;bs2 var 29;bs2 var 30;bs2 var 31' \
    '-PshotPlay=map 2;look 180 8;wait 20;shot;hero;menu hero;wait 15;shot;pick item 67;wait 10;shot;map 101;wait 130;shot'
  require_line 'BS2: party to map 101 cell 21,32'
  require_value 'BS2: item 67 x1'
  require_value 'BS2: no story event runs'
  require_value 'switch 28 = on'
  require_value 'switch 127 = off'
  require_value 'switch 128 = off'
  require_value 'variable 39 = 0'
  require_line '[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 0;'
  run_stage nod -1 -PshotSideTick=740 -PshotCmdTick=661 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 item 67 0;bs2 switch 28;bs2 switch 174;bs2 switch 157;bs2 var 11;bs2 var 39' \
    '-PshotPlay=map 101;look 180 10;wait 18;shot;walk 12;wait 14;shot;right 12;wait 14;shot;walk 17;wait 18;shot;talk;wait 23;shot;reply 0;reply 0;reply 0;wait 22;shot;talk;reply 0;reply 0;reply 0;reply 0;wait 22;shot;talk;wait 20;shot;reply 2;reply 0;reply 0;wait 65;shot;reply 0;wait 35;shot'
  [[ $(grep -Fc 'BS2 story: map 101 event 9 ' "$log") == 3 ]] || { echo 'Missed Nod visit' >&2; exit 1; }
  require_value 'switch 174 = on'
  require_value 'switch 157 = on'
  require_value 'BS2: no story event runs'
  run_stage level -1 -PshotSideTick=1140 -PshotCmdTick=1065 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 switch 22;bs2 switch 51;bs2 switch 157;bs2 switch 172;bs2 switch 236;bs2 var 11;bs2 var 26;bs2 var 27;bs2 var 39' \
    '-PshotPlay=map 101;look 180 10;wait 25;shot;hero;menu hero;wait 13;shot;pick spirit 1;menu hero;wait 14;shot;close;wait 16;shot;back 17;wait 14;shot;left 24;wait 14;shot;walk 29;wait 14;shot;left 35;wait 14;shot;talk;wait 17;shot;reply 0;reply 0;reply 0;reply 0;wait 24;shot;talk;wait 16;shot;reply 0;menu shop;wait 16;shot;close;wait 20;shot;reply 0;reply 0;wait 40;shot;reply 0;reply 0;wait 12;shot;reply 0;reply 0;wait 30;shot;right 35;wait 14;shot;back 29;wait 14;shot;right 24;wait 14;shot;walk 17;wait 14;shot;talk;wait 15;shot;reply 0;reply 0;wait 18;shot;reply 500;wait 30;shot;reply 0;wait 42;shot'
  require_line 'BS2 story: map 101 event 5 '
  require_line 'BS2 story: map 101 event 9 '
  require_value 'variable 26 = 500'
  require_value 'variable 27 = 500'
  require_value 'switch 22 = on'
  require_value 'switch 51 = on'
  check_level() {
    require_value 'BS2: no story event runs'
    require_line '[CHAT] Hero: actor 3, Lv 4 (EXP 500), souls 0; HP 799/799,'
    require_value 'switch 157 = on'
    require_value 'switch 172 = on'
    require_value 'switch 236 = on'
    require_value 'variable 11 = 1'
    require_value 'variable 39 = 0'
  }
  check_level
  run_stage zero -1 -PshotSideTick=525 -PshotCmdTick=448 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 switch 157;bs2 switch 172;bs2 switch 236;bs2 var 11;bs2 var 26;bs2 var 27;bs2 var 39' \
    '-PshotPlay=map 101;look 180 12;wait 16;shot;talk;wait 16;shot;reply 0;reply 0;wait 45;shot;reply 0;wait 18;shot;reply 0;wait 45;shot'
  require_value 'variable 26 = 0'
  require_value 'variable 27 = 0'
  check_level
  echo 'Ashes, Nod and leveling passed'
  exit 0
fi
if [[ $resume == lutwidge ]]; then
  run_stage south -1 -PshotSideTick=485 -PshotCmdTick=395 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 switch 56;bs2 var 11;bs2 switch 457;bs2 switch 458' \
    '-PshotPlay=map 2;look 0 4;wait 14;shot;walk 8;wait 85;shot;map 52;wait 55;shot'
  require_line 'BS2 story: map 2 event 9 '
  require_line 'BS2: party to map 52 cell 18,7'
  require_value 'switch 56 = on'
  require_value 'variable 11 = 1'
  require_line '[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 6434;'
  echo 'Lutwidge round trip passed'
  exit 0
fi
if [[ $resume == library ]]; then
  run_stage library -1 -PshotSideTick=650 -PshotCmdTick=567 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 item 1 0;bs2 item 2 0;bs2 var 1;bs2 var 2;bs2 var 11;bs2 var 39;bs2 switch 51' \
    '-PshotPlay=map 101;look 0 6;wait 12;shot;walk 6;wait 12;shot;talk;wait 18;shot;talk;wait 12;look 180 5;walk 18;wait 12;shot;left 12;wait 12;shot;walk 29;wait 12;shot;left 35;wait 12;shot;look 180 6;wait 10;shot;talk;wait 30;shot'
  require_line 'map 101 cell 21,32'
  require_line 'BS2 story: map 101 event 8 '
  require_line 'BS2 story: map 101 event 5 '
  require_value 'BS2: item 1 x1'
  require_value 'BS2: item 2 x1'
  require_value 'variable 1 = 1'
  require_value 'variable 2 = 1'
  require_value 'variable 11 = 0'
  require_value 'variable 39 = 1'
  require_value 'switch 51 = off'
  run_stage gift500 -1 -PshotSideTick=585 -PshotCmdTick=526 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 switch 51;bs2 switch 236;bs2 var 11;bs2 var 39' \
    '-PshotPlay=map 101;look 180 10;wait 15;shot;talk;wait 12;shot;reply 0;reply 0;reply 0;reply 0;wait 25;talk;wait 20;shot;reply 0;menu shop;wait 16;shot;close;wait 22;shot;reply 0;reply 0;wait 44;shot;talk;reply 0;menu shop;wait 15;shot;close;wait 38;shot'
  require_value 'switch 51 = on'
  require_value 'switch 236 = on'
  require_line '[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 500;'
  run_stage rest -1 -PshotSideTick=835 -PshotCmdTick=750 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 item 3 0;bs2 item 30 0;bs2 switch 236;bs2 var 29;bs2 var 30;bs2 var 31;bs2 switch 127;bs2 switch 128' \
    '-PshotPlay=map 101;look 180 10;count 3;count 30;wait 12;shot;talk;reply 0;menu shop;wait 10;pick 0;menu shop_buy;wait 10;shot;pick 0;menu shop_buy_count;wait 12;shot;pick 0;menu shop_buy;pick 1;menu shop_buy_count;wait 12;shot;pick 0;menu shop_buy;wait 10;shot;close;menu shop;pick 1;menu shop_sell;wait 12;shot;close;menu shop;close;wait 32;shot;right 35;wait 12;shot;walk 23;wait 12;shot;right 12;wait 12;shot;talk;wait 28;shot;reply 0;wait 34;shot;talk;wait 30;shot;reply 1;wait 45;shot'
  require_line '[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 0;'
  # e16 can already have dropped a vial. Assert the change, not a particular initial bag.
  for id in 3 30; do
    awk -v id="$id" -F'\[CHAT\] BS2: item ' '
      $2 ~ ("^" id " x[0-9]+$") {split($2, a, "x"); count[++n] = a[2] + 0}
      END {exit !(n == 2 && count[2] == count[1] + 1)}
    ' "$log" || { echo "Expected one additional item $id in $log" >&2; exit 1; }
  done
  require_value 'switch 236 = on'
  require_line 'BS2 story: map 101 event 2 '
  require_value 'variable 29 = 21'
  require_value 'variable 30 = 21'
  require_value 'variable 31 = 101'
  require_value 'switch 127 = on'
  require_value 'switch 128 = on'
  run_stage travel -1 -PshotSideTick=715 -PshotCmdTick=636 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 switch 127;bs2 switch 128;bs2 var 29;bs2 var 30;bs2 var 31' \
    '-PshotPlay=map 101;look 180 10;wait 18;shot;talk;reply 0;wait 20;shot;travel cancel;wait 30;shot;talk;reply 0;wait 24;shot;travel down;wait 15;shot;travel go;wait 140;shot;map 1;wait 38;shot'
  [[ $(grep -Fc 'BS2 story: map 101 event 2 ' "$log") == 2 ]] || { echo 'Missed cancellation' >&2; exit 1; }
  require_line 'BS2: party to map 1 cell 20,59'
  require_value 'variable 29 = 20'
  require_value 'variable 30 = 59'
  require_value 'variable 31 = 1'
  require_value 'BS2: no story event runs'
  echo 'Library and bonfire travel passed'
  exit 0
fi

if [[ $resume == arena ]]; then
  run_stage approach -1 -PshotSideTick=480 \
    '-PshotPlay=map 51;look 180 4;left 64;wait 14;shot;walk 50;wait 14;shot;look 180 0;wait 15;shot'
  require_line 'map 51 cell 29,60'
  require_line 'map 51 cell 18,52'

  check_fight() {
    require_line "BS2 story: map 51 event $1 "
    require_line 'devShot: duel ended after '
    require_line "[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls $2;"
    require_value 'switch 28 = off'
    require_value 'variable 39 = 0'
  }
  run_stage e13 -1 -PshotSideTick=740 -PshotCmdTick=670 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 switch 28;bs2 var 39;bs2 var 31' \
    '-PshotPlay=map 51;look 180 4;walk 27;wait 15;shot;duel 1;wait 50;shot'
  check_fight 13 1048
  run_stage e14 -1 -PshotSideTick=785 -PshotCmdTick=701 '-PshotCmd=bs2 story;bs2 hero;bs2 switch 28;bs2 var 39' \
    '-PshotPlay=map 51;look 180 4;wait 10;shot;walk 79;wait 22;shot;duel 1;wait 30;shot;look 180 3;wait 28;shot'
  check_fight 14 1096
  run_stage e16 -1 -PshotSideTick=795 -PshotCmdTick=720 '-PshotCmd=bs2 story;bs2 hero;bs2 switch 28;bs2 var 39' \
    '-PshotPlay=map 51;look 180 3;walk 26;wait 24;shot;duel 5;wait 30;shot;look 180 3;wait 25;shot'
  check_fight 16 1434
  run_stage gates -1 -PshotSideTick=790 -PshotCmdTick=722 '-PshotCmd=bs2 story;bs2 hero;bs2 switch 29;bs2 switch 56;bs2 var 11' \
    '-PshotPlay=map 51;look 180 5;right 2;wait 12;shot;walk 64;wait 14;shot;talk;wait 65;shot;look 180 5;wait 5;talk;wait 65;shot;look 180 5;wait 5;talk;wait 65;shot;look 180 5;wait 5;talk;map 52;wait 88;shot'
  for id in 30 31 32 33; do
    require_line "BS2 story: map 51 event $id "
  done
  require_line 'BS2: party to map 52 cell 18,39'
  require_value 'switch 29 = on'
  require_value 'switch 56 = off'
  require_value 'variable 11 = 0'
  echo 'Arena approach passed'
  exit 0
fi
if [[ $resume == fog ]]; then
  run_stage fog -1 -PshotSideTick=690 -PshotCmdTick=602 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 switch 29;bs2 switch 56;bs2 var 11' \
    '-PshotPlay=map 52;look 180 6;walk 58;wait 10;shot;walk 9;reply 1;wait 45;shot;walk 10;reply 1;wait 34;shot;walk 10;reply 1;wait 45;shot;walk 10;reply 1;wait 45;shot'
  # An immediate refusal can race the position packet. Inspect the next settled frame, not the reply tick.
  awk '
    /devShot: action .* walk at tick .* map 52 cell 18,29$/ { steps++ }
    /BS2 story: map 52 event 22 / { if (++prompts != steps) exit 1 }
    /devShot: action .* reply at tick/ { replies++ }
    /devShot: action .* shot at tick .* map 52 cell 18,29$/ { if (replies == shots) shots++ }
    END { if (steps != 4 || prompts != 4 || replies != 4 || shots != 5) exit 1 }
  ' "$log" || { echo 'Unexpected movement or repeated fog prompt' >&2; exit 1; }
  require_value 'BS2: no story event runs'
  require_value 'switch 29 = on'
  require_value 'switch 56 = off'
  require_value 'variable 11 = 0'
  echo 'Fog refusals passed'
  exit 0
fi
if [[ $resume == boss ]]; then
  run_stage encounter -1 -PshotSideTick=8650 -PshotCmdTick=1000 '-PshotCmd=bs2 story;bs2 hero;bs2 switch 29;bs2 switch 56;bs2 var 11' \
    '-PshotPlay=map 52;look 180 6;cmd bs2 god off;walkprompt 70;shot;reply 0;wait 50;shot;walk 16;wait 90;shot;wait 36;shot;duel 185;prompt;wait 4;shot;stop'
  require_line 'map 52 cell 18,39'
  require_line 'BS2 story: map 52 event 22 '
  require_line 'BS2 story: map 52 event 23 '
  require_line 'devShot: duel enemy 185 hp '
  require_line 'BS2 story: troop command 336 on member 0 ([0, 184])'
  require_line 'BS2 story: troop command 334 on member 0 ([-1])'
  require_line 'BS2 story: troop command 339 on member 0 ([0, 0, 52, -1])'
  require_line 'devShot: duel enemy 184 hp '
  require_line 'devShot: duel ended after '
  run_stage outcome -1 -PshotSideTick=560 \
    '-PshotPlay=map 52;look 180 4;prompt;shot;reply 0;wait 100;shot;cmd bs2 story;cmd bs2 hero;cmd bs2 switch 7;cmd bs2 switch 28;cmd bs2 switch 56;cmd bs2 var 11;cmd bs2 var 39;cmd bs2 item 49 0;cmd bs2 item 273 0'
  if grep -Fq 'BS2: party to map 101 ' "$log"; then
    echo 'The hero lost. Restore a copy from the arena entrance to retry.' >&2
    exit 1
  fi
  require_line 'BS2 story: resuming outcome of troop 174 at '
  require_value 'BS2: no story event runs'
  require_value 'switch 7 = off'
  require_value 'switch 28 = off'
  require_value 'switch 56 = on'
  require_line '[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 6434;'
  require_value 'variable 11 = 1'
  require_value 'variable 39 = 0'
  require_value 'BS2: item 49 x1'
  require_value 'BS2: item 273 x1'
  echo 'Boss victory persisted'
  exit 0
fi

origin='map 7;reply 0;name Алиса;wait 10;shot;reply 0;name Эдгар;reply 1;name Генри;reply 0;reply 0;reply 0;reply 0;wait 25;shot;reply 0;wait 35;look 135 6;walk 11;wait 12;shot;talk;reply 0;reply 0'
to_meadow='reply 0;reply 1;reply 0;reply 0;reply 0;reply 0;reply 0;map 110;wait 45;shot'
if [[ $reload == true ]]; then
  run_stage grant new -PshotSideTick=720 -PshotCmdTick=50 \
    '-PshotCmd=gamemode adventure;bs2 newgame' "-PshotPlay=$origin;wait 6;shot;stop"
  require_line 'BS2 story: map 7 event 4 '
  require_line 'stop at tick'
  run_stage skip -1 -PshotSideTick=500 -PshotCmdTick=192 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 switch 102' \
    "-PshotPlay=map 7;$to_meadow;reply 0;reply 0;reply 0;wait 4;stop"
  require_line 'BS2 story: resuming prologue at map 7 event 4 command #17 '
  require_line '[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 1000;'
  require_value 'switch 102 = on'
  require_line 'stop at tick'
  run_stage room -1 -PshotSideTick=350 -PshotCmdTick=247 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 item 67 0;bs2 switch 18;bs2 var 29;bs2 var 30;bs2 var 31;bs2 var 38;bs2 var 8' \
    '-PshotPlay=map 1;wait 85;shot'
  require_line 'BS2 story: resuming prologue at map 110 event 8 command #20 '
  require_line 'BS2: party to map 1 cell 20,60'
  require_line '[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 1000;'
  require_value 'BS2: item 67 x1'
  require_value 'switch 18 = on'
  require_value 'variable 8 = 1'
  require_value 'variable 29 = 20'
  require_value 'variable 30 = 60'
  require_value 'variable 31 = 1'
  require_value 'variable 38 = 100'
  echo 'Prologue reload checks passed'
  exit 0
fi

if [[ $resume != room && $resume != room-fast ]]; then
  intro="$origin;$to_meadow;"
  if [[ $meadow == true ]]; then
    intro+='reply 1;reply 0;reply 0;reply 0;reply 0;reply 0;wait 15;shot;reply 0;reply 0;reply 0;reply 0;reply 0;reply 0;reply 0;reply 0;reply 0;reply 1;reply 0;reply 0;reply 0;reply 0;reply 0;wait 260;shot;look 0 6;walk 3;map 97;wait 40;shot;look 90 10;walk 32;wait 20;shot;map 98;wait 35;shot;look 90 10;walk 6;map 99;wait 39;shot;wait 12;shot;wait 13;shot;wait 85;shot;reply 0;reply 0;reply 0;map 1;wait 100;shot'
    deadline=2260
  else
    intro+='reply 0;reply 0;reply 0;map 1;wait 100;shot'
    deadline=1460
  fi
  run_stage intro new "-PshotSideTick=$deadline" -PshotCmdTick=50 \
    '-PshotCmd=gamemode adventure;bs2 newgame' "-PshotPlay=$intro"
  if [[ $meadow == true ]]; then
    require_line 'BS2: party to map 97 cell 15,13'
    require_line 'BS2 story: map 97 region 10 runs common event 71'
    require_line 'BS2: party to map 98 cell 11,13'
    require_line 'BS2 story: map 98 region 10 runs common event 71'
    require_line 'BS2: party to map 99 cell 11,13'
    require_line 'BS2 story: map 99 event 2 '
  fi
  require_line 'BS2 story: map 185 event 1 '
  require_line 'BS2 story: map 7 event 4 '
  require_line 'BS2 story: map 110 event 8 '
  require_line 'BS2: party to map 1 cell 20,60'
  if [[ $resume == intro ]]; then
    echo 'Opening intro passed'
    exit 0
  fi
fi

door_cmd='bs2 story;bs2 hero;bs2 var 6;bs2 var 38;bs2 switch 27'
door_play='map 1;look 180 5;walk 58;wait 6;shot;confirm;wait 12;talk;confirm;wait 12;talk;confirm;look -71 -12;wait 15;shot;wait 5;shot;wait 5;shot;wait 4;shot;wait 4;shot;wait 5;shot;wait 5;shot;wait 4;shot;wait 18;shot'
search_cmd='bs2 story;bs2 var 38;bs2 item 68 0;bs2 switch 27'
search_play='map 1;look -65 8;wait 10;shot;walk 16;wait 12;look -65 60;wait 6;shot;talk;reply 1;wait 10;talk;reply 0;reply 0;wait 25;shot;talk;reply 0;reply 0;wait 15;shot'
unlock_cmd='bs2 story;bs2 var 38;bs2 item 68 0;bs2 switch 515'
unlock_play='map 1;look 109 5;walk 15;wait 14;look 180 5;wait 5;shot;talk;wait 105;shot'

if [[ $resume == room-fast ]]; then
  # Each shared play starts with its map guard. Sample state before the next
  # guard, allowing the server replies to arrive while the player stands still.
  play="$door_play;wait 45;cmd ${door_cmd//;/;cmd };wait 30"
  play+=";$search_play;wait 30;cmd ${search_cmd//;/;cmd };wait 30"
  play+=";$unlock_play;cmd ${unlock_cmd//;/;cmd };wait 30;stop"
  run_stage room -1 -PshotSideTick=1150 "-PshotPlay=$play"
  parts=$(mktemp -d)
  trap 'rm -f -- "$normalized" "$parts/door.log" "$parts/search.log" "$parts/unlock.log"; rmdir -- "$parts"' EXIT
  awk -v dir="$parts" '
    BEGIN {split("door search unlock", name, " ")}
    /devShot: action [0-9]+\/[0-9]+ map at tick [0-9]+ map 1 cell / {
      if (++stage > 3) exit 1
      file = dir "/" name[stage] ".log"
    }
    stage {print >file}
    END {if (stage != 3) exit 1}
  ' "$log" || { echo "Expected three map 1 stages in $log" >&2; exit 1; }
fi

room_stage() {
  if [[ $resume == room-fast ]]; then
    log="$parts/$1.log"
  else
    run_stage "$1" -1 "-PshotSideTick=$2" "-PshotCmdTick=$3" "-PshotCmd=$4" "-PshotPlay=$5"
  fi
}

require_key_count() {
  require_value "BS2: item 68 x$1"
  [[ $(grep -Fc '[CHAT] BS2: item 68 x' "$log") == 1 ]] || { echo "Ambiguous key count in $log" >&2; exit 1; }
}

room_stage door 570 486 "$door_cmd" "$door_play"
require_line '[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 1000;'
require_value 'variable 6 = 2'
require_value 'variable 38 = 100'
require_value 'switch 27 = on'
[[ $(grep -Fc 'BS2 story: map 1 event 6 ' "$log") == 3 ]] || { echo 'Expected three door attempts' >&2; exit 1; }

room_stage search 460 410 "$search_cmd" "$search_play"
require_key_count 1
require_value 'variable 38 = 101'
[[ $(grep -Fc 'BS2 story: map 1 event 9 ' "$log") == 3 ]] || { echo 'Expected three interactions with event 9' >&2; exit 1; }

room_stage unlock 420 375 "$unlock_cmd" "$unlock_play"
[[ $(grep -Fc 'BS2: party to map 1 cell 15,43' "$log") == 1 ]] || { echo 'Expected one door transfer' >&2; exit 1; }
require_key_count 0
require_value 'variable 38 = 101'
require_value 'switch 515 = on'

if [[ $cheshire == true ]]; then
  run_stage stairs -1 -PshotSideTick=885 -PshotCmdTick=805 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 var 38;bs2 switch 107' \
    '-PshotPlay=map 1;look -90 6;walk 58;wait 12;shot;look 180 0;walk 52;wait 12;shot;look 90 6;walk 58;wait 12;shot;look 180 0;walk 64;wait 12;shot;look -90 6;walk 58;wait 12;shot;look 180 5;wait 5;talk;map 51;wait 65;shot'
  for id in 35 34 37 36 85; do
    require_line "BS2 story: map 1 event $id "
  done
  require_line 'BS2: party to map 51 cell 54,63'
  require_value 'switch 107 = off'
  require_value 'variable 38 = 101'

  run_stage gift -1 -PshotSideTick=715 -PshotCmdTick=650 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 item 49 0;bs2 switch 107;bs2 switch 108;bs2 switch 109' \
    '-PshotPlay=map 51;look 180 6;walk 12;wait 12;look 90 6;walk 145;wait 12;shot;look 180 -22;walk 5;wait 20;shot;talk;reply 0;reply 0;reply 0;reply 0;reply 0;wait 45;shot;left 12;wait 25;shot;right 12;wait 16;shot;talk;reply 0;reply 5;wait 25;shot'
  require_line 'BS2 story: map 51 event 94 '
  require_line 'BS2 story: map 51 event 96 '
  [[ $(grep -Fc 'BS2 story: map 51 event 95 ' "$log") == 2 ]] || { echo 'Expected two conversations with Cheshire' >&2; exit 1; }
  for id in 107 108 109; do
    require_value "switch $id = on"
  done
  require_value 'BS2: item 49 x1'

  run_stage revisit -1 -PshotSideTick=330 -PshotCmdTick=270 \
    '-PshotCmd=bs2 story;bs2 hero;bs2 item 49 0;bs2 switch 7;bs2 switch 109' \
    '-PshotPlay=map 51;look 180 -22;wait 10;shot;talk;wait 15;shot;reply 2;wait 28;shot'
  require_line 'BS2 story: map 51 event 95 '
  require_value 'switch 7 = off'
  require_value 'switch 109 = on'
  require_value 'BS2: item 49 x1'
  require_value 'BS2: no story event runs'
fi
echo 'Opening checks passed'
