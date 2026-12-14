#!/bin/bash
# Exercise shot.sh in an isolated directory without Minecraft or game files.
set -eu
root=$(mktemp -d)
trap 'rm -rf -- "$root"' EXIT
mkdir -p "$root"/{tools/dev,bin,mod/run/gametestserver/gametestworld,mod/run/saves/bs2shot}
cp "$(dirname "$0")/shot.sh" "$root/tools/dev/"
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
