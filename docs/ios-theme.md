# iOS Appearance Theme (`Glasmio`)

This document summarizes the architecture, implemented subsystems, build configuration, verification status, and follow-up backlog for OpenMiuiHome's secondary **iOS** appearance theme built with [Glasmio](https://github.com/neoruaa/Glasmio).

## 1. Design Principles & Isolation Boundaries

- **HyperOS (`miuix`) Default Unchanged**: `Preference.APPEARANCE` defaults to `"miuix"`. When `"miuix"` is active, no Glasmio theme or backdrop host is composed on the launcher surface, and all HyperOS layout, glass, recents, and transition paths run unchanged.
- **Non-Destructive Switching**: Toggling `Appearance style` between `"miuix"` and `"ios"` never mutates persisted workspace items, coordinates, grid rules, saved layouts, folders, widgets, stacks, or HyperOS-only preferences (`RECENTS`, `SEARCH`, `SPEED`, `FILL`, `LOCK`, `NO_WORD`, etc.).
- **Dedicated Package**: All iOS-specific UI, geometry, Liquid Glass backdrop wiring, and motion constants live under `app/src/main/kotlin/com/miui/home/theme/ios/`:
  - `IosBackdrop.kt` — `LocalIosAppearance`, `IosWallpaperBackdropHost` (`GlasmioTheme` with `GlassAppearance(liquidGlassEnabled = true, adaptiveColorScheme = true)` + `GlasmioBackdropHost`), and `IosGlassChrome` (`NavigationGlassMaterial.Clear`).
  - `IosSettings.kt` — Glasmio scaffold (`GlasmioPinnedListPage`, `GlasmioGroupedList`, `GlasmioPreferenceEntry` + `GlasmioPopUpButton`, `GlasmioSwitchPreference`) showing the top `Appearance style` switcher, native iOS Home Screen settings (`Newly Downloaded Apps`, `Notification Badges -> Show in App Library`, `Search -> Show on Home Screen`), and host entries (`Default launcher` on standalone flavor, `About`, `Open source license`).
  - `IosGeometry.kt` — Phone icon size buckets (`56 / 60 / 64 / 68 dp`), horizontal alignment tying desktop icon columns and multi-cell widgets/folders flush to Dock outer icons, equal left/right/bottom Dock margins in gesture mode, and concentric Dock continuous corner radius.
  - `IosHomeChrome.kt` — Clear Liquid Glass Dock platter, unified Clear Liquid Glass Search Pill / `GlasmioPageControl` capsule (morphing smoothly in width to hold page dots inside the same glass pill, supporting iOS horizontal drag-scrub across Home pages with selection haptics even starting from the Search pill state), edit-mode jiggle (`±0.4 dp`, `±1.72°`), Clear Liquid Glass close badges (`-`), edit-mode top `+` / `Done` pills, and iOS notification badges.
  - `IosFolder.kt` — Compact `1×1` Clear Liquid Glass folder icon (`3×3` mini-grid with `folderPreviews` registration) and expanded floaty folder surface (`SBFloatyFolderView` / `SBFolderBackgroundView`: continuous width/height/corner-radius morph at `alpha = 1f` with no stretching or close-fade discontinuity, uniform-scale per-icon flight from closed preview slots with ZERO inner pager/padding clip so only the outer morphing rounded glass card clips both open/close flight and horizontal page swipes, `38 dp` continuous corners, Clear Liquid Glass matching the closed folder, `9 dp` background blur per `folderExpandedBackgroundHome`, `34 sp` editable title above card, balanced `3×3` paged grid, and `GlasmioPageControl` centered in the inner bottom strip). Enlarged desktop folders (`spanX > 1 || spanY > 1`) reuse OpenMiuiHome's original `FolderIcon` / `FolderSlots` implementation styled with `IosGlassChrome(NavigationGlassMaterial.Clear)` and concentric iOS continuous corners (`0.30` ratio for `1×2`/`2×1`, `0.17` for `2×2`+).
  - `IosAppLibrary.kt` — Rightmost Home Screen page with full-bleed edge-to-edge scrolling over full-screen `libraryProgress`-driven `30 dp` wallpaper blur + `0.22` dark dim (zero vertical boundary seam during horizontal swipes, cleanly blurred with zero shrunken border when entering App Switcher), floating frosted Clear Liquid Glass Search Bar (`frostRadius = 10 dp`), content-only top progressive blur (`createProgressiveBackdropBlurRenderEffect`) + `scrollEdgeContentFade` (fading/blurring only scrolled pods/list items without fading or brightening the wallpaper/dim underneath), 2-column frosted Clear Liquid Glass category pods (`Suggestions`, `Recently Added`, `DrawerCategories`, `Other`), and `SBHLibraryPodIconZoomAnimator`-aligned expanded category view (`SBHLibraryPodFolderView`: NO glass box behind expanded apps, vertically centered title + 4-column grid in safe area with full-bleed scrolling for large categories, background pods & search bar zoom `1.0 -> 0.80` and fade out, pod glass plate crossfades out during transition, and pod/mini-cluster icons fly with uniform scale from exact slot coordinates into the 4-column grid while overflow icons emerge radially). Vertical gestures on the App Library page are isolated from desktop shade/search interceptors.
  - `IosWidgetStack.kt` — Vertical cyclic widget stack with Clear Liquid Glass frame, per-frame travel scale (`1 - 46 / W`) and tracking inset (`1 - 6 / W`), and bare trailing-edge vertical floating dots (no glass capsule) rendered outside `captureWidget` so they are never clipped and auto-hide after `800 ms`.
  - `IosContextMenu.kt` — Dim-only backdrop scrim (no blur on desktop or wallpaper), lifted anchor preview (label hidden), and `GlasmioContextMenu(compact = true)` placed via measured `Modifier.layout` bounds using iOS open/close springs and SF Symbols.
  - `IosMotion.kt`, `IosGenieModel.kt` & `IosGenieTransition.kt` — Pure iOS 27.2 fluid spring laws (`TransitionMotion`, `WorkspaceSpring`, `WallpaperSpring`, `SurfaceAnimation`), exact 19-spring Genie geometry & analytical oscillator solver (`GenieAnimation`: 18 3×3 vertex springs + 1 progress spring, critically damped `ζ = 1.0`, `0.24 s` open / `0.336 s` close, directional `sqrt` spatial weighting, B/K/T scale & position compensation, `ContourMesh` aspect adaptation, `genieHostViewportForIcon`, and full 19-state velocity-preserving `retarget`), dedicated `THREAD_PRIORITY_DISPLAY` 120 Hz GPU renderer (`HardwareRenderer` + 4-cell 8-triangle barycentric AGSL shader on a dedicated `SurfaceControl` with gesture pre-capture, cold-start transparent-buffer guard & live refresh, atomic commit-gated handoff/release, and automatic `SFAnimation` V3 fallback for secure/landscape/widget windows), and Deck App Switcher (`RecentLayout("ios_deck")`) equations (`0.70` card scale, `centerY = 0.49 * H`, `step = 0.123`, `perspective = 8.5`, `magnification = 1 + depth * 0.12`, `29 dp` header icon, `8 dp` icon-label gap, `10 dp` header-snapshot gap, card shadow & touch press scale `1.03`, hiding HyperOS memory/clear-all chrome on phone).

