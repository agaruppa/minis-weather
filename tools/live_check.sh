#!/bin/sh
# РУЧНАЯ проверка живых API (Open-Meteo / ECCC / RainViewer) через Parse.
# В test.sh НЕ входит: нужна сеть. Запускать на машине с интернетом (debian-home).
#   sh tools/live_check.sh
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${WEATHER_WORK:-${TMPDIR:-/tmp}/mw-build}"
if [ -z "$JAVA_HOME" ]; then
  for j in /usr/lib/jvm/java-17-openjdk /usr/lib/jvm/java-21-openjdk /usr/lib/jvm/java-21-openjdk-arm64 /usr/lib/jvm/default-java; do
    [ -x "$j/bin/javac" ] && JAVA_HOME="$j" && break
  done
fi
export JAVA_HOME
PATH="$JAVA_HOME/bin:$PATH"
CP="$WORK/classes"
if [ ! -d "$CP" ]; then
  echo "нет $CP — сначала соберите проект: sh app/build.sh"
  exit 2
fi
mkdir -p "$WORK/live"
javac -nowarn -encoding UTF-8 -cp "$CP" -d "$WORK/live" "$ROOT/tools/LiveCheck.java"
java -cp "$CP:$WORK/live" LiveCheck
