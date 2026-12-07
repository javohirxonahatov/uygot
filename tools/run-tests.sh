#!/usr/bin/env bash
#
# Android'siz ishlaydigan sinovlar: taqqoslash yadrosi va signal jadvali.
#
set -e

PROJ="$(cd "$(dirname "$0")/.." && pwd)"
SDK="/c/Users/user/android-build-tools"
JH="$SDK/jdk-17.0.13+11"
AJ="$(cygpath -m "$SDK/android-35/android.jar")"

OUT="$PROJ/build/test"
rm -rf "$OUT"
mkdir -p "$OUT"

say() { printf '\n\033[1;33m==> %s\033[0m\n' "$1"; }

say "Kompilyatsiya"
SRC=""
for f in "$PROJ"/src/uz/uygot/alarm/*.java "$PROJ"/tools/MatchTest.java \
         "$PROJ"/tools/SchedTest.java; do
    SRC="$SRC $(cygpath -m "$f")"
done
# R.java kerak bo'ladi — build.sh yaratgan bo'lsa ishlatamiz
if [ -f "$PROJ/build/gen/uz/uygot/alarm/R.java" ]; then
    SRC="$SRC $(cygpath -m "$PROJ/build/gen/uz/uygot/alarm/R.java")"
else
    echo "Ogohlantirish: R.java yo'q — avval 'bash build.sh' ni ishlating" >&2
    exit 1
fi

"$JH/bin/javac" -nowarn -encoding UTF-8 -source 8 -target 8 \
    -bootclasspath "$AJ" -classpath "$AJ" \
    -d "$(cygpath -m "$OUT")" $SRC

say "1/2  Taqqoslash yadrosi (MatchTest)"
"$JH/bin/java" -cp "$(cygpath -m "$OUT");$AJ" MatchTest

say "2/2  Signal jadvali (SchedTest)"
"$JH/bin/java" -cp "$(cygpath -m "$OUT");$AJ" SchedTest

say "Barcha sinovlar o'tdi"
