@echo off
rem BS2 -> Minecraft: makes the maps of the first playable part (the forest 44/161, Ganover station 45/163/164, the
rem tower 1, the prologue 185/7/110) from a copy of BLACK SOULS II. Needs Node.js 20+ (https://nodejs.org).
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
node --import ./lib/register.mjs voxelize-map.mjs 1 7 44 45 110 161 163 164 185 %MORE% || exit /b 1
echo.
echo Done. Start Minecraft with the mod; in the game: /bs2 newgame (or /bs2 enter 44).
endlocal
