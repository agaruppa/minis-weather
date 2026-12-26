#!/bin/sh
# Сборка Minis Weather без Gradle: aapt2 → javac → d8 → zipalign → apksigner.
set -e

# Пути можно переопределить окружением: сборка идёт и в песочнице, и на debian-home.
ROOT="${WEATHER_ROOT:-$(cd "$(dirname "$0")/.." && pwd)}"
PROJ="$ROOT/app"
OUT="${WEATHER_OUT:-$ROOT/build}"
WORK="${WEATHER_WORK:-${TMPDIR:-/tmp}/mw-build-$$}"
SDK="${ANDROID_SDK:-${ANDROID_HOME:-$HOME/android-sdk}}"
[ -d "$SDK" ] || SDK=/opt/android-sdk
# build-tools: самый свежий из установленных
BT="${BUILD_TOOLS:-$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)}"
# платформа: android-35, иначе первая доступная
PLATFORM="${ANDROID_PLATFORM:-}"
if [ -z "$PLATFORM" ]; then
  for p in android-35 android-36 android-37.0 android-34; do
    [ -f "$SDK/platforms/$p/android.jar" ] && PLATFORM="$SDK/platforms/$p/android.jar" && break
  done
fi
# JDK: 17 (песочница), иначе 21 (debian-home), иначе системный
if [ -z "$JAVA_HOME" ]; then
  for j in /usr/lib/jvm/java-17-openjdk /usr/lib/jvm/java-21-openjdk /usr/lib/jvm/java-21-openjdk-arm64 /usr/lib/jvm/default-java; do
    [ -x "$j/bin/javac" ] && JAVA_HOME="$j" && break
  done
fi
export JAVA_HOME
PATH="$JAVA_HOME/bin:$BT:$PATH"
echo "== toolchain: JAVA_HOME=$JAVA_HOME BT=$BT PLATFORM=$PLATFORM ROOT=$ROOT"

# Версия — из одного файла app/version.txt (его же читают манифест-проверка в SelfTest и релизные скрипты)
. "$PROJ/version.txt"
APK="$OUT/MinisWeather-$VERSION.apk"
KEYSTORE="$ROOT/signing/minisweather.p12"
ALIAS=minisweather
KEYPASS_FILE="$ROOT/signing/minisweather.keypass"

rm -rf "$WORK"
mkdir -p "$WORK/gen" "$WORK/classes" "$WORK/dex" "$WORK/res" "$OUT"

echo "== aapt2 compile"
"$BT/aapt2" compile --dir "$PROJ/res" -o "$WORK/res/res.zip"

echo "== aapt2 link"
"$BT/aapt2" link \
  -o "$WORK/base.apk" \
  -I "$PLATFORM" \
  --manifest "$PROJ/AndroidManifest.xml" \
  --java "$WORK/gen" \
  -A "$PROJ/assets" \
  --min-sdk-version 26 \
  --target-sdk-version 35 \
  --version-code "$VERSION_CODE" --version-name "$VERSION" \
  "$WORK/res/res.zip"

echo "== javac"
find "$PROJ/src" "$WORK/gen" -name '*.java' > "$WORK/sources.txt"
if ! "$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -nowarn \
  -bootclasspath "$PLATFORM" -classpath "$PLATFORM" \
  -d "$WORK/classes" @"$WORK/sources.txt" > "$WORK/javac.log" 2>&1; then
  cat "$WORK/javac.log"
  echo "JAVAC FAILED"
  exit 1
fi

echo "== tests"
if [ "${MW_SKIP_TESTS:-0}" = "1" ]; then
  echo "== tests: пропущено (MW_SKIP_TESTS=1)"
else
  TESTDIR="${TMPDIR:-/tmp}/mw-build-tests"
  rm -rf "$TESTDIR"
  mkdir -p "$TESTDIR" "$ROOT/logs"
  if ! "$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -cp "$WORK/classes" -d "$TESTDIR" \
    "$ROOT/tools/SelfTest.java" > "$ROOT/logs/selftest.log" 2>&1; then
    echo "SELFTEST COMPILE FAILED"
    cat "$ROOT/logs/selftest.log"
    exit 1
  fi
  rc=0
  "$JAVA_HOME/bin/java" -cp "$WORK/classes:$TESTDIR" SelfTest "$ROOT/tools/fixtures" "$PROJ/res" \
    > "$ROOT/logs/selftest.log" 2>&1 || rc=$?
  grep 'ИТОГО:' "$ROOT/logs/selftest.log" | tail -1
  if [ "$rc" -ne 0 ] || grep -qE 'ПРОВАЛЫ:|^  FAIL |  FAIL ' "$ROOT/logs/selftest.log"; then
    tail -30 "$ROOT/logs/selftest.log"
    echo "TESTS FAILED (код $rc) — сборка APK остановлена"
    exit 1
  fi
