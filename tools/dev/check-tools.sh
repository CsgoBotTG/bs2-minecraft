#!/usr/bin/env bash
# The same checks in CI and a local checkout. No client or Gradle required.
set -euo pipefail
cd "$(dirname "$0")/../.."

bash -n tools/dev/start-session.sh
topic=$(cd tools/dev && python3 -B -c 'import context; print(next(iter(context.focus_index())))')
bash tools/dev/start-session.sh --focus "$topic" 52 > /dev/null
for args in '--focus' '--focus --full' '--full --focus coop' '--focus coop 411'; do
  if bash tools/dev/start-session.sh $args > /dev/null 2>&1; then
    echo "Expected invalid arguments: $args" >&2
    exit 1
  fi
done
python3 tools/dev/context.py --check
python3 tools/atlas/check_docs.py
python3 -B tools/dev/campaign_test.py
python3 -B -m unittest discover -s tools/dev
node --test tools/inspect/coverage.test.mjs tools/inspect/transfer.test.mjs tools/inspect/regions.test.mjs
node --test tools/inspect/{crown,tide}-*.test.mjs tools/inspect/{battle,hero}-extra-*.test.mjs tools/dev/campaign_data.test.mjs
tools/dev/check-shot.sh
