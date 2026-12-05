#!/usr/bin/env bash
set -euo pipefail

project=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}"
: "${ORBIT_KEYSTORE:?Set ORBIT_KEYSTORE to your APK signing keystore}"
: "${ORBIT_PASSWORD_FILE:?Set ORBIT_PASSWORD_FILE to a file containing the keystore password}"
: "${ORBIT_ECJ_JAR:?Set ORBIT_ECJ_JAR to Eclipse ECJ 3.42.0}"
: "${ORBIT_BUILD_DIR:?Set ORBIT_BUILD_DIR to a writable build directory}"

build_tools="$ANDROID_HOME/build-tools/35.0.0"
android="$ANDROID_HOME/platforms/android-35/android.jar"
base="$ORBIT_BUILD_DIR/gemnium.apk"
output="${1:-$project/build/Orbit-Browser-1.0-arm64.apk}"
mkdir -p "$ORBIT_BUILD_DIR/classes" "$ORBIT_BUILD_DIR/payload" "$(dirname -- "$output")"

if [[ ! -f "$base" ]]; then
    url='https://github.com/NicoleXeon/Gemnium/releases/download/v159.0.8154.58-r1/Gemnium-159.0.8154.58-r1-arm64-v8a.apk'
    curl --fail --location --retry 2 --silent --show-error "$url" --output "$base.partial"
    mv "$base.partial" "$base"
fi
(
    cd "$ORBIT_BUILD_DIR"
    sha256sum --check <<< 'a87fa4b6268952b2b9da8b530bd4c6cf85f2661b569f3c2af4d63a43aef179ed  gemnium.apk'
)
"$build_tools/apksigner" verify "$base"

# ECJ uses the installed JDK for Java types and the SDK jar for Android types.
# Remove duplicate Java platform classes from the compiler-only copy.
android_classes="$ORBIT_BUILD_DIR/android-classes.jar"
if [[ ! -f "$android_classes" ]]; then
    python - "$android" "$android_classes" <<'PYCLASSES'
from sys import argv
from zipfile import ZIP_DEFLATED, ZipFile

prefixes = ("android/", "dalvik/", "org/json/", "org/xmlpull/")
with ZipFile(argv[1]) as source, ZipFile(argv[2], "w", ZIP_DEFLATED) as result:
    for name in source.namelist():
        if name.endswith(".class") and name.startswith(prefixes):
            result.writestr(name, source.read(name))
PYCLASSES
fi

java -jar "$ORBIT_ECJ_JAR" -proc:none -17 -classpath "$android_classes" -d "$ORBIT_BUILD_DIR/classes" \
    "$project/app/src/main/java/io/orbit/browser/Address.java" \
    "$project/app/src/main/java/io/orbit/browser/OrbitActivity.java"
mapfile -t classes < <(find "$ORBIT_BUILD_DIR/classes" -name '*.class' -type f | sort)
"$build_tools/d8" --release --min-api 29 --lib "$android" \
    --output "$ORBIT_BUILD_DIR/payload" "${classes[@]}"
python - "$project" "$ORBIT_BUILD_DIR" <<'PY'
from pathlib import Path
import sys
from zipfile import ZipFile

project, build = map(Path, sys.argv[1:])
assets = project / "app/src/main/assets"
with ZipFile(build / "orbit-ui.zip", "w") as package:
    package.write(build / "payload/classes.dex", "classes.dex")
    for image in sorted((assets / "orbit").glob("*.png")):
        package.write(image, f"assets/orbit/{image.name}")
PY

python "$project/tools/compose_apk.py" "$base" "$ORBIT_BUILD_DIR/orbit-ui.zip" "$ORBIT_BUILD_DIR/unsigned.apk"
"$build_tools/zipalign" -f -P 16 4 "$ORBIT_BUILD_DIR/unsigned.apk" "$ORBIT_BUILD_DIR/aligned.apk"
"$build_tools/apksigner" sign --ks "$ORBIT_KEYSTORE" --ks-key-alias orbit \
    --ks-pass "file:$ORBIT_PASSWORD_FILE" \
    --v4-signing-enabled false --out "$output" "$ORBIT_BUILD_DIR/aligned.apk"
"$build_tools/apksigner" verify --verbose "$output"
"$build_tools/zipalign" -c -P 16 4 "$output"
