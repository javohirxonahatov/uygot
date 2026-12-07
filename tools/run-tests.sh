#!/usr/bin/env bash
#
# Android'siz ishlaydigan sinovlar: taqqoslash yadrosi va signal jadvali.
# android.jar faqat classpath'da turadi — uning metodlari chaqirilmaydi.
#
# Avval `bash build.sh` ishlatilgan bo'lishi kerak (R.java kerak bo'ladi).
#
set -e

PROJ="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$PROJ/build/test"

say() { printf '\n\033[1;33m==> %s\033[0m\n' "$1"; }
die() { printf '\n\033[1;31mXATO: %s\033[0m\n' "$1" >&2; exit 1; }

# Windows (Git Bash) da JVM Windows yo'llarini va ';' ajratgichini kutadi
if command -v cygpath >/dev/null 2>&1; then
    wp() { cygpath -m "$1"; }
    CPS=';'
else
    wp() { printf '%s' "$1"; }
    CPS=':'
fi

find_exe() {
    local dir="$1" name="$2" e
    for e in "" ".exe" ".bat" ".cmd"; do
        if [ -f "$dir/$name$e" ]; then printf '%s' "$dir/$name$e"; return 0; fi
    done
    return 1
}

# --------------------------------------------------------------------- JDK
JDK=""
if [ -n "${JAVA_HOME:-}" ] && find_exe "$JAVA_HOME/bin" javac >/dev/null 2>&1; then
    JDK="$JAVA_HOME"
fi
if [ -z "$JDK" ]; then
    for base in "${UYGOT_SDK:-}" /c/Users/user/android-build-tools; do
        [ -n "$base" ] && [ -d "$base" ] || continue
        for d in "$base"/jdk*; do
            if [ -d "$d" ] && find_exe "$d/bin" javac >/dev/null 2>&1; then JDK="$d"; break 2; fi
        done
    done
fi
if [ -z "$JDK" ] && command -v javac >/dev/null 2>&1; then
    JDK="$(dirname "$(dirname "$(command -v javac)")")"
fi
[ -n "$JDK" ] || die "JDK topilmadi. JAVA_HOME ni ko'rsating."

JAVAC="$(find_exe "$JDK/bin" javac)" || die "javac topilmadi"
JAVA="$(find_exe "$JDK/bin" java)"   || die "java topilmadi"

# ------------------------------------------------------------- android.jar
AJ_PATH=""
for root in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}"; do
    [ -n "$root" ] && [ -d "$root" ] || continue
    for api in 36 35 34 33; do
        if [ -f "$root/platforms/android-$api/android.jar" ]; then
            AJ_PATH="$root/platforms/android-$api/android.jar"; break
        fi
    done
    [ -n "$AJ_PATH" ] && break
done
if [ -z "$AJ_PATH" ]; then
    LOCAL_SDK="${UYGOT_SDK:-/c/Users/user/android-build-tools}"
    [ -d "$LOCAL_SDK" ] && AJ_PATH="$(ls -1 "$LOCAL_SDK"/*/android.jar 2>/dev/null | sort -V | tail -1)"
fi
[ -n "$AJ_PATH" ] && [ -f "$AJ_PATH" ] || die "android.jar topilmadi."
AJ="$(wp "$AJ_PATH")"

# --------------------------------------------------------------- R.java
RJAVA="$PROJ/build/gen/uz/uygot/alarm/R.java"
[ -f "$RJAVA" ] || die "R.java yo'q — avval 'bash build.sh' ni ishlating."

rm -rf "$OUT"
mkdir -p "$OUT"

say "Kompilyatsiya"
SRC=""
for f in "$PROJ"/src/uz/uygot/alarm/*.java "$PROJ"/tools/MatchTest.java \
         "$PROJ"/tools/SchedTest.java "$RJAVA"; do
    SRC="$SRC $(wp "$f")"
done

"$JAVAC" -nowarn -encoding UTF-8 -source 8 -target 8 \
    -bootclasspath "$AJ" -classpath "$AJ" \
    -d "$(wp "$OUT")" $SRC

CP="$(wp "$OUT")$CPS$AJ"

say "1/2  Taqqoslash yadrosi (MatchTest)"
"$JAVA" -cp "$CP" MatchTest

say "2/2  Signal jadvali (SchedTest)"
"$JAVA" -cp "$CP" SchedTest

say "Barcha sinovlar o'tdi"
