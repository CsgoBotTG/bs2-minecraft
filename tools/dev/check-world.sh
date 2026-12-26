#!/bin/bash
# Spectator views by default. The sea route uses Adventure with god mode. No balance check.
set -eu
cd "$(dirname "$0")/../.."
profile=${1:-}
case $profile in
    sea) points=(26,7,38 28,22,13 117,48,52 118,33,9) ;;
    coast) points=(26,7,38,180,-9 201,7,38,90,4 37,9,47,90,3 25,13,14,0,-6 13,21,27,90,-9
        33,36,23,180,-13 35,3,7,180,-22 46,14,21,180,-14 57,15,34,180,-15 9,19,64,180,-16
        38,62,39,180,-9 64,2,14,-90,-9) ;;
    rooms) points=(117,48,52,90,-5 118,19,14,90,-12 139,72,5,0,-12 141,12,35,180,-9 304,15,44,180,-10
        77,6,5,-90,-12 80,15,28,180,-10 61,21,40,180,-12 106,12,21,180,-12 138,14,28,180,-11
        168,7,48,180,-13 27,13,18,180,-13) ;;
    towers) points=(41,15,35,180,-9 75,16,68,180,-9 36,11,33,180,-9 135,14,33,180,-9
        96,37,16,90,-12 157,14,62,180,-9 158,9,28,0,-12 347,29,46,180,-12 409,16,24,180,-12
        410,27,63,180,-12 336,48,498,180,-9 343,19,38,180,-9) ;;
    snow) points=(331,29,11,90,-12 332,1,21,-90,-9 333,27,11,90,-12 334,15,35,180,-12 335,19,4,0,-12
        336,48,498,180,-9 338,2,7,-90,-12 340,30,47,90,-12 343,19,38,180,-9 344,28,14,90,-9
        342,22,1,0,-9 339,11,18,180,-9) ;;
    *) echo "usage: $0 coast|rooms|snow|towers|sea [--only MAP] [--verify LOG | Gradle options]" >&2; exit 2 ;;
esac
shift
if [[ ${1:-} == --only ]]; then
    [[ $profile != sea ]] || { echo "sea is a continuous route" >&2; exit 2; }
    selected=()
    for point in "${points[@]}"; do
        if [[ ${point%%,*} == "${2:-}" ]]; then selected+=("$point"); fi
    done
    [[ ${#selected[@]} == 1 ]] || { echo "unknown map in profile" >&2; exit 2; }
    points=("${selected[@]}")
    shift 2
fi
if [[ ${1:-} == --verify ]]; then
    [[ $# == 2 ]] || { echo 'expected one log file' >&2; exit 2; }
    log=$2
else
    if [[ $profile == sea ]]; then
        start='gamemode adventure;bs2 god on;bs2 enter 26 7 38'
        play='map 26;wait 155;look 90 5;wait 14;shot;talk;map 28;wait 150;look 90 2;wait 12;shot;'
        play+='walkto 28 21 14;wait 9;walkto 28 1 14;wait 10;look 90 0;wait 8;walk 12;map 117;wait 160;look 90 -7;wait 15;shot;'
        for point in '46 53' '38 53' '38 55' '35 55' '34 56' '30 56' '29 58' '1 58'; do
            case $point in
                '46 53'|'29 58') delay=8 ;;
                '1 58') delay=10 ;;
                *) delay=9 ;;
            esac
            play+="walkto 117 $point;wait $delay;"
        done
        play+='look 90 0;wait 10;walk 12;map 118;wait 155;look 90 -4;wait 10;shot;'
    else
        play=
        for point in "${points[@]}"; do
            IFS=, read -r map x y yaw pitch <<<"$point"
            if [[ -z "$play" ]]; then
                start="gamemode spectator;bs2 enter $map $x $y"
            else
                play+="cmd bs2 enter $map $x $y;"
            fi
            play+="map $map;wait 144;look $yaw $pitch;wait 21;shot;"
        done
    fi
    log=${SHOT_LOG:-$PWD/mod/run/bs2mc-shot.log}
    tools/dev/shot.sh new -PshotSideTick=2600 -PshotCmdTick=60 "-PshotCmd=$start" "-PshotPlay=${play}stop" "$@"
fi
python3 tools/dev/shot_check.py --logs "$log"
python3 - "$log" "$profile" "${points[@]}" <<'PY'
import re
import sys
from pathlib import Path

text = Path(sys.argv[1]).read_text(encoding="utf-8", errors="replace")
expected = [tuple(point.split(",")[:3]) for point in sys.argv[3:]]
shots = re.findall(r"devShot: action \d+/\d+ shot at tick \d+ map (\d+) cell (\d+),(\d+)", text)
if shots != expected:
    raise SystemExit(f"expected shots at {expected}, got {shots}")
saved = sorted(map(int, re.findall(r"devShot: step_(\d+) -> .*bs2mc_step_\1\.png", text)))
steps = list(range(4, 6*len(expected), 6))
if sys.argv[2] == "sea":
    steps = [4,10,22,46]
    entries = re.findall(r"BS2: party to map (\d+) cell (\d+),(\d+)", text)
    if entries != expected:
        raise SystemExit(f"unexpected sea transfers {entries}")
    for m, event in [(26,4), (28,78), (117,6)]:
        if not re.search(rf"BS2 story: map {m} event {event} .*starts", text):
            raise SystemExit(f"missing transfer {m}/e{event}")
if saved != steps:
    raise SystemExit(f"missing or duplicate screenshot saves, got steps {saved}")
if re.search(r"Could not load panorama|missing map pictures", text):
    raise SystemExit("inspect missing map resources")
for step, (m,x,y) in zip(saved, shots):
    print(f"bs2mc_step_{step}.png  map {m}  cell {x},{y}")
PY
