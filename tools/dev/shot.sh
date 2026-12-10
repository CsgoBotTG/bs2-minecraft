#!/bin/bash
# A screenshot of the mod in a running client, without a monitor (Linux: Xvfb + Mesa software OpenGL) - for checking
# a change by eye. Needs the world mod/run/gametestserver/gametestworld (made by ./gradlew runGameTestServer once).
#
#   tools/dev/shot.sh MAP [gradle -P options]   ->  mod/run/screenshots/bs2mc_front.png (the map from above)
#                                                   mod/run/screenshots/bs2mc_side.png  (from where the party stands)
# Options (mod/build.gradle, runClientShot; read by dev/DevShotClient):
#   -PshotAt=x,y,z -PshotYaw=180 -PshotPitch=30   where the side shot looks from (blocks from the map's corner)
#   -PshotAt=cell:X,Y                             or onto the map's cell X,Y at tick 150 (a step: touch events fire)
#   -PshotTalk=1                                  press the examine key (R) at tick 170: a message window in the shot
#   -PshotAnswers=0,1,t                           then answers every 4 ticks (t = R again)
#   -PshotCmd="bs2 souls 500;bs2 menu"            chat commands (; between), at -PshotCmdTick=N (default 2)
#   -PshotHud=1                                   the HUD in the side shot (on a map; map 0 always has it)
#   -PshotSideTick=N                              when the side shot is taken (default 200)
# The log: $SHOT_LOG (default /tmp/bs2mc-shot.log). No sound there (no OpenAL device): normal.
# Do not commit the screenshots: they show the game's art.
set -u
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
LOG="${SHOT_LOG:-/tmp/bs2mc-shot.log}"
JAVA_HOME="${JAVA_HOME:-/opt/jdk-25}"
cd "$ROOT/mod/run" && rm -rf saves/bs2shot && mkdir -p saves && cp -r gametestserver/gametestworld saves/bs2shot
cd "$ROOT/mod" && JAVA_HOME="$JAVA_HOME" LC_ALL=C.UTF-8 LIBGL_ALWAYS_SOFTWARE=1 timeout 900 \
  xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClientShot -PshotMap="$1" "${@:2}" --console=plain > "$LOG" 2>&1
echo "rc=$?  log: $LOG"
grep -E "devShot:|BS2:|ERROR|Exception" "$LOG" | grep -v OpenAL | head -15