## 2. Host Integration Seams

Minimal guarded seams connect the iOS theme into the host launcher:

- **Preferences**: `Preference.APPEARANCE` (`"appearance_style"`, default `"miuix"`), `Preference.IOS_SHOW_SEARCH` (`"ios_show_home_search"`, default `true`), `Preference.IOS_LIBRARY_BADGES` (`"ios_badges_in_app_library"`, default `false`) in `model/HomeSettings.kt`.
- **Settings**: Top `GlassDropdownPreference` row in `settings/HomeSettingsActivity.kt` (`miuix` mode), delegating to `IosSettingsHost` when `state.iosAppearance && !state.simple`.
- **Desktop & Chrome**: `HomeTheme.kt` (wraps in `IosWallpaperBackdropHost` only when `iosActive` and routes `WorkspaceGlass` / `WidgetBackground` to Glasmio `IosGlassChrome(NavigationGlassMaterial.Clear)` so every glass widget — `HostedWidget`, `ThemeWidget`, `SystemMaml`, and `SuggestionWidget` — shares unified Clear Liquid Glass), `Geometry.kt` (computes `IosDesktopMetrics` on phone and aligns multi-cell items + gesture-mode Dock bottom inset), `ContinuousCorners.kt` (`0.26` icon/folder ratio, `0.17` widget/large-folder ratio), `WidgetController.kt`, `ThemeWidget.kt`, `SystemMaml.kt`, `Icons.kt`, `IconLight.kt`, `WorkspaceItems.kt`, `Folders.kt`, `FolderMotion.kt`, `WidgetStack.kt`, `ShortcutMenu.kt`, `Interactions.kt`, and `HomeScreen.kt` (App Library rightmost page, wallpaper blur on App Library swipe, and gesture-bar hiding in gesture navigation mode while preserving 3-button navigation).
- **Transitions & Recents**: `TransitionMotion.kt`, `SurfaceAnimation.kt`, `HomeMotion.kt`, `HomeTransitions.kt`, `SwipeUpTransition.kt`, `IslandTransition.kt`, `WallpaperMotion.kt`, `OverviewMotion.kt`, `RecentCarousel.kt`, and `RecentsActivity.kt`.

