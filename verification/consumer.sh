#!/bin/sh
# Run from the checkout root. The fixture has its own settings and no included builds.
set -eu
./gradlew --max-workers=2 "$@" :liquidglass:publishAllPublicationsToAuditRepository
repo="$PWD/liquidglass/build/audit-maven"
mkdir -p build
work=$(mktemp -d "$PWD/build/consumer.XXXXXXXX")
echo "Consumer: $work"
cp -R verification/consumer/. "$work/"
mkdir -p "$work/gradle" "$work/src/commonMain/kotlin"
cp gradle/libs.versions.toml gradle/gradle-daemon-jvm.properties "$work/gradle/"
cp gradle.properties "$work/"
if [ -f local.properties ]; then grep "^sdk\.dir=" local.properties > "$work/local.properties" || true; fi

# Compile the actual usage guide, one file per snippet to keep imports independent.
awk -v dir="$work/src/commonMain/kotlin" '
    /^```kotlin$/ { path = dir "/Sample" ++n ".kt"; next }
    /^```$/ && path { close(path); path = ""; next }
    path { print > path }
    END { print n " Kotlin samples"; if (path || n < 24) exit 1 }
' liquidglass/README.md

./gradlew -p "$work" --max-workers=2 --no-build-cache "$@" "-PglassRepo=$repo" \
    compileCommonMainKotlinMetadata compileAndroidMain compileKotlinJvm jvmTest \
    compileKotlinIosArm64 compileKotlinIosSimulatorArm64 compileKotlinJs compileKotlinWasmJs
