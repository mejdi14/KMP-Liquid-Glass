#!/bin/sh
# Run from the checkout root. The fixture has its own settings and no included builds.
set -eu
compile_only=false
offline=
repo=
version=
while [ "$#" -gt 0 ]; do
    case "$1" in
        --compile-only) compile_only=true ;;
        --offline) offline=--offline ;;
        --repo) shift; repo=${1:?Expected an absolute Maven repository path} ;;
        --release-version) shift; version=${1:?Expected a release version} ;;
        *) echo "Unexpected option: $1" >&2; exit 2 ;;
    esac
    shift
done

# Do not forward arbitrary Gradle tasks. Compile-only reads an existing repository.
if [ "$compile_only" = false ]; then
    if [ -n "$repo$version" ]; then
        echo "Use --compile-only to select an existing repository or release" >&2
        exit 2
    fi
    ./gradlew --max-workers=2 $offline :liquidglass:publishAllPublicationsToAuditRepository
fi
if [ -n "$version" ]; then
    repo=${repo:-"$PWD/liquidglass/build/central-maven"}
else
    repo=${repo:-"$PWD/liquidglass/build/audit-maven"}
fi
case "$repo" in
    /*) [ -d "$repo" ] || { echo "Missing Maven repository: $repo" >&2; exit 2; } ;;
    *) echo "--repo must be an absolute path" >&2; exit 2 ;;
esac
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

set -- compileCommonMainKotlinMetadata compileAndroidMain compileKotlinJvm \
    compileKotlinIosArm64 compileKotlinIosSimulatorArm64 compileKotlinJs compileKotlinWasmJs
if [ "$compile_only" = false ]; then set -- "$@" jvmTest; fi
./gradlew -p "$work" --max-workers=2 --no-build-cache $offline \
    "-PglassRepo=$repo" "-PglassReleaseVersion=$version" "$@"
