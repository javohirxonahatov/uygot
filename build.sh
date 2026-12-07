#!/usr/bin/env bash
#
# Uyg'ot — APK qurish, Gradle'siz:
#   aapt2 -> javac -> d8 -> zipalign -> apksigner
#
# Linux, macOS va Windows (Git Bash) da ishlaydi.
#
# Toolchain qanday topiladi:
#   1) ANDROID_HOME yoki ANDROID_SDK_ROOT — odatiy Android SDK joylashuvi
#   2) UYGOT_SDK — qo'lda yig'ilgan toolchain (android.jar + build-tools)
#   3) JAVA_HOME yoki PATH dagi javac
#
# Ishlatish:
#   bash build.sh
#   ANDROID_HOME=~/Android/Sdk bash build.sh
#   PYTHON=/usr/bin/python3 UYGOT_KS_PASS=... bash build.sh
#
set -e

PROJ="$(cd "$(dirname "$0")" && pwd)"

MIN_SDK=26
TARGET_SDK=35

BUILD="$PROJ/build"
OUT="$PROJ/dist"
KEYSTORE="$PROJ/keystore/uygot.jks"
KS_PASS="${UYGOT_KS_PASS:-uygot2026}"
KS_ALIAS="uygot"

say() { printf '\n\033[1;33m==> %s\033[0m\n' "$1"; }
die() { printf '\n\033[1;31mXATO: %s\033[0m\n' "$1" >&2; exit 1; }

# ------------------------------------------------------------ yo'l o'girgich
# Windows'dagi javac/d8 — JVM dasturlari, ular Windows yo'llarini kutadi.
# Linux/macOS da hech narsa o'zgartirilmaydi.
if command -v cygpath >/dev/null 2>&1; then
    wp() { cygpath -m "$1"; }
else
    wp() { printf '%s' "$1"; }
fi

# Katalogdan bajariluvchi faylni topadi (.exe / .bat / .cmd bilan ham)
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
elif [ -n "${UYGOT_SDK:-}" ] && [ -d "$UYGOT_SDK" ]; then
    for d in "$UYGOT_SDK"/jdk*; do
        if [ -d "$d" ] && find_exe "$d/bin" javac >/dev/null 2>&1; then JDK="$d"; break; fi
    done
fi
if [ -z "$JDK" ] && [ -d /c/Users/user/android-build-tools ]; then
    for d in /c/Users/user/android-build-tools/jdk*; do
        if [ -d "$d" ] && find_exe "$d/bin" javac >/dev/null 2>&1; then JDK="$d"; break; fi
    done
fi
if [ -z "$JDK" ] && command -v javac >/dev/null 2>&1; then
    JDK="$(dirname "$(dirname "$(command -v javac)")")"
fi
[ -n "$JDK" ] || die "JDK 17 topilmadi. JAVA_HOME ni ko'rsating."

JAVAC="$(find_exe "$JDK/bin" javac)" || die "javac topilmadi"
JAR="$(find_exe "$JDK/bin" jar)"     || die "jar topilmadi"
KEYTOOL="$(find_exe "$JDK/bin" keytool)" || die "keytool topilmadi"
export JAVA_HOME="$(wp "$JDK")"

# ------------------------------------------------------- Android toolchain
PLATFORM_JAR=""
BT_DIR=""

for root in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}"; do
    [ -n "$root" ] && [ -d "$root" ] || continue
    if [ -z "$PLATFORM_JAR" ]; then
        for api in 36 35 34 33; do
            if [ -f "$root/platforms/android-$api/android.jar" ]; then
                PLATFORM_JAR="$root/platforms/android-$api/android.jar"
                break
            fi
        done
    fi
    if [ -z "$BT_DIR" ] && [ -d "$root/build-tools" ]; then
        BT_DIR="$(ls -1d "$root"/build-tools/*/ 2>/dev/null | sort -V | tail -1)"
        BT_DIR="${BT_DIR%/}"
    fi
done

