#!/usr/bin/env bash
# Cloud preflight. Only --fetch contacts origin. No checkout, installs or client launch.
set -euo pipefail
cd "$(dirname "$0")/../.."
branch=codex/opening-runtime
fetch=no
if [[ ${1:-} == --fetch ]]; then fetch=yes; shift; fi
for id in "$@"; do
  [[ $id =~ ^[0-9]{1,3}$ ]] || { echo 'Usage: bash tools/dev/start-session.sh [--fetch] [map ...]' >&2; exit 2; }
done
if [[ -e .git && -f mod/gradlew ]]; then
  current=$(git branch --show-current)
  case "$current" in
    codex/crown|codex/tide|codex/battle|codex/hero) branch=$current ;;
    ""|codex/opening-runtime) ;;
    *) if [[ $fetch == yes ]]; then echo "Проверь ветку $current" >&2; exit 1; fi ;;
  esac
  git worktree list
  git status -sb
  git log -5 --oneline
  if [[ $fetch == yes ]]; then
    url=$(git remote get-url origin)
    case "${url%.git}" in
      https://github.com/CsgoBotTG/bs2-minecraft|git@github.com:CsgoBotTG/bs2-minecraft|ssh://git@github.com/CsgoBotTG/bs2-minecraft) ;;
      *) echo 'Сверь origin вручную. Fetch пропущен.' >&2; exit 1 ;;
    esac
    ref="refs/remotes/origin/$branch"
    git fetch --no-tags --no-write-fetch-head origin "refs/heads/$branch:$ref"
    counts=$(git rev-list --left-right --count "HEAD...$ref")
    echo "HEAD...origin/$branch  $counts"
    [[ $counts == $'0\t0' ]] || { echo 'Истории расходятся. Сохрани правки и сверь базу.' >&2; exit 1; }
  else
    echo 'Локальный обзор. Удалённая база не сверена.'
  fi
elif [[ $fetch == yes ]]; then
  echo 'Для --fetch нужна Git-копия с mod/gradlew.' >&2; exit 1
else
  echo 'Только чтение документации. Проверь Git-копию с mod/gradlew.'
fi

python3 --version
node --version || echo 'Node недоступен'
java -version 2>&1 | head -1 || echo 'Проверь JDK 25'
game=${BS2_GAME_DIR:-"$PWD/gamedata"}
rtp=${BS2_RTP_DIR:-"$game/RTP"}
out=${BS2_OUT_DIR:-"$PWD/out/maps"}
for path in "$game/Data" "$rtp/Graphics/Tilesets" vendor/bs2vr/BLACKSOULS_VR/app/src tools/node_modules "$out/tiles"; do
  if [[ -d $path ]]; then echo "Есть $path"; else echo "Нет $path"; fi
done
if [[ -d $game/RTP && ! $game/RTP -ef $rtp ]]; then
  echo 'BS2_RTP_DIR указывает вне RTP этой копии. Сверь путь перед экспортом.'
fi
for id in "$@"; do
  printf -v map 'Map%03d' "$((10#$id))"
  missing=()
  for suffix in .vox .json _events.json; do
    [[ -s $out/$map$suffix ]] || missing+=("$map$suffix")
  done
  if (( ${#missing[@]} )); then echo "Нет ${missing[*]}"; else echo "$map · три файла есть, версию сверь отдельно"; fi
done
if [[ $branch == codex/opening-runtime ]]; then
  python3 tools/dev/context.py
else
  echo "Задачи $branch · docs/dev/PARALLEL.md"
  sed -n "/^## ${branch##*/}$/,/^$/p" docs/dev/PARALLEL.md
fi
