#!/bin/bash
# Geometry and event regression, not a balance run. Uses an isolated DevShot save.
set -eu
verify_route() {
    awk '
        /BS2: party to map 4 cell 49,3$/ { step = 1 }
        step == 1 && /BS2: party to map 6 cell 37,73$/ { step++ }
        step == 2 && /map 6 event 3 .* starts$/ { step++ }
        /\[CHAT\] (Used|Использовано) Мастер-ключ ×/ {
            keys++
            if (step == 3 && /×1$/) step++
        }
        step == 4 && /walkto at tick .* map 6 cell 5,48$/ { step++ }
        step == 5 && /walkto at tick .* map 6 cell 59,48$/ { step++ }
        step == 6 && /map 6 event 12 .* starts$/ { step++ }
        step == 7 && /BS2: party to map 8 cell 36,71$/ { step++ }
        step == 8 && /\[CHAT\] V11 .* = 1$/ { step++ }
        END {
            if (step != 9 || keys != 1) {
                printf "Park route failed at step %d/9, key messages: %d\n", step+1, keys > "/dev/stderr"
                exit 1
            }
        }
    ' "$1"
    echo "Park route passed: 4 -> 6 -> 8, one key, V11=1"
}
if [[ ${1:-} == --verify ]]; then
    [[ $# == 2 ]] || { echo "usage: $0 --verify LOG" >&2; exit 2; }
    python3 "$(dirname "$0")/shot_check.py" --logs "$2"
    verify_route "$2"
    exit 0
fi
cd "$(dirname "$0")/../.."
play='map 4;wait 148;look 180 -4;wait 15;shot;walk 32;map 6;wait 135;shot;'
play+='cmd bs2 god off;cmd bs2 item 47 2;look 180 0;walk 8;wait 15;talk;wait 60;shot;cmd bs2 god on;'
# The short leg from (5,48) to (59,48) goes west across the horizontal seam.
for point in '37 68' '36 68' '36 58' '5 58' '5 48' '59 48' '59 39' '42 39' '42 32' '26 32' '26 8' '39 8' '39 1'; do
    play+="walkto 6 $point;wait 7;"
    case "$point" in '5 58'|'59 48'|'42 39'|'39 8') play+='shot;';; esac
done
play+='look 180 0;wait 12;shot;walk 17;map 8;wait 160;shot;cmd bs2 var 11;wait 16;shot;stop'
tools/dev/shot.sh new -PshotSideTick=2900 -PshotCmdTick=60 \
    '-PshotCmd=gamemode adventure;bs2 god on;bs2 sen 100;bs2 enter 4 49 3' "-PshotPlay=$play" "$@"
verify_route "${SHOT_LOG:-$PWD/mod/run/bs2mc-shot.log}"
