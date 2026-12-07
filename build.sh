#!/usr/bin/env bash
#
# Uyg'ot — APK qurish (Gradle'siz: aapt2 + javac + d8 + zipalign + apksigner).
#
# Talablar:
#   $SDK/jdk-17.0.13+11   — JDK 17
#   $SDK/android-35       — android.jar (API 35)
#   $SDK/android-15       — build-tools r35
#
# Ishlatish:  bash build.sh
#
set -e

PROJ="$(cd "$(dirname "$0")" && pwd)"
SDK="/c/Users/user/android-build-tools"

JAVA_HOME_DIR="$SDK/jdk-17.0.13+11"
BT="$SDK/android-15"
PLATFORM="$SDK/android-35"

export JAVA_HOME="$(cygpath -m "$JAVA_HOME_DIR")"
export PATH="$JAVA_HOME_DIR/bin:$PATH"

AAPT2="$BT/aapt2.exe"
D8="$BT/d8.bat"
ZIPALIGN="$BT/zipalign.exe"
APKSIGNER="$BT/apksigner.bat"

ANDROID_JAR="$(cygpath -m "$PLATFORM/android.jar")"


# Python 3 (add_dex.py va make_icons.py uchun). PYTHON o'zgaruvchisi bilan
# qo'lda ko'rsatish mumkin: PYTHON=/path/to/python bash build.sh
if [ -z "${PYTHON:-}" ]; then
    for cand in python3 python py /c/Python32-64/python.exe                 /c/Python311/python.exe /c/Python312/python.exe; do
        if command -v "$cand" >/dev/null 2>&1; then PYTHON="$cand"; break; fi
    done
fi
if [ -z "${PYTHON:-}" ]; then
    echo "XATO: Python 3 topilmadi. PYTHON=... qilib ko'rsating." >&2
    exit 1
fi
MIN_SDK=26
TARGET_SDK=35

BUILD="$PROJ/build"
OUT="$PROJ/dist"
KEYSTORE="$PROJ/keystore/uygot.jks"
KS_PASS="${UYGOT_KS_PASS:-uygot2026}"
KS_ALIAS="uygot"

say() { printf '\n\033[1;33m==> %s\033[0m\n' "$1"; }

# ----------------------------------------------------------------- tozalash
say "Tozalash"
rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$OUT"

# -------------------------------------------------------------- belgilar
if [ ! -f "$PROJ/res/mipmap-mdpi/ic_launcher.png" ]; then
    say "0/7  Ilova belgilari"
    "$PYTHON" "$PROJ/tools/make_icons.py" "$PROJ/res"
fi

# ------------------------------------------------------- 1) resurslar
say "1/7  Resurslar kompilyatsiyasi (aapt2 compile)"
"$AAPT2" compile --dir "$(cygpath -m "$PROJ/res")" -o "$(cygpath -m "$BUILD/res.zip")"

say "2/7  Resurslarni bog'lash (aapt2 link)"
"$AAPT2" link \
    -o "$(cygpath -m "$BUILD/app-unsigned.apk")" \
    -I "$ANDROID_JAR" \
    --manifest "$(cygpath -m "$PROJ/AndroidManifest.xml")" \
    -R "$(cygpath -m "$BUILD/res.zip")" \
    --java "$(cygpath -m "$BUILD/gen")" \
    --min-sdk-version "$MIN_SDK" \
    --target-sdk-version "$TARGET_SDK" \
    --auto-add-overlay \
    --no-version-vectors

# ------------------------------------------------------------- 2) Java
say "3/7  Java kompilyatsiyasi (javac)"
find "$PROJ/src" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
: > "$BUILD/sources.win.txt"
while IFS= read -r f; do cygpath -m "$f" >> "$BUILD/sources.win.txt"; done < "$BUILD/sources.txt"

"$JAVA_HOME_DIR/bin/javac" \
    -encoding UTF-8 \
    -source 8 -target 8 \
    -nowarn \
    -bootclasspath "$ANDROID_JAR" \
    -classpath "$ANDROID_JAR" \
    -d "$(cygpath -m "$BUILD/classes")" \
    "@$(cygpath -m "$BUILD/sources.win.txt")"

if [ ! -d "$BUILD/classes/uz/uygot/alarm" ]; then
    echo "XATO: javac natija bermadi" >&2
    exit 1
fi

say "4/7  classes.jar"
"$JAVA_HOME_DIR/bin/jar" --create --file "$(cygpath -m "$BUILD/classes.jar")" \
    -C "$(cygpath -m "$BUILD/classes")" .

# ------------------------------------------------------------------ 3) dex
say "5/7  Dex (d8)"
"$D8" --release \
    --min-api "$MIN_SDK" \
    --lib "$ANDROID_JAR" \
    --output "$(cygpath -m "$BUILD")" \
    "$(cygpath -m "$BUILD/classes.jar")"

[ -f "$BUILD/classes.dex" ] || { echo "XATO: classes.dex yaratilmadi" >&2; exit 1; }

say "6/7  classes.dex ni APK ichiga qo'shish"
"$PYTHON" "$PROJ/tools/add_dex.py" "$BUILD/app-unsigned.apk" "$BUILD/classes.dex" \
    "$BUILD/app-with-dex.apk"

# ------------------------------------------------- 4) tekislash va imzolash
if [ ! -f "$KEYSTORE" ]; then
    say "Kalit do'koni yaratilmoqda (bir martalik)"
    mkdir -p "$(dirname "$KEYSTORE")"
    "$JAVA_HOME_DIR/bin/keytool" -genkeypair \
        -keystore "$(cygpath -m "$KEYSTORE")" \
        -storepass "$KS_PASS" -keypass "$KS_PASS" \
        -alias "$KS_ALIAS" \
        -keyalg RSA -keysize 2048 -validity 10950 \
        -dname "CN=Uygot, OU=Shaxsiy, O=Ahatov Javohirxon, L=Toshkent, C=UZ"
fi

say "7/7  Tekislash va imzolash"
rm -f "$BUILD/app-aligned.apk"
"$ZIPALIGN" -p -f 4 \
    "$(cygpath -m "$BUILD/app-with-dex.apk")" \
    "$(cygpath -m "$BUILD/app-aligned.apk")"

"$APKSIGNER" sign \
    --ks "$(cygpath -m "$KEYSTORE")" \
    --ks-pass "pass:$KS_PASS" \
    --key-pass "pass:$KS_PASS" \
    --ks-key-alias "$KS_ALIAS" \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$(cygpath -m "$OUT/Uygot.apk")" \
    "$(cygpath -m "$BUILD/app-aligned.apk")"

"$APKSIGNER" verify --verbose "$(cygpath -m "$OUT/Uygot.apk")" | head -8

say "TAYYOR:  dist/Uygot.apk  ($(du -h "$OUT/Uygot.apk" | cut -f1))"
