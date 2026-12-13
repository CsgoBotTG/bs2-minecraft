#!/usr/bin/env bash
# Adventure from newgame through the locked door. Four client launches in a disposable world.
# Use --reload for three launches interrupted at two prologue rewards/transfers.
# Keep screenshots, saves and logs local. See docs/CODEX-CLOUD.md.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
meadow=false
reload=false
case ${1:-} in
  --meadow) meadow=true; shift ;;
  --reload) reload=true; shift ;;
esac
verify=false
if [[ ${1:-} == --verify ]]; then
  [[ $# == 2 && -d $2 ]] || { echo "usage: $0 [--meadow|--reload] --verify LOG_DIR" >&2; exit 2; }
  logs=$2
  verify=true
else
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

run_stage() {
  log="$logs/$1.log"
  shift
  if [[ $verify == false ]]; then
    SHOT_LOG="$log" "$here/shot.sh" "$@" "${opts[@]}"
  fi
  require_line 'devShot: done, closing'
  require_line 'BUILD SUCCESSFUL'
}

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

intro="$origin;$to_meadow;"
if [[ $meadow == true ]]; then
  intro+='reply 1;reply 0;reply 0;reply 0;reply 0;reply 0;wait 15;shot;reply 0;reply 0;reply 0;reply 0;reply 0;reply 0;reply 0;reply 0;reply 0;reply 1;reply 0;reply 0;reply 0;reply 0;reply 0;wait 260;shot;look 0 6;walk 3;map 97;wait 40;shot;look 90 10;walk 32;wait 20;shot;map 98;wait 35;shot;look 90 10;walk 6;map 99;wait 110;shot;reply 0;reply 0;reply 0;map 1;wait 100;shot'
  deadline=2200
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

run_stage door -1 -PshotSideTick=570 -PshotCmdTick=486 \
  '-PshotCmd=bs2 story;bs2 hero;bs2 var 6;bs2 var 38;bs2 switch 27' \
  '-PshotPlay=map 1;look 180 5;walk 58;wait 6;shot;reply 0;wait 12;talk;reply 0;wait 12;talk;reply 0;look -112 0;wait 18;shot;wait 60;shot'
require_line '[CHAT] Hero: actor 3, Lv 1 (EXP 0), souls 1000;'
require_value 'variable 6 = 2'
require_value 'variable 38 = 100'
require_value 'switch 27 = on'
[[ $(grep -Fc 'BS2 story: map 1 event 6 ' "$log") == 3 ]] || { echo 'Expected three door attempts' >&2; exit 1; }

run_stage search -1 -PshotSideTick=460 -PshotCmdTick=410 \
  '-PshotCmd=bs2 story;bs2 var 38;bs2 item 68 0;bs2 switch 27' \
  '-PshotPlay=map 1;look -65 8;wait 10;shot;walk 16;wait 12;look -65 15;shot;talk;reply 1;wait 10;talk;reply 0;reply 0;wait 25;shot;talk;reply 0;reply 0;wait 15;shot'
require_value 'BS2: item 68 x1'
require_value 'variable 38 = 101'
[[ $(grep -Fc 'BS2 story: map 1 event 9 ' "$log") == 3 ]] || { echo 'Expected three interactions with event 9' >&2; exit 1; }

run_stage unlock -1 -PshotSideTick=420 -PshotCmdTick=375 \
  '-PshotCmd=bs2 story;bs2 var 38;bs2 item 68 0;bs2 switch 515' \
  '-PshotPlay=map 1;look 109 5;walk 15;wait 14;look 180 5;wait 5;shot;talk;wait 105;shot'
require_line 'BS2: party to map 1 cell 15,43'
require_value 'BS2: item 68 x0'
require_value 'variable 38 = 101'
require_value 'switch 515 = on'
echo 'Opening checks passed'
