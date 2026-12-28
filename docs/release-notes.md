# Release notes

## Unreleased · proposed 0.1.0

This source preview includes `GlassSurface`, [22 components](../liquidglass/README.md#components) and a shared gallery for Android, desktop JVM, iOS arm64, JS and Wasm JS. The public API and rendering behavior may change.

- [GlassHost](../liquidglass/README.md#first-lens) combines a window overlay stack, an explicit source and scoped defaults. Reduced transparency or forced fallback skips host recording while retaining both slots' state.
- Action lenses skip decorative press feedback under reduced motion. Positional lenses release recorded strip artwork when fallback or reduced transparency disables replay.
- The [local audit](publishing.md#local-audit) continues to use `com.mejdi14:liquidglass:0.1.0-local`. The external consumer can compile guide examples from an existing file repository with `--compile-only`.

Existing explicit backdrop and overlay hosts remain available. Review [migration](../liquidglass/README.md#migration) before changing host scope or dependencies. Verify motion preferences, accessibility and frame time on the [target devices](verification.md#manual-checks).

No project license has been approved. The proposed `io.github.mejdi14:liquidglass:0.1.0` is unpublished. Follow the [release checklist](verification.md#release-checklist) before considering distribution.
