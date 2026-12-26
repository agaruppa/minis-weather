#!/bin/sh
# Автономные тесты Minis Weather (без устройства).
# Гейты: 1) сборка APK, 2) RadarTest (модуль радара, чистый Java), 3) SelfTest (всё приложение).
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd)
mkdir -p "$ROOT/logs"
WORK="${WEATHER_WORK:-${TMPDIR:-/tmp}/mw-build-$$}"
if [ -z "$JAVA_HOME" ]; then
  for j in /usr/lib/jvm/java-17-openjdk /usr/lib/jvm/java-21-openjdk /usr/lib/jvm/java-21-openjdk-arm64 /usr/lib/jvm/default-java; do
    [ -x "$j/bin/javac" ] && JAVA_HOME="$j" && break
  done
fi
export JAVA_HOME
export WEATHER_ROOT="$ROOT"
export WEATHER_WORK="$WORK"

MW_SKIP_TESTS=1 sh "$ROOT/app/build.sh" > "$ROOT/logs/build.log" 2>&1 || { tail -30 "$ROOT/logs/build.log"; exit 1; }

# --- гейт 1: модуль радара (1.0.15) -------------------------------------------------
echo "== RadarTest (модуль радара)"
ROUT="${TMPDIR:-/tmp}/mw-radartest"
rm -rf "$ROUT"; mkdir -p "$ROUT"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -cp "$WORK/classes" -d "$ROUT" "$ROOT/tools/RadarTest.java" \
  || { echo "RADARTEST COMPILE FAILED"; exit 1; }
( cd "$ROOT" && "$JAVA_HOME/bin/java" -cp "$WORK/classes:$ROUT" RadarTest "$ROOT/tools/fixtures" ) \
  | tee "$ROOT/logs/radartest.log"
grep -q 'ИТОГО: .* 0 провал(ов)' "$ROOT/logs/radartest.log" \
  || { echo "RADARTEST FAILED — гейт остановлен"; exit 1; }

# --- гейт 2: слои карты (1.0.16) ---------------------------------------------------
echo "== LayersTest (слои карты)"
LOUT="${TMPDIR:-/tmp}/mw-layerstest"
rm -rf "$LOUT"; mkdir -p "$LOUT"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -cp "$WORK/classes" -d "$LOUT" "$ROOT/tools/LayersTest.java" \
  || { echo "LAYERSTEST COMPILE FAILED"; exit 1; }
( cd "$ROOT" && "$JAVA_HOME/bin/java" -cp "$WORK/classes:$LOUT" LayersTest "$ROOT/tools/fixtures" ) \
  | tee "$ROOT/logs/layerstest.log"
grep -q 'ИТОГО: .* 0 провал(ов)' "$ROOT/logs/layerstest.log" \
  || { echo "LAYERSTEST FAILED — гейт остановлен"; exit 1; }

# --- гейт 3: приложение -------------------------------------------------------------
echo "== SelfTest"
OUT="${TMPDIR:-/tmp}/mw-selftest"
rm -rf "$OUT"; mkdir -p "$OUT"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -cp "$WORK/classes" -d "$OUT" "$ROOT/tools/SelfTest.java" \
  || { echo "SELFTEST COMPILE FAILED"; exit 1; }
"$JAVA_HOME/bin/java" -cp "$WORK/classes:$OUT" SelfTest "$ROOT/tools/fixtures" "$ROOT/app/res" \
  | tee "$ROOT/logs/selftest.log"

# --- контрактная строка прогона (гайд 2026) -----------------------------------------
TOT_OK=0; TOT_FAIL=0
for L in "$ROOT/logs/radartest.log" "$ROOT/logs/layerstest.log" "$ROOT/logs/selftest.log"; do
  O=$(sed -n 's/.*ИТОГО: \([0-9][0-9]*\) ok.*/\1/p' "$L" | tail -1)
  F=$(sed -n 's/.*ИТОГО: [0-9][0-9]* ok, \([0-9][0-9]*\) провал.*/\1/p' "$L" | tail -1)
  TOT_OK=$((TOT_OK + ${O:-0})); TOT_FAIL=$((TOT_FAIL + ${F:-0}))
done
VER=$(sed -n 's/^VERSION=//p' "$ROOT/app/version.txt" | head -1)
APK="$ROOT/build/MinisWeather-$VER.apk"
if [ -f "$APK" ]; then SHA=$(sha256sum "$APK" | cut -d' ' -f1); else SHA=none; fi
RC=0
if [ "$TOT_FAIL" -gt 0 ]; then RC=1; fi
echo "TESTS project=minis-weather ok=$TOT_OK fail=$TOT_FAIL xfail=0 skip=0 total=$((TOT_OK + TOT_FAIL)) rc=$RC version=$VER apk=sha256:$SHA"
exit $RC
