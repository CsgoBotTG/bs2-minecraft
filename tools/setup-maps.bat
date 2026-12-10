@echo off
rem BS2 -> Minecraft: makes the maps of the first playable part (the prologue 7 and its maps, the Crash room 1, the
rem Rabbit hole 51-55, the Library of Dreams 101, Lutwidge 2 with the fog park 6, the asylum 12, upper Lutwidge 8;
rem and the forest 44/161 with Ganover station 45/163/164) from a copy of BLACK SOULS II. Needs Node.js 20+.
rem
rem   .\setup-maps.bat                     the repository's gamedata -> out\maps (the mod finds them there when
rem                                        gameDir in config\bs2mc-common.toml is this repository's gamedata folder)
rem   .\setup-maps.bat "D:\Games\BS2"      a game folder with a Data\ folder -> <game folder>\bs2mc-maps
rem   .\setup-maps.bat "D:\Games\BS2" 2 3  ... and maps 2 and 3 as well
setlocal
cd /d "%~dp0"
if exist "%~dp0..\gamedata\RTP" set "BS2_RTP_DIR=%~dp0..\gamedata\RTP"
set "MORE="
if not "%~1"=="" (
  set "BS2_GAME_DIR=%~1"
  set "BS2_OUT_DIR=%~1\bs2mc-maps"
  shift
)
:more
if not "%~1"=="" (
  set "MORE=%MORE% %~1"
  shift
  goto more
)
call npm install || exit /b 1
node --import ./lib/register.mjs voxelize-map.mjs 7 110 97 98 99 185 121 190 191 192 188 189 195 186 187 388 390 389 391 1 51 52 54 136 53 55 132 101 152 198 215 100 181 2 5 166 56 131 4 3 59 58 130 6 12 8 44 45 161 163 164 %MORE% || exit /b 1
echo.
echo Done. Start Minecraft with the mod; in the game: /bs2 newgame (or /bs2 enter 44).
endlocal