fi

echo "== d8"
find "$WORK/classes" -name '*.class' > "$WORK/classes.txt"
"$JAVA_HOME/bin/java" -Xmx1g -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --lib "$PLATFORM" --min-api 26 --output "$WORK/dex" @"$WORK/classes.txt"

echo "== package"
cp "$WORK/base.apk" "$WORK/unsigned.apk"
# zip(1) есть не везде (на debian-home его нет) — кладём classes.dex скриптом на python3
python3 "$ROOT/tools/add_dex.py" "$WORK/unsigned.apk" "$WORK/dex/classes.dex"

echo "== zipalign"
python3 "$ROOT/tools/zipalign.py" "$WORK/unsigned.apk" "$WORK/aligned.apk" 4

if [ -f "$KEYPASS_FILE" ] && [ -f "$KEYSTORE" ]; then
echo "== sign"
PW="$(cat "$KEYPASS_FILE")"
"$JAVA_HOME/bin/java" -Xmx512m -cp "$BT/lib/apksigner.jar" com.android.apksigner.ApkSignerTool sign --ks "$KEYSTORE" --ks-type PKCS12 --ks-key-alias "$ALIAS" \
  --ks-pass "pass:$PW" --key-pass "pass:$PW" \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$APK" "$WORK/aligned.apk"

echo "== verify"
"$JAVA_HOME/bin/java" -Xmx512m -cp "$BT/lib/apksigner.jar" com.android.apksigner.ApkSignerTool verify --print-certs "$APK" | head -6
else
  echo "== sign: signing/ отсутствует — локальная сборка без подписи (тесты на Mac)"
  cp "$WORK/aligned.apk" "$APK"
fi
ls -l "$APK"
sha256sum "$APK"

# Пост-проверка готового APK: гейт тестов идёт ДО сборки, поэтому A7-проверки APK в SelfTest
# на чистом дереве пропускаются (skip) — здесь то же самое проверяется по факту.
# При провале APK не считается выпущенным; ничего не удаляем.
echo "== post-check APK"
if [ ! -f "$APK" ]; then
  echo "POST-CHECK FAILED: APK не создан: $APK"
  exit 1
fi
APK_SIZE="$(wc -c < "$APK" | tr -d ' ')"
if [ "$APK_SIZE" -le 102400 ]; then
  echo "POST-CHECK FAILED: APK меньше 100 КБ ($APK_SIZE байт): $APK"
  exit 1
fi
echo "  размер: $APK_SIZE байт (> 100 КБ) — ok"
if command -v unzip >/dev/null 2>&1; then
  if ! unzip -t "$APK" > "$WORK/unzip.log" 2>&1; then
    tail -5 "$WORK/unzip.log"
    echo "POST-CHECK FAILED: unzip -t нашёл ошибки в APK"
    exit 1
  fi
  echo "  unzip -t: ошибок нет — ok"
else
  if ! python3 -c 'import sys,zipfile; sys.exit(1 if zipfile.ZipFile(sys.argv[1]).testzip() else 0)' "$APK"; then
    echo "POST-CHECK FAILED: zipfile.testzip нашёл ошибки в APK"
    exit 1
  fi
  echo "  zipfile testzip: ошибок нет — ok"
fi
BADGING="$("$BT/aapt2" dump badging "$APK" 2> "$WORK/badging.err")" || {
  cat "$WORK/badging.err"
  echo "POST-CHECK FAILED: aapt2 dump badging не выполнился"
  exit 1
}
printf '%s\n' "$BADGING" > "$WORK/badging.log"
case "$BADGING" in
  *"versionName='$VERSION'"*) echo "  aapt2 badging: versionName='$VERSION' — ok" ;;
  *) echo "POST-CHECK FAILED: в badging нет versionName='$VERSION'"; exit 1 ;;
esac
case "$BADGING" in
  *"versionCode='$VERSION_CODE'"*) echo "  aapt2 badging: versionCode='$VERSION_CODE' — ok" ;;
  *) echo "POST-CHECK FAILED: в badging нет versionCode='$VERSION_CODE'"; exit 1 ;;
esac
APK_PNG="$(python3 -c 'import sys,zipfile; z=zipfile.ZipFile(sys.argv[1]); print(sum(1 for n in z.namelist() if n.startswith("res/") and "cond_" in n and n.endswith(".png")))' "$APK")" || {
  echo "POST-CHECK FAILED: не удалось посчитать PNG condition-иконок в APK"
  exit 1
}
if [ "$APK_PNG" -lt 10 ]; then
  echo "POST-CHECK FAILED: в APK мало PNG condition-иконок ($APK_PNG < 10)"
  exit 1
fi
echo "  PNG condition-иконок в APK: $APK_PNG (>= 10) — ok"
echo "== APK выпущен: $APK"
