# Liquid Glass guide

[Install](#install) · [First lens](#first-lens) · [Components](#components) · [Migration](#migration) · [Rendering](#rendering) · [Troubleshooting](#troubleshooting)

## Install

In this checkout, use `implementation(project(":liquidglass"))` in `commonMain.dependencies`. The library exposes Compose runtime, UI, Foundation and Foundation Layout. It uses Navigation Event internally for Back handling. You don't need the gallery or a Material theme.

For a separate project, the **local audit** coordinate is `com.mejdi14:liquidglass:0.1.0-local`. On a Mac with Xcode, the Android SDK and the wrapper toolchain, build the local file repository from the checkout root.

```sh
./gradlew --max-workers=2 :liquidglass:publishAllPublicationsToAuditRepository
```

Add this block inside `dependencyResolutionManagement.repositories` in the consumer's `settings.gradle.kts`. Keep `google()` and `mavenCentral()` for transitive dependencies.

```kotlin-dsl
exclusiveContent {
    forRepository {
        maven { url = file(providers.gradleProperty("glassRepo").get()).toURI() }
    }
    filter { includeGroup("com.mejdi14") }
}
```

Pass `-PglassRepo=/absolute/path/to/liquidglass/build/audit-maven` on each consumer build. In `commonMain.dependencies`, add `implementation("com.mejdi14:liquidglass:0.1.0-local")`. Use the root coordinate for every target. See the [standalone consumer](../verification/consumer/build.gradle.kts) and [version catalog](../gradle/libs.versions.toml) for the plugin setup.

**Central is blocked.** The proposed `io.github.mejdi14:liquidglass:0.1.0` is unpublished. The project has no approved license. See [publishing](../docs/publishing.md) for prerequisites.

## First lens

Call `BoardingPass()` from a Compose screen. The source paints a pale field and a stripe across the center. Look where the stripe meets the edges of the lens. The text stays sharp because it draws in the foreground.

```kotlin
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassHost
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSurface

@Composable
fun BoardingPass(
    modifier: Modifier = Modifier,
    preferences: GlassPreferences = GlassPreferences(),
) {
    GlassHost(
        modifier = modifier.fillMaxSize(),
        material = GlassMaterial.Hybrid,
        preferences = preferences,
        source = {
            Box(
                Modifier.fillMaxSize().background(Color(0xFFFFEDCC)),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(22.dp).background(Color(0xFF75DAD2)))
            }
        },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            GlassSurface {
                BasicText("Pier 4 • 18:15", Modifier.padding(horizontal = 32.dp, vertical = 24.dp))
            }
        }
    }
}
```

Place one `GlassHost` at the window root outside scrolling containers. It fills the available bounds, provides material and preference defaults to both slots and installs the overlay stack. Put only scenery in `source`. Include its opaque base color to avoid compositing a translucent scene twice. Keep labels, controls and focus indicators in the trailing content slot. A separate window needs its own host.

## Components

Start with [GlassSurface](#surface-and-control-patterns) for a custom lens. The [gallery](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/App.kt) lists the following 22 examples under **Examples**. Each section includes a Kotlin snippet and a link to the matching demo.

| Use | Components |
| --- | --- |
| Display and grouping | [Card](#glasscard), [Badge](#glassbadge), [Accordion](#glassaccordion) |
| Actions | [Button](#glassbutton), [Action button](#glassactionbutton), [Button group](#glassbuttongroup), [Slide to confirm](#glassslidetoconfirm) |
| Choices and navigation | [Checkbox](#glasscheckbox), [Switch](#glassswitch), [Tabs](#glasstabs), [Tab bar](#glasstabbar), [Slider](#glassslider) |
| Data entry | [Input](#glassinput), [Select](#glassselect), [Search](#glasssearch), [Date reel](#glassdatereel) |
| Overlays | [Popover](#glasspopover), [Dropdown menu](#glassdropdownmenu), [Menu](#glassmenu), [Dialog](#glassdialog) |
| Feedback | [Toast](#glasstoast), [Sweep](#glasssweep) |

## Migration

- Use one dependency at a time. When switching from the project to the local repository, replace the project dependency, keep the `com.mejdi14.liquidglass` imports and rebuild dependent KLIBs. When a Central version becomes available, remove the local repository filter and property before switching coordinates.
- Existing `GlassSurface` overloads and explicit host pairs still work. Replace a full-window `GlassOverlayHost { GlassBackdrop(..., source = scenery) { ... } }` with `GlassHost(source = scenery) { ... }` when the screen shares one source. The examples below also show the lower-level APIs. Avoid installing a second overlay host around the same screen.
- Keep a separate `GlassBackdrop` for a content-sized source or when a lens must opt back into sampling. It always records. With `forceFallback` or `reducedTransparency`, `GlassHost` draws its source directly and makes no recording available to children. Changing either setting keeps the slots' remembered state. Nested hosts isolate their scenes and overlay stacks.
- Keep navigation, saveable state and viewport recovery in the application. Controls with their own material defaults accept explicit styling where documented.

## Rendering

- Start with `GlassMaterial.Clear` (the default), `Frosted`, `Hybrid` or `Tinted`. Use `copy` to change one instance. The KDoc defines units, limits and defaults.
- `glassBackend(preferences)` returns the preferred path. To observe an individual draw, use `GlassSurface(onBackendChanged = { backend = it }) { ... }` with a remembered backend state. The callback runs on first draw and changes. The Diagnostics screen uses this signal for its badge. Keep the callback lightweight and avoid changing the lens during drawing.
- On Android 33+ a hardware-accelerated lens can use `GlassBackend.Agsl`. It filters only the replay layer. Set `refraction = 0.dp` to remove the bend or adjust `edgeWidth` to vary the thickness of the bending band. Use zero blur for a sharp source.
- On desktop, iOS, JS and Wasm, `GlassBackend.SkSL` applies the same optical profile through a Skia runtime image filter. Each lens owns its filter snapshot. Blur uses a Gaussian with sigma equal to one third of the requested support. Set the JVM property `liquidglass.debug=true` to log shader failures. iOS debug binaries and browsers on loopback log these by default.
- On Android 24–32, Compose replays the source without distortion and adds tint and a directional rim. Software Android canvases and shader failures also take this path. Without a usable source only the surface treatment and foreground remain.
- `reducedTransparency` places white beneath the tint. `forceFallback` bypasses replay while keeping transparency available. The static lens requests no motion. Use `reducedMotion` to skip animation in moving content, as in the shared gallery.

Web hosts need WebGL2 for Compose itself. Use the viewport's density as supplied. The filter samples top-left physical pixels on the existing canvas. The [browser host](../webApp/src/webMain/kotlin/com/mejdi14/kmp_liquid_glass/main.kt) shows how the application can release a lost viewport, display a status message and restore saveable state on a new one. The library never replaces an application's viewport.

### Performance and accessibility

A recorded scene and each visible lens add drawing work. Large layers, wide blur regions and rapidly changing sources can raise memory use and frame time. Share a host, keep scenery simple and start with zero blur. Measure on representative hardware before using many overlapping lenses. A single lens can skip sampling, but only a host-wide bypass also avoids the host recording.

Map platform or in-app choices to `GlassPreferences` yourself. All flags default to false. Reduced motion suppresses decorative effects such as press feedback. It cannot stop animation supplied by your app. Keep an explicit selected, loading or success state. Check contrast over moving content, large text, focus order and touch targets. Give icon actions a localized name. Provide a keyboard or accessible action for custom gestures. Verify screen reader output on each target.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Flat or missing refraction | Use a stripe in the source. Check host and lens size, overlap, hardware acceleration, preferences and the actual backend. A uniform color has no detail to bend. |
| Text appears twice or moves | Move it out of the source. Paint an opaque base in the source and draw foreground content once. |
| Popup has a solid background | Keep the trigger and overlay inside the same window and host. An unhosted popup cannot sample another window. |
| No matching dependency variant | Check the root coordinate, repository path and target. Rebuild the audit repository from the same revision and avoid mixing local and project dependencies. |
| A frame stalls while scrolling | Compare the same scene with forced fallback, fewer lenses and blur disabled. Profile source drawing separately. |

To inspect the effect in the gallery, leave **Force fallback** and **Reduce transparency** off. On **Glass surface**, hover or press a sample, then choose **Pan waves**. Follow a bright wave across the rim. On a shader backend it bends in a 16 dp band on the clear preset, with up to 15 dp of displacement. The bevel transmits more of the scene than the center, where the configured tint adds contrast. A flat, single-color background has no detail to bend.

See the [gallery](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/App.kt) and [verification guide](../docs/verification.md). The lens proportions and separation of moving scenery from sharp content take inspiration from [Liquid Glass UI](https://liquidglass.onemorethink.dev/docs) and its [repository](https://github.com/bilalgursen/liquid-glass). The Kotlin implementation and calibration art were created for this project.

## Surface and control patterns

`GlassSurface { ... }` wraps its content without adding a role, action or pointer handler. The caller's modifier belongs on the outer surface. Supply a size or a measuring child. Keep focus rings and labels in the foreground. Give labels an opaque or high-contrast backing when the scene can be busy. A lens cannot infer the contrast of arbitrary content.

To style a subtree, use `CompositionLocalProvider(LocalGlassMaterial provides GlassMaterial.Hybrid, LocalGlassPreferences provides preferences) { ... }`. The defaults are Clear and all preferences off. A control can inherit either independently. A surface's own overrides affect that lens alone. Use a scoped default or pass a material copy. Set `cornerRadius = Dp.Infinity` for a capsule, `0.dp` for a rectangle, or omit it to inherit the material radius.

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.mejdi14.liquidglass.GlassPress
import com.mejdi14.liquidglass.GlassSurface
import com.mejdi14.liquidglass.LocalGlassMaterial

@Composable
fun LensBody(
    modifier: Modifier,
    currentPress: () -> GlassPress?,
    foreground: @Composable () -> Unit,
) {
    GlassSurface(
        modifier = modifier,
        material = LocalGlassMaterial.current.copy(highlight = 0.85f),
        cornerRadius = Dp.Infinity,
        press = currentPress,
        content = foreground,
    )
}
```

- The control owns Foundation input, focus, cancellation and semantics. Read snapshot state in the provider, e.g. `press = { point.value?.let { GlassPress(it, progress.value) } }`. Use lens-local pixels and progress from 0 to 1. `GlassPress()` centers keyboard feedback. Return null on release, disable or cancellation. Reduced motion skips the provider, so handle functional feedback independently.
- Pressure adds a clipped glow on all renderers. In both shader adapters it also softens displacement near the press without increasing the sampling radius. A progress of zero resets the optics. No animation clock or event collection runs inside a surface.
- Use `sampleBackdrop = false` for one tint-only lens, or `GlassPreferences(forceFallback = true)` across a subtree. Reduced transparency always disables sampling and makes the interior opaque. For independent underlays put a nested `GlassBackdrop` around that group. Only the explicit source slot is captured. Nested surfaces in an overlay share its original source.
- See [SurfaceDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/SurfaceDemo.kt) for four concurrent variants, scoped defaults and genuine missing input. The gallery's **Examples → Diagnostics** opens the labeled grid.

## GlassCard

Use `GlassCard` in a `GlassBackdrop` overlay for a short stack of text or controls. The default adds 16 dp of padding and a frosted lens with a 60% white tint. Pair it with dark ink. Passing a material replaces the entire preset. For a clear lens, check text contrast across the full range of scenery.

```kotlin
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassCard
import com.mejdi14.liquidglass.GlassMaterial

@Composable
fun Sunset() {
    GlassCard {
        BasicText("Sunset")
        BasicText("19:42")
    }
}

@Composable
fun TideSummary(action: @Composable () -> Unit) {
    GlassCard(
        material = GlassMaterial.Clear,
        cornerRadius = 32.dp,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
    ) {
        BasicText("Tide chart")
        action()
    }
}
```

The card inherits `LocalGlassPreferences`. It leaves the foreground unclipped and adds no action. Put a button in the slot or apply `Modifier.clickable` to make the whole card actionable. Changing the source updates the stationary lens automatically. A static source needs no frame loop. Without a host, the card keeps its tint, lighting and content.

In **Examples → Glass card**, scroll the hourly stripes or press **Next hour**. Switch materials and corner sizes on the tide chart and compare the default sunset card over the waves. [CardDemo.kt](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/CardDemo.kt) shows both uses. The optical behavior takes inspiration from [Liquid Glass UI Card](https://liquidglass.onemorethink.dev/docs/card).

## GlassButton

Put a button in a `GlassBackdrop` overlay for live refraction. Its default capsule has clear optics, a light veil for dark ink and a minimum target of 48 dp when space allows. A disabled button uses muted gray. A custom material replaces both presets. Choose foreground colors for your tint and check them against the brightest and darkest parts of the scene.

```kotlin
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassMaterial

@Composable
fun Back(onBack: () -> Unit) {
    GlassButton(onClick = onBack) { BasicText("Back") }
}

@Composable
fun SaveStop(name: String, onSave: () -> Unit, icon: @Composable () -> Unit) {
    GlassButton(
        onClick = onSave,
        contentDescription = name,
        contentPadding = PaddingValues(12.dp),
    ) { icon() }
}

@Composable
fun Advance(onNext: () -> Unit, arrow: @Composable () -> Unit) {
    GlassButton(
        onClick = onNext,
        material = GlassMaterial.Tinted.copy(tint = Color(0xDA092B83)),
    ) {
        BasicText("Next stop", style = TextStyle(color = Color.White))
        arrow()
    }
}
```

The row merges its children into one action. Supply a localized `contentDescription` for an icon-only action or when two labels overlap during a transition. It replaces the children's semantics. Keep accessories decorative. Leave 5 dp around the capsule for the keyboard outline. Enter, Space and taps use the same callback. A parent scroll can cancel a press.

The lens swells at the press and springs back independently of layout. The button inherits `LocalGlassPreferences`. Reduced motion gives an immediate highlight. Missing input and forced fallback keep the tint and foreground. To observe gestures, remember a separate `MutableInteractionSource` per button and pass it as `interactionSource`. Replacing it resets the gesture and the slot's remembered state.

Open **Examples → Glass button** to try [ButtonDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/ButtonDemo.kt). The clear and tinted actions draw inspiration from [Liquid Glass UI Button](https://liquidglass.onemorethink.dev/docs/button).

## GlassBadge

Use a short word for a decorative status. The capsule bends its own measured text at the rim and works without a `GlassBackdrop`. Give important counts or time-sensitive information a stationary presentation with `loopsPerSecond = 0f`.

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.mejdi14.liquidglass.GlassBadge
import com.mejdi14.liquidglass.GlassBadgeSeparator

@Composable
fun ReleaseBadge() {
    GlassBadge("New")
}

@Composable
fun ForecastStatus(label: String) {
    GlassBadge(
        label = label,
        separator = GlassBadgeSeparator.Diamond,
        tint = Color(0xFF093B74),
        loopsPerSecond = 0.8f,
    )
}
```

One cycle moves a label and its separator. Hovering the capsule doubles the speed up to four cycles per second. It has no click action or keyboard stop. Assistive technology gets one full label. When the label wraps, the badge shows up to two stationary lines with ellipsis. Allow height for large type. For a translucent tint, check the ink against your scene and set a contrasting `style.color` if needed.

The badge inherits `LocalGlassPreferences`. Reduced motion centers one copy, reduced transparency backs the tint with white, and forced fallback clips the moving strip without a shader. Open **Examples → Glass badge** to compare styles and speeds in [BadgeDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/BadgeDemo.kt). The scrolling capsule draws inspiration from [Liquid Glass UI Badge](https://liquidglass.onemorethink.dev/docs/badge).

## GlassCheckbox

Use a controlled Boolean for a form choice. The label, description and 24 dp cap share one toggle target. Give the row at least 48 dp in each direction and a light background for the dark text. When omitting both strings, add a localized content description with `Modifier.semantics`.

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.mejdi14.liquidglass.GlassCheckbox
import com.mejdi14.liquidglass.GlassCheckboxShape

@Composable
fun Forecast(selected: Boolean, onSelect: (Boolean) -> Unit) {
    GlassCheckbox(selected, onSelect, label = "Morning forecast")
}

@Composable
fun TideAlert(selected: Boolean, onSelect: (Boolean) -> Unit) {
    GlassCheckbox(
        checked = selected,
        onCheckedChange = onSelect,
        label = "Low tide at the rock pools",
        description = "Remind me 30 minutes before low tide.",
        shape = GlassCheckboxShape.Circle,
        checkedColor = Color(0xFF006D68),
    )
}
```

Pointer, Space and Enter request a change. The owner can decline or reset it. The stroke reverses from its current length. The cap bends its own artwork without a `GlassBackdrop`. With `LocalGlassPreferences`, reduced motion snaps to the selected value, while forced fallback and reduced transparency draw the same choice directly in Compose.

Open **Examples → Glass checkbox** to try [CheckboxDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/CheckboxDemo.kt). The persistent lens and check draw inspiration from [Liquid Glass UI Checkbox](https://liquidglass.onemorethink.dev/docs/checkbox).

## GlassSwitch

Use a switch for a setting that takes effect immediately. Keep the Boolean in the caller and pass non-interactive content as the trailing slot. The label and track share a single action. When omitting the label, supply a localized content description with `Modifier.semantics`.

```kotlin
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.mejdi14.liquidglass.GlassSwitch

@Composable
fun Trails(visible: Boolean, onChange: (Boolean) -> Unit) {
    GlassSwitch(visible, onChange) { BasicText("Walking trails") }
}

@Composable
fun Ferries(visible: Boolean, onChange: (Boolean) -> Unit) {
    GlassSwitch(
        checked = visible,
        onCheckedChange = onChange,
        checkedColor = Color(0xFF006D68),
        thumbColor = Color(0xFFFFF1CF),
    ) { BasicText("Ferry routes") }
}
```

Allow at least 60 × 48 dp for the switch beside your content. Pick thumb and track colors with good contrast. Tap, Space and Enter request a change. A horizontal drag follows the pointer, with checked at the logical end. The knob settles back if the caller declines the change.

The moving lens samples the track directly without a surrounding `GlassBackdrop`. `LocalGlassPreferences` can skip the spring with reduced motion or keep the knob solid with reduced transparency or forced fallback. With a registered backdrop the knob refracts the scene even at rest. Without one it returns to a solid Compose knob when the motion ends. Open **Examples → Glass switch** and hold a drag near the midpoint to inspect the active renderer in [SwitchDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/SwitchDemo.kt). The motion draws inspiration from [Liquid Glass UI Switch](https://liquidglass.onemorethink.dev/docs/switch).

## GlassTabs

Use two to five short options to change a view in place. Keep the key in the caller and supply a localized label even when the visible content is an icon. Each option has one tab action. A null or missing key leaves all options unselected.

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mejdi14.liquidglass.GlassTab
import com.mejdi14.liquidglass.GlassTabs

@Composable
fun ForecastRange(range: Int?, onChange: (Int) -> Unit) {
    GlassTabs(
        options = listOf(GlassTab(1, "Day"), GlassTab(7, "Week"), GlassTab(30, "Month")),
        selectedKey = range,
        onSelectionChange = onChange,
        modifier = Modifier.semantics { contentDescription = "Forecast range" },
    )
}
```

Tap, drag and release, or use the left and right arrows. The arrows follow visual order and skip disabled options. If the row overflows, swipe to scroll and tap to select. For custom artwork pass a non-interactive trailing slot and choose colors that contrast with both the pale track and `highlightColor`.

The moving lens magnifies the strip itself without a surrounding `GlassBackdrop`. A registered backdrop keeps the selection refractive at rest. Without one the selection settles into a flat pill. `LocalGlassPreferences` can skip the spring or keep a flat highlight throughout. Open **Examples → Glass tabs** to try both rows in [TabsDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/TabsDemo.kt). The motion draws inspiration from [Liquid Glass UI Tabs](https://liquidglass.onemorethink.dev/docs/tabs).

## GlassTabBar

Use **Examples → Tab bar** for two independent four-destination bars in [TabBarDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/TabBarDemo.kt). The app owns the route. Supply a stable key, a localized label and decorative artwork for each destination. Give the group an accessible name when the context is ambiguous.

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mejdi14.liquidglass.GlassTab
import com.mejdi14.liquidglass.GlassTabBar

@Composable
fun Sections(route: String?, navigate: (String) -> Unit, icon: @Composable (String, Color) -> Unit) {
    GlassTabBar(
        destinations = listOf(
            GlassTab("map", "Map"), GlassTab("sun", "Sun"),
            GlassTab("tides", "Tides"), GlassTab("notes", "Notes", enabled = false),
        ),
        selectedKey = route,
        onNavigate = navigate,
        modifier = Modifier.semantics { contentDescription = "Coastal guide" },
        accentColor = Color(0xFF006457),
    ) { tab, ink -> icon(tab.key, ink) }
}
```

Place the bar at the bottom of the layout. It accounts for remaining horizontal and bottom safe drawing insets. Allow at least 48 dp per destination plus 12 dp of padding and keep labels short. Each label can wrap to two lines. Its full text remains accessible.

Press and slide to preview. Release over a different enabled destination to request navigation once. Dragging beyond either end stretches the drawing while the touch targets stay fixed. Release outside to cancel. Arrows, Home and End skip disabled destinations. The selected key changes only when the owner updates it.

The outer capsule samples a registered `GlassBackdrop` when available. The moving lens samples the icons and words locally. At rest, a registered backdrop keeps the selection lens active. Without one its backend indicator returns to Compose. `LocalGlassPreferences` can skip motion, reduce transparency or force fallback. The interaction draws inspiration from [Liquid Glass UI Tab Bar](https://liquidglass.onemorethink.dev/docs/tab-bar).

## GlassActionButton

Use one state per operation. The button claims the attempt synchronously and passes its handle to the host. A second press while pending or successful cannot start another attempt. Supply four localized labels, including an error that tells the user how to retry.

```kotlin
import androidx.compose.runtime.Composable
import com.mejdi14.liquidglass.GlassActionAttempt
import com.mejdi14.liquidglass.GlassActionButton
import com.mejdi14.liquidglass.GlassActionLabels
import com.mejdi14.liquidglass.GlassActionState

@Composable
fun SendInvite(state: GlassActionState, send: (GlassActionAttempt) -> Unit) {
    GlassActionButton(
        state = state,
        labels = GlassActionLabels("Send invite", "Sending", "Invite sent", "Retry invite"),
        onAction = send,
    )
}
```

Create the state with `remember { GlassActionState() }` or hoist it alongside the work. On the UI thread, call `attempt.succeed()` to keep the droplet merged or `attempt.fail()` to offer retry. Handle errors in the host. To cancel, stop the host job and call `state.reset()`. Reset also starts over after success. Late completions cannot change a newer attempt.

Allow space for the widest and tallest labels, the 48 dp droplet and the gap. The whole area is one button. Use dark ink with the default material or pass contrasting `contentColor` with a custom tint. Inside a `GlassBackdrop` the lens samples its source. Reduced motion switches shapes immediately and stops the spinner.

Open **Examples → Action button** in [ActionButtonDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/ActionButtonDemo.kt). Save trip completes immediately. Send invite waits for Deliver, Fail or Cancel. The interaction draws inspiration from [Liquid Glass UI Action Button](https://liquidglass.onemorethink.dev/docs/action-button).

## GlassSlider

Give the slider a finite value and a finite increasing range. Accept each change in the host and use the finish callback for work that should run once after editing. This example sets text size in half-point increments.

```kotlin
import androidx.compose.runtime.Composable
import com.mejdi14.liquidglass.GlassSlider

@Composable
fun TextSize(points: Float, preview: (Float) -> Unit, save: () -> Unit) {
    GlassSlider(
        value = points,
        onValueChange = preview,
        valueRange = 8f..20f,
        steps = 23,
        label = "Text size",
        valueFormatter = { "$it pt" },
        onValueChangeFinished = save,
    )
}
```

Zero steps gives continuous travel. Positive steps count stops between the endpoints. Out-of-range values clamp and ties snap upward. A tap changes the value on release. Drag horizontally for live updates or use arrows, Page Up/Down, Home and End. Vertical swipes leave scrolling to the parent. Cancelling skips the finish callback and preserves changes the host already accepted.

Use a light background and supply a localized label or content description. The optional formatter supplies both visible and spoken text. Keep units consistent across the range so the two endpoint strings can reserve the readout width. Icons are decorative. The lens samples the track and any registered scenery in one pass. A registered backdrop keeps the lens active at rest. Reduced motion skips the spring and reduced transparency shows a solid thumb.

Open **Examples → Glass slider** in [SliderDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/SliderDemo.kt) for continuous brightness and a customized text size slider. The expanding thumb draws inspiration from [Liquid Glass UI Slider](https://liquidglass.onemorethink.dev/docs/slider).

## GlassSlideToConfirm

Use a slide when a stray tap should leave the action untouched. Start on the round thumb and drag toward the opposite end. The control confirms immediately at the end or on release at or above the threshold. It springs home on an early release. The threshold defaults to 90% and must be greater than zero and at most one.

```kotlin
import androidx.compose.runtime.Composable
import com.mejdi14.liquidglass.GlassActionAttempt
import com.mejdi14.liquidglass.GlassActionLabels
import com.mejdi14.liquidglass.GlassActionState
import com.mejdi14.liquidglass.GlassSlideToConfirm

@Composable
fun CheckIn(state: GlassActionState, request: (GlassActionAttempt) -> Unit) {
    GlassSlideToConfirm(
        state = state,
        labels = GlassActionLabels("Slide to check in", "Checking in", "Checked in", "Check-in failed"),
        onConfirm = request,
    )
}
```

Hoist one state per request. Supply four localized labels. The callback receives an already pending attempt. Complete it on the UI thread with `attempt.succeed()` or `attempt.fail()`. Both outcomes stay locked until the host calls `state.reset()`. Offer a retry button that resets a rejected request. Reset ignores stale replies. Cancel any running job separately.

Enter, Space or the accessibility button action confirms without dragging. Vertical swipes scroll. Allow room for the 56 dp track to grow for wrapped labels. The thumb bends the fill and instruction together with any registered scenery. Reduced motion skips the return spring and freezes the pending indicator.

Open **Examples → Slide to confirm** in [SlideToConfirmDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/SlideToConfirmDemo.kt). Check-in succeeds immediately. The teal upgrade request accepts a 75% slide and waits for Approve or Decline. The moving lens draws inspiration from [Liquid Glass UI Slide to Confirm](https://liquidglass.onemorethink.dev/docs/slide-to-confirm).

## GlassButtonGroup

Group related commands in one lens. Give each action a unique key that survives translation and reordering. The host controls availability and receives each command independently.

```kotlin
import androidx.compose.runtime.Composable
import com.mejdi14.liquidglass.GlassButtonAction
import com.mejdi14.liquidglass.GlassButtonGroup

@Composable
fun EditHistory(canUndo: Boolean, undo: () -> Unit, redo: () -> Unit) {
    GlassButtonGroup(
        actions = listOf(
            GlassButtonAction("undo", "Undo", enabled = canUndo, onClick = undo),
            GlassButtonAction("redo", "Redo", separatorBefore = true, onClick = redo),
        ),
    )
}
```

Tab returns to the last focused key. Use arrows along the toolbar, Home or End to move, and Enter or Space to activate. Disabled commands stay discoverable. Releasing over a neighbor cancels the press. Set `orientation = Orientation.Vertical` from Compose Foundation gestures to stack the buttons.

Supply a decorative `icon` and set `revealLabel = true` to show the word on hover, focus or press. The full label remains the accessible name. Choose a light tint for dark text. To position a menu in the same root, observe the trigger's `onAnchorChanged` for its visible rectangle in root pixels. Clear the anchor on null.

Open **Examples → Button group** in [ButtonGroupDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/ButtonGroupDemo.kt). Earlier and Later adjust departure time. The vertical toolbar changes the guest count and resets the sailing. The shared highlight and label reveal draw inspiration from [Liquid Glass UI Button Group](https://liquidglass.onemorethink.dev/docs/button-group).

## GlassInput

Hoist a Foundation `TextFieldState` for one line of text, selection and IME composition. Pass a localized label. Supply a separate `clearLabel` to offer a 48 dp clear action when the field contains editable text.

```kotlin
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.ImeAction
import com.mejdi14.liquidglass.GlassInput

@Composable
fun Destination(query: TextFieldState, search: (String) -> Unit) {
    GlassInput(
        state = query,
        label = "Destination",
        clearLabel = "Clear destination",
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { search(query.text.toString()) },
    )
}
```

By default, clearing returns focus and calls `state.clearText()`. A custom `onClear` owns the edit. Use `state.edit` to replace text and selection together. Set `readOnly = true` to allow selecting and copying, or `enabled = false` to disable interaction. Both remove the clear action.

Keep `prefix` and `suffix` compact and decorative. Include units in the accessible label. Supply the complete localized `error` until the user corrects it. Increment `validationEvent` on each failed attempt to repeat the feedback with the same wording. Reduced motion skips the shake and settles the droplet immediately.

Open **Examples → Input** in [InputDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/InputDemo.kt). Clear the duration, press Enter twice, correct it and choose Reset. The frosted field and separating droplet draw inspiration from [Liquid Glass UI Input](https://liquidglass.onemorethink.dev/docs/input).

## GlassPopover

Put one `GlassOverlayHost` around the screen, outside scrolling containers. Supply a focusable trigger and open the popover from its own click. The caller owns dismissal and any values that should survive closing.

```kotlin
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPopover

@Composable
fun TripScreen(scenery: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    GlassOverlayHost {
        GlassBackdrop(Modifier.fillMaxSize(), source = scenery) {
            GlassPopover(
                expanded = open,
                onDismissRequest = { open = false },
                trigger = { GlassButton({ open = true }) { BasicText("Boarding") } },
                modifier = Modifier.padding(24.dp),
            ) {
                BasicText("Meet at Pier 4 by 18:15", Modifier.padding(20.dp))
            }
        }
    }
}
```

The trigger keeps its space while the panel is open. Tab moves into the form. Escape, Back, the accessibility dismiss action and an outside press request dismissal. Closing returns focus to the trigger if it is still mounted. For a Save button, commit the draft and set `open = false` in its click handler.

The panel sizes to its content. It can flip above the trigger, align the opposite edge or scroll within the safe area. Include padding for text and focus rings. Bound the height of any nested scrolling list. For a custom tint, pass a copy of `GlassMaterial.Frosted` and choose contrasting text. The overlay samples only the nearest explicit backdrop. Without a matching overlay host, a focusable Compose popup draws an opaque backing.

Open **Examples → Popover** in [PopoverDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/PopoverDemo.kt) for a simple detail panel and a tinted Rename form. The unfolding motion draws inspiration from [Liquid Glass UI Popover](https://liquidglass.onemorethink.dev/docs/popover).

## GlassSelect

Place the field inside the screen’s `GlassOverlayHost`. Use a `GlassBackdrop` around the form to supply scenery. The list also works without either host, using an opaque popup when it needs a separate window.

```kotlin
import androidx.compose.runtime.Composable
import com.mejdi14.liquidglass.GlassSelect
import com.mejdi14.liquidglass.GlassSelectOption

@Composable
fun PierField(pier: Int?, onPierChange: (Int) -> Unit) {
    GlassSelect(
        options = listOf(
            GlassSelectOption(2, "Pier 2", group = "North quay"),
            GlassSelectOption(3, "Pier 3", group = "North quay", enabled = false),
            GlassSelectOption(4, "Pier 4", group = "South quay"),
        ),
        selectedKey = pier,
        onSelectionChange = onPierChange,
        placeholder = "Choose a pier",
    )
}
```

Give each choice a unique, stable key. Labels may repeat. Null and missing keys show the placeholder. The checkmark follows the caller’s value, including a disabled selection. The blue outline follows keyboard navigation. Up and Down skip disabled rows, Home and End reach the boundaries, and a typed prefix moves focus. Repeat a letter to cycle matches. Enter, Space or a tap requests a different key once. Update the caller’s value to accept it. Escape, Back, Tab and outside presses close the list without a change.

Open **Examples → Select** in [SelectDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/SelectDemo.kt) for a simple route picker and grouped departures with mint frost. Choose a light tint for dark labels. The trigger width determines the list width within the safe area. The stretching connection draws inspiration from [Liquid Glass UI Select](https://liquidglass.onemorethink.dev/docs/select).

## GlassDropdownMenu

Use a dropdown for commands such as duplicating a trip or opening its details. The caller owns visibility. Wrap the screen once in `GlassOverlayHost` and place the trigger inside a `GlassBackdrop` to sample its scenery.

```kotlin
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassDropdownMenu
import com.mejdi14.liquidglass.GlassMenuItem

@Composable
fun TripActions(canDuplicate: Boolean, duplicate: () -> Unit, details: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    GlassDropdownMenu(
        expanded = open,
        onDismissRequest = { open = false },
        items = listOf(
            GlassMenuItem("duplicate", "Duplicate", enabled = canDuplicate, onClick = duplicate),
            GlassMenuItem("details", "Trip details", onClick = details),
        ),
    ) {
        GlassButton({ open = true }) { BasicText("Actions") }
    }
}
```

The first enabled command receives focus. Arrows, Home, End and typing a label prefix move it. Enter, Space or a tap requests `GlassMenuDismissReason.Command` before invoking the command once. The callback can navigate immediately. Set `open = false` on dismissal to finish the session. Escape, Back, Tab, outside presses, accessibility dismissal and anchor loss have distinct reasons. Use [GlassSelect](#glassselect) when the choice should remain selected.

To open from a whole toolbar, put a single `GlassButtonGroup` in the trigger slot and set `open = true` from its overflow action. To open from that action’s own bounds, remember a nullable `androidx.compose.ui.geometry.Rect` in state, set it from `GlassButtonAction.onAnchorChanged` including null, and pass `actionAnchor = { bounds }` to the menu. Use a light tint and keep icons and shortcut hints decorative.

Open **Examples → Dropdown menu** in [DropdownMenuDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/DropdownMenuDemo.kt). Add a stop, then use More to reverse the route. The stretching connection and toolbar overflow draw inspiration from [Liquid Glass UI Dropdown Menu](https://liquidglass.onemorethink.dev/docs/dropdown-menu).

## GlassMenu

Use a structured menu when a command list needs submenus or persistent choices. Install `GlassOverlayHost` at the window root and put the trigger inside a `GlassBackdrop` to sample its scene.

```kotlin
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import com.mejdi14.liquidglass.*

@Composable
fun MapMenu(showNames: Boolean, setNames: (Boolean) -> Unit, save: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    GlassMenu(
        expanded = open,
        onDismissRequest = { open = false },
        items = listOf(
            GlassSubmenu("layers", "Layers", listOf(
                GlassMenuCheck("names", "Place names", showNames, onCheckedChange = setNames),
            )),
            GlassMenuItem("save", "Save map", onClick = save),
        ),
    ) {
        GlassButton({ open = true }) { BasicText("Map") }
    }
}
```

- Give every entry a stable key. A `GlassMenuGroup` adds a heading and shares its panel's key space. A `GlassSubmenu` starts a new key space. Reordering preserves the open path. Removing or disabling a parent prunes that branch.
- Supply the new check value or derive each `GlassMenuRadio.selected` from one shared choice. These actions keep the menu open. A command requests dismissal before running once. `trailing = { GlassMenuShortcut("Alt+R") }` displays a hint only. Bind actual shortcuts in the host.
- Press or use the forward arrow to open a submenu. Hover opens side panels and crossing the gap keeps them open. Forward means Right in LTR and Left in RTL. The opposite arrow, Escape or Back returns one level. Up, Down, Home, End and typing move focus. Enter or Space activates the focused row.
- Panels flip at the safe edges. When another panel would cover an ancestor, the current panel shows the next page with a labeled back control. A light tint keeps the dark text readable. The menu inherits motion and transparency settings.

In **Examples → Menu**, change the guest count, then choose **Sailing → Seating → Ship side** to try two nested levels. See [MenuDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/MenuDemo.kt) for grouping, radio choices, a shortcut hint and a tinted material. The opening motion and interaction draw inspiration from [Liquid Glass UI Menu](https://liquidglass.onemorethink.dev/docs/menu).

## GlassSearch

Hoist the Foundation editor and supply matches in display order. Each source can answer immediately or run a cancellable search. This example combines local favorites with an asynchronous directory.

```kotlin
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.mejdi14.liquidglass.*

@Composable
fun FindPlace(
    state: TextFieldState,
    favorites: List<GlassSearchItem>,
    directory: suspend (String) -> List<GlassSearchItem>,
    open: (String, GlassSearchItem) -> Unit,
) {
    val query = state.text.toString()
    val local = favorites.filter { it.label.contains(query, ignoreCase = true) }
    val remote = remember(directory) {
        GlassSearchSource.Provider("directory", "Directory", search = directory)
    }
    GlassSearch(
        state = state,
        label = "Find a place",
        sources = listOf(
            GlassSearchSource.Supplied("saved", "Saved", query, GlassSearchResults.Ready(local)),
            remote,
        ),
        strings = GlassSearchStrings("Clear search", "Searching…", "No matches", "Offline"),
        onSelect = open,
    )
}
```

- Give each source a unique key and each item a key unique within its source. Use the source key and item key together for selection. The caller chooses whether to clear the editor.
- Keep provider functions stable. Providers start after 180 ms of quiet by default. Change `debounceMillis` per source, using zero for immediate work. Suspend cooperatively and keep blocking work off the UI thread. A replacement provider cancels the previous request. Reordering sources or changing a label preserves pending work.
- Supply the exact text associated with a `Supplied` answer. A different query shows loading. If your app manages requests, it owns cancellation and must discard obsolete replies, including earlier requests for identical text. Use `GlassSearchResults.Loading`, `Ready(emptyList())` or `Error` for individual source states.
- Choose a chip to search only that source. Arrow keys move the highlight, Enter or IME Search chooses a match, and Escape clears the text. Backspace or Escape on an empty field removes the filter. The editor keeps focus during arrow navigation. No provider runs for blank or composing text.

Try **Examples → Search** in the [gallery](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/SearchDemo.kt). Type `bay` in Explore for two Coral Bay results or `dawn` for a trip during a Places outage. The separating chips and growing list draw inspiration from [Liquid Glass UI Search](https://liquidglass.onemorethink.dev/docs/search).

## GlassDialog

Install one [GlassOverlayHost](#glasspopover) around the screen. Call the dialog inside the desired `GlassBackdrop` to sample its source. It occupies no space beside the opener.

```kotlin
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.mejdi14.liquidglass.*

@Composable
fun RemoveStop(remove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val opener = remember { FocusRequester() }
    GlassButton({ open = true }, Modifier.focusRequester(opener)) { BasicText("Remove stop") }
    GlassDialog(
        visible = open,
        title = "Remove this stop?",
        cancelLabel = "Keep",
        confirmLabel = "Remove",
        alert = true,
        destructive = true,
        returnFocus = opener,
        onDismissRequest = { open = false },
        onConfirm = {
            open = false
            remove()
        },
    ) { BasicText("The rest of the route will stay the same.") }
}
```

- Both modes are modal. An alert ignores outside presses. Escape, Command-period, Back, accessibility dismissal and the safe action all request cancellation. Inspect `GlassDialogDismissReason` to decide whether to close. Only the enabled confirmation calls `onConfirm`. Use `confirmEnabled` for validation or while work is pending.
- Focus starts on the safe action. For forms, pass `initialFocus` and attach that requester to the editor. Hoist its state and validate any IME submission too. Tab and Shift+Tab stay in the top panel. Supply `returnFocus` for a specific opener, especially inside a scroll container or when opening by touch.
- The body scrolls when space is limited. Bound nested lists. Long action labels stack. Use a light tint for dark text. The dialog inherits `LocalGlassPreferences`. Without a matching host the popup uses an opaque backing.

Try **Examples → Dialog** in [DialogDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/DialogDemo.kt). Change a departure, rename a trip or simulate deletion. The spring, proportions and safe alert behavior draw inspiration from [Liquid Glass UI Dialog](https://liquidglass.onemorethink.dev/docs/dialog).

## GlassAccordion

Use stable keys for each section. Update the set of open keys to accept an expansion or collapse.

```kotlin
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import com.mejdi14.liquidglass.*

@Composable
fun VisitPlan() {
    val items = listOf(
        GlassAccordionItem("meet", "Meeting point"),
        GlassAccordionItem("pack", "What to bring"),
    )
    var open by remember { mutableStateOf(setOf("meet")) }
    GlassAccordion(items, open, { open = it }) { item ->
        BasicText(if (item.key == "meet") "Pier 3, by the coral flag." else "Water and binoculars.")
    }
}
```

- The default pills open one at a time. Set `style = GlassAccordionStyle.Tiles` for full-width rows. Use `allowMultiple = true` to open several, and `collapsible = false` to keep at least one open. If no supplied key matches in required mode, the first enabled section opens. A disabled header ignores input. Its body can still be shown by the owner.
- Give the group a bounded width. Use a scrolling parent when the answers could exceed the viewport. The body leaves composition on collapse. Use `rememberSaveable` for local edits that should survive collapse and reorder, and hoist data that must outlive removal.
- Use Up, Down, Home and End on a header. Enter or Space activates it. Tab visits open controls. Escape requests collapse when allowed. The default frost supports dark text. Custom light tints should keep headings and answers readable with transparency reduced or the shader unavailable.

Open **Examples → Accordion** to try [the two gallery styles](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/AccordionDemo.kt). Check a packing item, close the list and reopen it. The expanding pills and separating tiles draw inspiration from [Liquid Glass UI Accordion](https://liquidglass.onemorethink.dev/docs/accordion).

## GlassToast

Keep one queue per host. Place the host last in a same-root overlay so the caller controls alignment, insets and safe areas.

```kotlin
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.*

@Composable
fun TicketScreen(scenery: @Composable () -> Unit) {
    val alerts = remember { GlassToastState() }
    GlassBackdrop(Modifier.fillMaxSize(), source = scenery) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            GlassButton({ alerts.show("Ticket saved") }) { BasicText("Save ticket") }
            GlassToast(alerts, Modifier.align(Alignment.BottomEnd))
        }
    }
}
```

- Call `val id = alerts.show("Checking ferry…", pending = true)` to hold a notice. On completion call `alerts.update(id, "Boarding at Pier 4", action = GlassToastAction("Details") { openTicket() })` on the UI thread. Supply the entire replacement. The action removes the message before running. Late updates return false after dismissal or eviction.
- Newest messages lead. Beyond `capacity` (default five), the oldest drops out. Tap the pile or use **Show all** to read earlier messages. Swipe either way, press Escape inside a row or use **Dismiss**. Use `alerts.dismiss(id)` for one entry or `alerts.dismissAll()` for this host.
- A visible notice gets five seconds by default. Set `durationMillis = Long.MAX_VALUE` for a persistent notice. Covered messages wait. Interaction, focus, hover and inactive windows pause the countdown. Accessibility preferences can extend it. Leaving composition cancels the timers. Reusing the queue starts fresh timers for the surviving entries.
- Localize the message, action and four host labels. Describe pending work in words. Keep a light tint for dark text. The host inherits `LocalGlassPreferences` and works without a registered backdrop.

Try **Examples → Toast** in [ToastDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/ToastDemo.kt). The two independent hosts demonstrate a tide notice and a mint stack of trip alerts. The arrival ripple and expandable stack draw inspiration from [Liquid Glass UI Toast](https://liquidglass.onemorethink.dev/docs/toast).

## GlassDateReel

Supply a date, a time, or both. Feed each accepted selection back into the reel.

```kotlin
import androidx.compose.runtime.*
import com.mejdi14.liquidglass.*

@Composable
fun DeparturePicker() {
    var departure by remember {
        mutableStateOf(GlassReelValue(GlassDate(2028, 1, 31), GlassTime(10, 15)))
    }
    GlassDateReel(
        value = departure,
        onValueChange = { departure = it },
        min = GlassReelValue(GlassDate(2028, 1, 1), GlassTime(8, 0)),
        max = GlassReelValue(GlassDate(2028, 3, 31), GlassTime(17, 45)),
        minuteStep = 15,
        hourCycle = GlassHourCycle.H12,
        dateOrder = GlassDateOrder.DayMonthYear,
    )
}
```

- The bounds cover one inclusive local interval. Supply the same date and time parts on both ends as on the selection. Times use hours 0–23 even with a separate AM/PM wheel. The caller chooses any time zone, daylight-saving gap or overlap policy and conversion to an instant.
- A positive minute step must divide 60. The reel rounds to the nearest selectable minute, with ties going forward. A combined value can carry into tomorrow. A time-only value stops at the last selectable minute. An interval containing no rows fails immediately. Displaying an out-of-range value clamps it silently.
- Drag, flick, tap a neighbor or use a mouse wheel. From January 31, turning to February previews its last day. Only the settled choice is proposed. Use Tab to move between fields, Up/Down to change one row, Page Up/Down to move five, and Home/End for the limits. Type two digits, four for a year, or A/P for the period. Enter accepts a short entry. Escape discards it.
- Set `fieldLabel` for spoken names and `formatValue` for short visible and spoken values. For example, return a localized month name at index `number - 1` for `GlassReelField.Month`. Period uses 0 for AM and 1 for PM. Set `dateOrder` and `hourCycle` explicitly when changing languages. RTL mirrors the reading order. At large font sizes a narrow reel scrolls horizontally.

Open **Examples → Date reel** in [DateReelDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/DateReelDemo.kt) for a minimal date and a bounded quarter-hour clock. The drum projection, shared band and settled updates draw inspiration from [Liquid Glass UI Date Reel](https://liquidglass.onemorethink.dev/docs/date-reel).

## GlassSweep

Keep the host around both scenes. Change the route in the callback. The host draws the outgoing scene ahead of the wave and lets the live destination show through behind it.

```kotlin
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.*

@Composable
fun SceneSwitch(scene: @Composable (Boolean) -> Unit) {
    val sweep = remember { GlassSweepState() }
    var day by remember { mutableStateOf(false) }
    Column {
        GlassSweep(sweep, Modifier.fillMaxWidth().height(280.dp)) { scene(day) }
        GlassButton(
            enabled = !sweep.isRunning,
            onClick = { sweep.begin { day = !day }?.succeed() },
        ) { BasicText("Change scene") }
    }
}
```

- For asynchronous work, reserve the turn first with `val request = sweep.begin(GlassSweepOrigin.Center, colors) { openRoute() }`. Start work only if the result is non-null. On the UI thread, call `request.succeed()` when ready or `request.fail()` to keep the current scene. You own the job. Call `sweep.cancel()` separately when abandoning it.
- One attached host accepts one request at a time. Pending work leaves the scene interactive. Success starts a 180 ms gather and calls your change once, then reveals the destination over 720 ms. Draw a loading state if its data is still arriving. A press, scroll or key inside the host finishes the reveal and reaches the live content. The caller manages destination focus.
- Only the first result counts. Cancellation or removal before the handoff discards the callback. Afterwards it ends the wave and keeps the change. Save your route separately from the transient sweep state. `progress` measures the animation and returns to zero at rest.
- Use a stable size. The host samples only its own Compose drawing. Resizing ends the effect. Reduced motion, reduced transparency, forced fallback and unavailable rendering support apply success immediately. There is no second navigation call for fallback.
- Choose any physical edge or a center ring. `GlassSweepColors` takes four colors from the deep wake to the pale rim. See **Examples → Glass sweep** in [SweepDemo](../shared/src/commonMain/kotlin/com/mejdi14/kmp_liquid_glass/SweepDemo.kt) for the default top sweep, a warm custom wave and failed work. The gather and reveal draw inspiration from [Liquid Glass UI Sweep](https://liquidglass.onemorethink.dev/docs/sweep).