# Qo'lda yig'ilgan toolchain (android.jar va build-tools ixtiyoriy nomdagi papkalarda)
LOCAL_SDK="${UYGOT_SDK:-/c/Users/user/android-build-tools}"
if [ -d "$LOCAL_SDK" ]; then
    if [ -z "$PLATFORM_JAR" ]; then
        PLATFORM_JAR="$(ls -1 "$LOCAL_SDK"/*/android.jar 2>/dev/null | sort -V | tail -1)"
    fi
    if [ -z "$BT_DIR" ]; then
        for d in "$LOCAL_SDK"/*/; do
            if find_exe "${d%/}" aapt2 >/dev/null 2>&1; then BT_DIR="${d%/}"; break; fi
        done
    fi
fi

[ -n "$PLATFORM_JAR" ] && [ -f "$PLATFORM_JAR" ] \
    || die "android.jar topilmadi. ANDROID_HOME yoki UYGOT_SDK ni ko'rsating."
[ -n "$BT_DIR" ] && [ -d "$BT_DIR" ] \
    || die "build-tools topilmadi. ANDROID_HOME yoki UYGOT_SDK ni ko'rsating."

AAPT2="$(find_exe "$BT_DIR" aapt2)"         || die "aapt2 topilmadi ($BT_DIR)"
D8="$(find_exe "$BT_DIR" d8)"               || die "d8 topilmadi ($BT_DIR)"
ZIPALIGN="$(find_exe "$BT_DIR" zipalign)"   || die "zipalign topilmadi ($BT_DIR)"
APKSIGNER="$(find_exe "$BT_DIR" apksigner)" || die "apksigner topilmadi ($BT_DIR)"

ANDROID_JAR="$(wp "$PLATFORM_JAR")"

# ------------------------------------------------------------------ Python
if [ -z "${PYTHON:-}" ]; then
    for cand in python3 python py /c/Python32-64/python.exe; do
        if command -v "$cand" >/dev/null 2>&1; then PYTHON="$cand"; break; fi
    done
fi
[ -n "${PYTHON:-}" ] || die "Python 3 topilmadi. PYTHON=... qilib ko'rsating."

printf 'JDK        : %s\n' "$JDK"
printf 'android.jar: %s\n' "$PLATFORM_JAR"
printf 'build-tools: %s\n' "$BT_DIR"
printf 'python     : %s\n' "$PYTHON"

# --------------------------------------------------------------- tozalash
say "Tozalash"
rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$OUT"

# --------------------------------------------------------------- belgilar
if [ ! -f "$PROJ/res/mipmap-mdpi/ic_launcher.png" ]; then
    say "0/7  Ilova belgilari"
    "$PYTHON" "$PROJ/tools/make_icons.py" "$PROJ/res"
fi

# -------------------------------------------------------------- resurslar
say "1/7  Resurslar kompilyatsiyasi (aapt2 compile)"
"$AAPT2" compile --dir "$(wp "$PROJ/res")" -o "$(wp "$BUILD/res.zip")"

say "2/7  Resurslarni bog'lash (aapt2 link)"
"$AAPT2" link \
    -o "$(wp "$BUILD/app-unsigned.apk")" \
    -I "$ANDROID_JAR" \
    --manifest "$(wp "$PROJ/AndroidManifest.xml")" \
    -R "$(wp "$BUILD/res.zip")" \
    --java "$(wp "$BUILD/gen")" \
    --min-sdk-version "$MIN_SDK" \
    --target-sdk-version "$TARGET_SDK" \
    --auto-add-overlay \
    --no-version-vectors

# ------------------------------------------------------------------- Java
say "3/7  Java kompilyatsiyasi (javac)"
find "$PROJ/src" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
: > "$BUILD/sources.win.txt"
while IFS= read -r f; do wp "$f" >> "$BUILD/sources.win.txt"; printf '\n' >> "$BUILD/sources.win.txt"; done < "$BUILD/sources.txt"

"$JAVAC" \
    -encoding UTF-8 \
    -source 8 -target 8 \
    -nowarn \
    -bootclasspath "$ANDROID_JAR" \
    -classpath "$ANDROID_JAR" \
    -d "$(wp "$BUILD/classes")" \
    "@$(wp "$BUILD/sources.win.txt")"

[ -d "$BUILD/classes/uz/uygot/alarm" ] || die "javac natija bermadi"

say "4/7  classes.jar"
"$JAR" --create --file "$(wp "$BUILD/classes.jar")" -C "$(wp "$BUILD/classes")" .

# -------------------------------------------------------------------- dex
say "5/7  Dex (d8)"
"$D8" --release \
    --min-api "$MIN_SDK" \
    --lib "$ANDROID_JAR" \
    --output "$(wp "$BUILD")" \
    "$(wp "$BUILD/classes.jar")"

[ -f "$BUILD/classes.dex" ] || die "classes.dex yaratilmadi"

say "6/7  classes.dex ni APK ichiga qo'shish"
"$PYTHON" "$PROJ/tools/add_dex.py" "$BUILD/app-unsigned.apk" "$BUILD/classes.dex" \
    "$BUILD/app-with-dex.apk"

# ------------------------------------------------- tekislash va imzolash
if [ ! -f "$KEYSTORE" ]; then
    say "Kalit do'koni yaratilmoqda (bir martalik)"
    mkdir -p "$(dirname "$KEYSTORE")"
    "$KEYTOOL" -genkeypair \
        -keystore "$(wp "$KEYSTORE")" \
        -storepass "$KS_PASS" -keypass "$KS_PASS" \
        -alias "$KS_ALIAS" \
        -keyalg RSA -keysize 2048 -validity 10950 \
        -dname "CN=Uygot, OU=Shaxsiy, O=Uygot, L=Toshkent, C=UZ"
fi

say "7/7  Tekislash va imzolash"
rm -f "$BUILD/app-aligned.apk"
"$ZIPALIGN" -p -f 4 "$(wp "$BUILD/app-with-dex.apk")" "$(wp "$BUILD/app-aligned.apk")"

"$APKSIGNER" sign \
    --ks "$(wp "$KEYSTORE")" \
    --ks-pass "pass:$KS_PASS" \
    --key-pass "pass:$KS_PASS" \
    --ks-key-alias "$KS_ALIAS" \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$(wp "$OUT/Uygot.apk")" \
    "$(wp "$BUILD/app-aligned.apk")"

"$APKSIGNER" verify --verbose "$(wp "$OUT/Uygot.apk")" | head -8

say "TAYYOR:  dist/Uygot.apk  ($(du -h "$OUT/Uygot.apk" | cut -f1))"