## 3. Dependency & Build Configuration

Glasmio artifacts (`glasmio-core`, `glasmio-glass`, `glasmio-ui`, `glasmio-preference`, `glasmio-scaffold`, `glasmio-icons`) are wired in `app/build.gradle.kts` and `settings.gradle.kts`:

- **Default / CI**: Resolves `io.github.neoruaa:glasmio-*` (`0.1.7` by default, overrideable via `glasmio.version` in `gradle.properties`).
- **Local Glasmio Source Checkout (optional)**: Enable Gradle composite build substitution in gitignored `local.properties`:
  ```properties
  glasmio.source=true
  glasmio.sourceDir=/path/to/Glasmio
  ```
- **SF Symbol Trimming**: `gradle.properties` configures `glasmio.sfcompose.sourceRoots=app/src/main` and `glasmio.sfcompose.keep=...`. Any dynamically constructed SF Symbol name must be added to `glasmio.sfcompose.keep`.

## 4. Verification Status

### Verified (Build, Unit Tests, and Device Functional Checks)
- `./gradlew :app:testSystemDebugUnitTest :app:compileStandaloneDebugKotlin :app:assembleSystemRelease` passes with zero warnings, including R8 minification, resource shrinking, and `lintVital`.
- `IosThemeTest` verifies:
  - Non-destructive switching `"miuix" -> "ios" -> "miuix"` preserving workspace items, folders, widgets, stacks, and HyperOS preferences.
  - `IosDesktopMetrics` icon buckets (`60 / 64 / 68 dp`), concentric Dock corner radii, equal left/right/bottom margins in gesture mode, and exact horizontal alignment between desktop columns and Dock icons.
  - `iosStackWidgetScale` resting, travel, and tracking-inset values.
  - `RecentLayout("ios_deck")` card scale, vertical center, exponential shift, magnification, title fade, and non-regression of default `"stack"` layout.
  - Bounded settling of `TransitionMotion`, `WorkspaceSpring`, `WallpaperSpring`, and `surfaceParameters` in iOS mode.
- Overwrite-installed signed `systemRelease` APK onto a HyperOS phone (`install -r`, preserving user data) and verified via `uiautomator` & `logcat`:
  - Default `miuix` Home Settings shows top `Appearance style` dropdown defaulting to `miuix` with all HyperOS settings intact.
  - Switching to `iOS` renders the Glasmio `Home Screen & App Library` settings screen with only the appearance switcher, iOS native Home Screen sections, and `About`.
  - Desktop columns (`4×7`), widgets, large folders, and Dock icons align horizontally to the pixel (`84 / 370 / 655 / 941 px` on `1224×2912`), and Dock left/right/bottom margins match (`84 px` each to icon edge).
  - App Library rightmost page renders category pods (`Suggestions`, `Recently Added`, localized categories) with zero runtime exceptions in `logcat`.

### Pending Human Visual & Motion Acceptance
- Final subjective visual review on hardware of Clear Liquid Glass refraction/contrast across varied light/dark wallpapers, folder open/close zoom feel, expanded App Library pod morph, widget stack vertical swipe + trailing indicator, long-press context menu alignment, app open/close SurfaceFlinger morph alignment, gesture-bar hiding vs 3-button navigation, and Deck App Switcher feel.

## 5. Next-Agent Follow-Up Backlog

1. **Tablet / Folded-Unfolded Polish**: Currently phone form factor receives full iOS geometry and Deck App Switcher while tablets safely fall back to host `PadTaskGrid` and tablet layout; extend iPadOS-style Dock, grid, and App Switcher grid if requested.
2. **Edit Stack Modal**: Replicate iOS's `SBHStackConfigurationViewController` modal sheet in Glasmio when tapping "Edit Stack" from an iOS widget stack context menu (currently routes to the host stack editor).
3. **Interactive Spotlight Pull-Down**: Optionally wire downward swipe on iOS Home Screen pages to a Glasmio Spotlight overlay while keeping status-bar edge pull for notifications/control center.
4. **App Library Drag-to-Home & Context Menu**: Support long-press context menus and drag-out-to-Home from App Library pods and A-Z list rows.
5. **CI Verification with Published Glasmio**: Verify `:app:assembleSystemRelease` and `:app:assembleStandaloneRelease` with `glasmio.source=false` once any newer Glasmio APIs used here are published to Maven Central.
