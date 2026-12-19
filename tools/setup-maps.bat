@echo off
rem BS2 -> Minecraft: makes every map of the game (410, ~7 minutes) from a copy of BLACK SOULS II. Needs Node.js 20+.
rem The client includes ALL .vox files in the output directory. For a smaller atlas, back up old maps and build
rem the first part of the game (the prologue, the Crash room, the Rabbit hole, the Library, Lutwidge, the forest):
rem
rem   .\setup-maps.bat                       the repository's gamedata -> out\maps (the mod finds them there when
rem                                          gameDir in config\bs2mc-common.toml is this repository's gamedata folder)
rem   .\setup-maps.bat world                 expanded regions, including start
rem   .\setup-maps.bat start                 only the first part
rem   .\setup-maps.bat "D:\Games\BS2"        a game folder with a Data\ folder -> <game folder>\bs2mc-maps
rem   .\setup-maps.bat "D:\Games\BS2" 2 3    ... only maps 2 and 3 ("start": the first part)
setlocal
cd /d "%~dp0" || exit /b 1
if exist "%~dp0..\gamedata\RTP" set "BS2_RTP_DIR=%~dp0..\gamedata\RTP"
set "WHICH="
if exist "%~1\Data\" (
  set "BS2_GAME_DIR=%~1"
  set "BS2_OUT_DIR=%~1\bs2mc-maps"
  shift
) else if exist "%~1\Game.rgss3a" (
  echo The exporter needs a Data folder. Game.rgss3a works in the mod with prebuilt maps only. 1>&2
  exit /b 1
)
:more
if not "%~1"=="" (
  set "WHICH=%WHICH% %~1"
  shift
  goto more
)
if "%WHICH%"=="" set "WHICH=--all"
call npm install
if not "%errorlevel%"=="0" exit /b %errorlevel%
node --import ./lib/register.mjs voxelize-map.mjs %WHICH%
if not "%errorlevel%"=="0" exit /b %errorlevel%
echo.
echo Done. Start Minecraft with the mod; in the game: /bs2 newgame
endlocal & exit /b 0
