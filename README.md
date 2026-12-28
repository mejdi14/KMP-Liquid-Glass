# KMP Liquid Glass

Compose Multiplatform surfaces and controls that refract a live backdrop. Draw scenery once in `GlassHost`, then put a lens, a button or a menu above it. Labels and focus indicators stay sharp.

**Unreleased and unlicensed.** The proposed Maven Central coordinate `io.github.mejdi14:liquidglass:0.1.0` is unpublished. Central release is blocked pending license approval.

## Get started

1. Inside this checkout, add `implementation(project(":liquidglass"))` to `commonMain.dependencies`. For another project, follow the [local audit setup](liquidglass/README.md#install) for `com.mejdi14:liquidglass:0.1.0-local`.
2. Copy the [complete GlassHost example](liquidglass/README.md#first-lens) into a Compose screen.
3. Browse the [22 components](liquidglass/README.md#components), [custom surface pattern](liquidglass/README.md#surface-and-control-patterns) and [gallery source](shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/App.kt).

## Targets

| Target | Rendering path |
| --- | --- |
| Android API 24+ | Compose replay and lighting. Hardware-accelerated API 33+ can use AGSL. |
| Desktop JVM, iOS arm64 device and arm64 Simulator | Skia runtime filters (SkSL) where available. |
| Browser JS and Wasm JS | SkSL through the Compose viewport. The gallery requires WebGL2. |

Shader availability varies by device and drawing context. The fallback keeps the foreground and surface treatment. Apps supply accessibility preferences and remain responsible for contrast, navigation and state.

[Migration](liquidglass/README.md#migration) · [Performance and accessibility](liquidglass/README.md#performance-and-accessibility) · [Troubleshooting](liquidglass/README.md#troubleshooting) · [Verification](docs/verification.md) · [Release notes](docs/release-notes.md) · [Publishing](docs/publishing.md)

The optical design and interactions take inspiration from [Liquid Glass UI](https://liquidglass.onemorethink.dev/docs) by [bilalgursen](https://github.com/bilalgursen/liquid-glass).
