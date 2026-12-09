#!/bin/bash
# Setup script для облачного окружения Claude Code: ставит Java 25 (Minecraft 26.1 требует Java 25).
set -euo pipefail
JDK=/opt/jdk-25
if [ ! -x "$JDK/bin/java" ]; then
  mkdir -p "$JDK"
  curl -fsSL "https://api.adoptium.net/v3/binary/latest/25/ga/linux/x64/jdk/hotspot/normal/eclipse" \
    | tar -xz -C "$JDK" --strip-components=1
fi
"$JDK/bin/java" -version
