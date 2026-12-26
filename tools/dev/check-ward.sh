#!/bin/bash
# Collision and story test, with god mode. All transfers after the first one are map events.
set -eu
cd "$(dirname "$0")/../.."
mode=ward
if [[ ${1:-} == --cottage ]]; then mode=cottage; shift; fi
verify_ward() {
    python3 - "$1" "$mode" <<'PY'
import re
import sys
from pathlib import Path

log = Path(sys.argv[1]).read_text(encoding="utf-8", errors="replace")
route = re.findall(r"BS2: party to map (\d+) cell (\d+,\d+)", log)
expected = [('66','21,43'),('67','53,23'),('66','40,34'),('68','10,9'),
            ('69','5,18'),('67','148,23'),('68','40,28'),('20','19,41')]
def flag(name, value):
    return rf"\[CHAT\] {name} .* = {value}$"

def event(m, n):
    return rf"BS2 story: map {m} event {n} .*starts$"

patterns = [event(66,24), flag('S84','off'), flag('V11',0), event(67,21),
                flag('S84','on'), flag('S42','on'), flag('S34','on'), flag('V11',0),
                event(67,7), r"BS2 story: map 66 event 46 (?:.*starts|during pursuit)$",
                flag('S225','on'), event(66,25), event(68,2), event(69,10), event(67,34),
                flag('V38',100), flag('S224','off'), event(68,6), r"stop at tick \d+ map 20 cell 19,41$"]
if sys.argv[2] == "cottage":
    expected = [('68','40,29'), ('20','19,41'), ('21','9,29'), ('20','17,25'),
                ('67','148,23'), ('68','40,28'),
                ('70','14,28'), ('67','148,23'), ('68','40,28'), ('70','14,28')]
    patterns = [flag('V38',100), flag('S224','off'), event(68,6), r"walkto at tick \d+ map 20 cell 17,26$",
                event(20,8), event(21,2), event(20,2), event(67,34), flag('V38',99), flag('S224','off'), event(68,6),
                event(70,3), event(67,34), flag('V38',100), flag('S224','on'), event(68,6),
                r"stop at tick \d+ map 70 cell 14,15$"]
if route != expected:
    raise SystemExit(f"Unexpected ward route: {route}")

cursor = 0
for pattern in patterns:
    found = re.compile(pattern, re.MULTILINE).search(log,cursor)
    if not found:
        raise SystemExit(f"Missing ward checkpoint in order: {pattern}")
    cursor = found.end()
if sys.argv[2] == "cottage":
    print("Cottage route passed: house, SEN 99 ruins, SEN 100 with switch 224")
else:
    print('Ward route passed: lever, return, apparitions, both wall corridors and house')
PY
}

if [[ ${1:-} == --verify ]]; then
    [[ $# == 2 ]] || { echo "usage: $0 [--cottage] --verify LOG" >&2; exit 2; }
    python3 tools/dev/shot_check.py --logs "$2"
    verify_ward "$2"
    exit 0
fi

if [[ $mode == cottage ]]; then
    p='map 68;wait 155;'
    visit() {
        p+="look 180 0;wait 16;cmd bs2 var 38;cmd bs2 switch 224;shot;talk;map $1;wait 150;look 180 -7;wait 18;shot;"
    }
    leave() {
        p+='look 0 0;wait 12;walk 12;map 67;wait 140;shot;look 0 0;wait 10;walk 12;map 68;wait 155;walkto 68 40 29;wait 8;'
    }
    visit 20
    p+='walkto 20 19 38;wait 9;walkto 20 17 38;wait 10;look 180 -8;wait 14;shot;walkto 20 17 31;wait 9;look -90 4;wait 12;shot;look 180 -16;wait 15;shot;walkto 20 17 26;wait 15;look 180 0;wait 10;shot;'
    p+='talk;map 21;wait 155;look 180 -5;wait 16;shot;look 0 0;wait 12;walk 12;map 20;wait 155;shot;'
    p+='walkto 20 17 38;wait 10;walkto 20 19 38;wait 10;walkto 20 19 41;wait 10;'
    leave
    p+='cmd bs2 sen 99;wait 15;'
    visit 70
    leave
    p+='cmd bs2 sen 100;cmd bs2 switch 224 on;wait 15;'
    visit 70
    p+='walkto 70 14 21;wait 10;look 180 -6;wait 15;shot;walkto 70 14 15;wait 14;look 180 4;wait 14;shot;cmd bs2 story;wait 14;shot;stop'
    tools/dev/shot.sh new -PshotSideTick=3400 -PshotCmdTick=60 \
        '-PshotCmd=gamemode adventure;bs2 god on;bs2 sen 100;bs2 enter 68 40 29' "-PshotPlay=$p" "$@"
    verify_ward "${SHOT_LOG:-$PWD/mod/run/bs2mc-shot.log}"
    exit 0
fi

play='map 66;wait 155;look 180 0;wait 12;shot;'
path() {
    local m=$1
    shift
    while (( $# )); do
        play+="walkto $m $1 $2;wait 8;"
        shift 2
    done
}
north() { play+='look 180 0;wait 12;shot;'; }
door() { north; play+="talk;map $1;wait 155;shot;"; }

path 66 21 30 23 30 23 19
play+='look -90 2;wait 10;shot;'
path 66 52 19
play+='look 0 3;wait 10;shot;'
path 66 52 35 40 35
door 67
# Walk around the screen, flip the switch and leave over the touch cell.
path 67 53 21 55 21 55 12 53 12 53 8
north
play+='cmd bs2 switch 84;cmd bs2 var 11;talk;wait 30;shot;reply 0;wait 85;shot;'
play+='cmd bs2 switch 84;cmd bs2 switch 42;cmd bs2 switch 34;cmd bs2 var 11;wait 16;'
path 67 53 12 55 12 55 21 53 21 53 23
play+='look 0 0;wait 10;walk 15;map 66;wait 155;'
path 66 40 35 52 35
north
path 66 52 19 57 19 57 13
north
path 66 57 10
play+='wait 25;cmd bs2 switch 225;shot;'
path 66 57 7
door 68
play+='look -90 0;wait 12;shot;'
path 68 40 9 40 10
door 69
path 69 12 18 12 9
play+='shot;'
path 69 20 9 20 17
play+='shot;'
path 69 42 17 42 6
door 67
play+='look 0 0;wait 12;shot;walk 12;map 68;wait 140;shot;'
path 68 40 29
play+='cmd bs2 var 38;cmd bs2 switch 224;'
door 20
play+='cmd bs2 story;wait 15;shot;stop'

tools/dev/shot.sh new -PshotSideTick=5800 -PshotCmdTick=60 \
    '-PshotCmd=gamemode adventure;bs2 god on;bs2 sen 100;bs2 switch 14 on;bs2 enter 66 21 43' "-PshotPlay=$play" "$@"
verify_ward "${SHOT_LOG:-$PWD/mod/run/bs2mc-shot.log}"
