# Verifying Liquid Glass

Use the repository root and the checked-in wrapper. For the complete target matrix, use macOS with Xcode, the Gradle daemon's JDK 21 toolchain and Android SDK 37.1. Set `ANDROID_HOME` or use an untracked `local.properties` with `sdk.dir`. The [version catalog](../gradle/libs.versions.toml) pins Kotlin 2.5.0, Compose Multiplatform 1.13.0 and Android Gradle Plugin 9.3.1. Add `--offline` when dependencies are already cached.

## Compile and compare the API

```sh
git diff --check
sh -n verification/consumer.sh
./gradlew --max-workers=2 :liquidglass:checkKotlinAbi \
  :liquidglass:compileCommonMainKotlinMetadata :liquidglass:compileAndroidMain \
  :liquidglass:compileKotlinJvm :liquidglass:compileKotlinIosArm64 \
  :liquidglass:compileKotlinIosSimulatorArm64 :liquidglass:compileKotlinJs \
  :liquidglass:compileKotlinWasmJs
./gradlew --max-workers=2 :shared:compileCommonMainKotlinMetadata \
  :shared:compileAndroidMain :shared:compileKotlinJvm :shared:compileKotlinIosArm64 \
  :shared:compileKotlinIosSimulatorArm64 :shared:compileKotlinJs :shared:compileKotlinWasmJs \
  :androidApp:compileDebugKotlin :desktopApp:compileKotlin \
  :webApp:compileKotlinJs :webApp:compileKotlinWasmJs
```

Expect all requested tasks to succeed. Review any ABI difference against the [checked-in API](../liquidglass/api) and assess downstream impact before updating a baseline. These commands compile Kotlin. They do not build the Swift host, measure rendering performance or exercise interactions.

## Check the consumer

With a matching file repository from the [local audit](publishing.md#local-audit), run the following command.

```sh
sh verification/consumer.sh --compile-only
```

Expect 24 Kotlin snippets from the [guide](../liquidglass/README.md) to compile in a fresh external project for common metadata and six targets. The flag skips publication and the JVM rendering test. A source project dependency can check API use during development, but only a separate consumer resolving the artifacts checks Maven variant selection.

## Manual checks

Use the [shared gallery](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/App.kt) on each target. Record the revision, device, OS or browser, display scale, observed backend and preferences with each finding.

| Case | Expected result |
| --- | --- |
| Glass surface → Pan waves, then Diagnostics → Pan grid | With supported shaders, lines bend inside the rim and labels stay sharp. The scene tracks the lens during resizing. |
| Android API 24–32 and hardware-accelerated API 33+ | Older devices show undistorted replay with lighting. On newer hardware check the backend badge for AGSL or investigate fallback. |
| Desktop JVM and iOS arm64 device and Simulator | Check for SkSL on supported surfaces. Resize or rotate and verify lens alignment, safe areas and keyboard focus. |
| JS and Wasm JS in WebGL2 browsers | Check both builds at different pixel densities. On context loss the gallery shows a pause message. After restoration the selected example should return. |
| Force fallback, Reduce transparency and Reduce motion separately | Bypass replay, replace the backing with opaque white, or skip decorative motion respectively. Selecting a tab or invoking an action should still work. |
| [First lens](../liquidglass/README.md#first-lens) with stateful content in both slots | Change host preferences while editing a value. Both slots retain remembered values. Turning sampling back on restores the effect where supported. |
| Dialog, popover and menu | Check focus entry, Escape or Back, outside dismissal and return to the opener. Keyboard and assistive actions should reach the intended control once. |
| Large text, screen reader and high contrast | Labels and status changes remain understandable. Verify readable text, localized action names, focus indicators, touch targets and a non-gesture way to confirm. |
| Repeated scrolling and overlay open/close | Profile frame time and memory on representative devices. Compare zero blur, normal and forced fallback. Investigate sustained growth or dropped frames before release. |

## Release checklist

- [ ] Review the clean source revision, credits, release notes, ABI and all target compiles. Complete manual checks and review outstanding failures.
- [ ] Verify the local audit with the standalone consumer. Record which revision produced the artifacts.
- [ ] **Stop while unlicensed.** Obtain explicit license approval and distribution authorization. Check the root license against the approved metadata, then confirm namespace control and version availability for all seven modules.
- [ ] Follow the [publishing procedure](publishing.md) for staging and signing only after approval. Recompile the consumer against staged artifacts and inspect coordinates, POMs, variant links, documentation, sources, checksums and signatures.
- [ ] Confirm the public tag matches the reviewed revision and the license link resolves. Obtain release authorization before any upload. Verify Portal validation before publication and resolve the root coordinate from Central in a clean consumer before announcing availability.
