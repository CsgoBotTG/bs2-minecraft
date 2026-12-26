#!/bin/bash
# A screenshot of the mod in a running client, without a monitor (Linux: Xvfb + Mesa software OpenGL) - for checking
# a change by eye. Needs the world mod/run/gametestserver/gametestworld (made by ./gradlew runGameTestServer once).
#
#   tools/dev/shot.sh MAP [gradle -P options]   ->  mod/run/screenshots/bs2mc_front.png (the map from above)
#                                                   mod/run/screenshots/bs2mc_side.png  (from where the party stands)
#   tools/dev/shot.sh new [gradle options]   starts a fresh template without staging (use -PshotCmd for /bs2 newgame)
#   tools/dev/shot.sh -1 [gradle -P options]    reopens the existing bs2shot save without copying the template
#   tools/dev/shot.sh -1 --from-save /absolute/path [gradle -P options] installs a copy of a closed save
# A fresh run moves any existing bs2shot to a backup under mod/run/saves/ before installing the template.
# Options (mod/build.gradle, runClientShot; read by dev/DevShotClient):
#   -PshotSize=640x480                           request a window size for layout checks (verify the PNG dimensions)
#   -PshotAt=x,y,z -PshotYaw=180 -PshotPitch=30   where the side shot looks from (blocks from the map's corner)
#   -PshotAt=cell:X,Y                             or onto the map's cell X,Y at tick 150 (a step: touch events fire)
#   -PshotTalk=1                                  press the examine key (R) at tick 170: a message window in the shot
#   -PshotDodgeBoss=true                         DevShot sidesteps the rabbit boss line and uses the ordinary flask key
#   -PshotAnswers=0,1,t                           then answers every 4 ticks (t = R again)
#   -PshotCmd="bs2 souls 500;bs2 menu"            chat commands (; between), at -PshotCmdTick=N (default 2)
#   -PshotHud=1                                   the HUD in the side shot (on a map; map 0 always has it)
#   -PshotSideTick=N                              when the side shot is taken (default 200)
# The log: $SHOT_LOG (default mod/run/bs2mc-shot.log in this worktree). No sound there (no OpenAL device): normal.
# Do not commit the screenshots: they show the game's art.
set -eu

fail() {
  echo "shot: $*" >&2
  exit 1
}

map="${1:-}"
[[ "$map" == new || "$map" == -1 || "$map" =~ ^[0-9]+$ ]] || fail "usage: $0 MAP [--from-save /absolute/path] [gradle options] (new for a clean template, -1 to resume bs2shot)"
shift
from_save=
if [[ ${1:-} == --from-save ]]; then
  [[ "$map" == -1 && ${2:-} == /* ]] || fail 'use -1 --from-save /absolute/path'
  from_save=$2
  shift 2
fi
for arg in "$@"; do
  [[ "$arg" != --verify && "$arg" != --verify=* ]] || fail 'use check-opening.sh [scenario] --verify LOG_DIR'
  [[ "$arg" != --from-save && "$arg" != --from-save=* ]] || fail 'put --from-save once, immediately after -1'
done
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
LOG="${SHOT_LOG:-$ROOT/mod/run/bs2mc-shot.log}"
JAVA_HOME="${JAVA_HOME:-/opt/jdk-25}"
cd "$ROOT/mod"
saves=run/saves
world="$saves/bs2shot"
template=run/gametestserver/gametestworld
shots=run/screenshots
[[ -d run ]] || fail "missing run directory: $ROOT/mod/run"

python3 "$ROOT/tools/dev/shot_check.py" "$map" "$@"

if [[ -n "$from_save" ]]; then
  [[ ! -L run && ! -L "$saves" && ! -L "$world" && ! -L run/.bs2shot.lock ]] ||
    fail 'symlinks are unsupported in the destination save path'
  [[ "$from_save" != */../* && "$from_save" != */.. ]] || fail 'use a save path without .. components'
  source_real=$(realpath -e -- "$from_save") || fail 'cannot resolve source save'
  source_path=$(realpath -es -- "$from_save") || fail 'cannot resolve source save path'
  [[ "$source_real" == "$source_path" ]] || fail 'symlinks are unsupported in the source save path'
  world_path=$(realpath -m -- "$world") || fail 'cannot resolve destination save path'
  [[ "${source_real%/}/" != "$world_path/"* && "$world_path/" != "${source_real%/}/"* && ! "$source_real" -ef "$world" ]] ||
    fail 'source and destination save paths overlap'
  from_save=$source_real
fi

# Keep concurrent runs of this script from replacing each other's save or screenshots.
exec 9>run/.bs2shot.lock
flock -n 9 || fail "another shot is running in $ROOT/mod/run"

world_source="$template"
if [[ "$map" == -1 ]]; then world_source="$world"; fi
if [[ -n "$from_save" ]]; then world_source="$from_save"; fi
[[ ! -L "$world_source" && -d "$world_source" && -s "$world_source/level.dat" ]] ||
  fail "missing or invalid world: $world_source"

if [[ -n "$from_save" ]]; then
  [[ -f "$world_source/level.dat" ]] || fail 'source level.dat must be a regular file'
  links=$(find "$world_source" -type l -printf . -quit) || fail 'cannot inspect source save'
  [[ -z "$links" ]] || fail 'symlinks are unsupported inside the source save'
fi

if [[ "$map" != -1 || -n "$from_save" ]]; then
  [[ ! -L "$world" && ( ! -e "$world" || -d "$world" ) ]] || fail "unexpected path: $world"
  mkdir -p -- "$saves"
  stage=$(mktemp -d "$saves/.bs2shot.XXXXXX")
  trap 'rm -rf -- "$stage"' EXIT
  cp -a -- "$world_source" "$stage/bs2shot" || fail "could not copy world: $world_source"
  [[ -s "$stage/bs2shot/level.dat" ]] || fail "copied world has no level.dat"

  if [[ -z "$from_save" ]]; then
    # GameTests write mock heroes to the template. A solo run would look like a party
    # even on its first launch. Only clean the fresh copy of the GameTest template.
    find "$stage/bs2shot" -path "$stage/bs2shot/dimensions/minecraft/overworld/data/bs2mc/heroes.dat" -type f -delete
  fi

  backup=
  if [[ -d "$world" ]]; then
    backup=$(mktemp -d "$saves/bs2shot-backup.XXXXXX")
    mv -T -- "$world" "$backup" || fail "could not back up $world"
    echo "Previous world saved to $ROOT/mod/$backup"
  fi
  if ! mv -T -- "$stage/bs2shot" "$world"; then
    if [[ -n "$backup" && ! -e "$world" && ! -L "$world" ]]; then
      mv -T -- "$backup" "$world" || echo "shot: restore the previous world from $backup" >&2
    fi
    fail "could not install the copied world at $world"
  fi
  rmdir -- "$stage"
  trap - EXIT
  if [[ "$map" == new ]]; then map=-1; fi
fi

front="$shots/bs2mc_front.png"
side="$shots/bs2mc_side.png"
rm -f -- "$front" "$side" || fail "could not clear previous screenshots in $shots"

rc=0
JAVA_HOME="$JAVA_HOME" LC_ALL=C.UTF-8 LIBGL_ALWAYS_SOFTWARE=1 timeout 900 \
  xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClientShot "$@" -PshotMap="$map" --console=plain > "$LOG" 2>&1 || rc=$?
if ! python3 "$ROOT/tools/dev/shot_check.py" --logs "$LOG" && (( rc == 0 )); then rc=1; fi
if (( rc == 0 )); then
  for png in "$front" "$side"; do
    if [[ -L "$png" || ! -f "$png" || ! -s "$png" || $(file -b --mime-type -- "$png") != image/png ]]; then
      echo "shot: missing or invalid screenshot: $png" >&2
      rc=1
    fi
  done
fi
echo "rc=$rc  log: $LOG"
exit "$rc"
