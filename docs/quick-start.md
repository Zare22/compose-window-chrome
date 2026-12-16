# Quick Start & Common Patterns

## 1. Process-Level Startup (`configureDesktopWindowChrome`)

Call `configureDesktopWindowChrome(...)` at the very top of `main()`, **before** `application { ... }` initializes AWT or Skiko:

```kotlin
fun main() {
    configureDesktopWindowChrome(
        macOsAppearance = MacOsAppearance.System,
        windowsRenderApiPolicy = WindowsRenderApiPolicy.PreferOpenGlOnX64,
    )
    application {
        // ...
    }
}
```

### `macOsAppearance`
Sets OpenJDK's `apple.awt.application.appearance` property on macOS:
- `MacOsAppearance.System` — follows the user's macOS light/dark setting (`"system"`).
- `MacOsAppearance.Dark` — forces dark macOS window surfaces and popups (`"NSAppearanceNameDarkAqua"`).
- `MacOsAppearance.Light` — forces light macOS appearance (`"NSAppearanceNameAqua"`).

### `windowsRenderApiPolicy`
- `WindowsRenderApiPolicy.PreferOpenGlOnX64` *(default)* — sets `skiko.renderApi = "OPENGL"` on Windows x64 (`amd64` / `x86_64`) **unless** `skiko.renderApi` system property or `SKIKO_RENDER_API` environment variable is already set. Eliminates Direct3D DXGI swapchain horizontal stretch jitter during live resize. Automatically skips Windows ARM64 (where Skiko has no OpenGL artifact) and lets Skiko fall back to `SOFTWARE_FAST` if OpenGL drivers are unavailable.
- `WindowsRenderApiPolicy.KeepDefault` — leaves Skiko's backend selection untouched.

See [Architecture & Platform Deep Dive](architecture.md#5-flicker-free-zero-jitter-resize--in-place-theme-updates) for the details behind this default and the parent/child `WM_ERASEBKGND` handling.

---

## 2. Connecting Your Design System / Material 3 Theme

`compose-window-chrome` does not depend on Material 3 — pass any colors from your theme tokens or `MaterialTheme.colorScheme`:

```kotlin
val scheme = MaterialTheme.colorScheme
val chromeColors = WindowChromeColors(
    captionBackground = scheme.surface,
    captionText = scheme.onSurface,
    buttonInk = scheme.onSurfaceVariant,
    buttonHoverBackground = scheme.surfaceVariant,
    buttonHoverInk = scheme.onSurface,
    closeHoverBackground = scheme.error,
    closeHoverInk = scheme.onError,
    windowBackground = scheme.background,
    windowBorder = scheme.outlineVariant,
)
```

`isDarkTheme` is inferred automatically from `windowBackground.luminance() < 0.5f` (or you can pass it explicitly). Updating `colors` at runtime (e.g. toggling Light ↔ Dark) updates Windows DWM immersive dark mode, caption colors, and the `WM_ERASEBKGND` resize brush **in place** without detaching or reinstalling the Win32 window hook.

---

## 3. Continuous Split-Sidebar Title Bar

A common desktop layout aligns a sidebar header with the navigation rail below while respecting macOS traffic lights on the left and Windows caption buttons on the right:

```kotlin
@Composable
fun RowScope.SplitHeaderTitleBar(sidebarWidth: Dp) {
    val chrome = LocalWindowChromeState.current
    val leadingPad = if (chrome.insets.leadingTitleBarInset > 0.dp) {
        chrome.insets.leadingTitleBarInset
    } else {
        16.dp
    }

    Row(
        Modifier
            .width(sidebarWidth)
            .fillMaxHeight()
            .background(sidebarBg)
            .padding(start = leadingPad, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppBrandLabel(focused = chrome.isWindowFocused)
    }
    Row(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .background(mainBg)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchBox(modifier = Modifier.titleBarInteractive())
    }
}
```

If you need total window width inside `titleBarContent` (for responsive sidebar collapse), add `chrome.insets.trailingCaptionWidth` to `BoxWithConstraints`'s `maxWidth`, because `titleBarContent` occupies the space to the left of the caption buttons on Windows/Linux.

---

## 4. Non-Resizable Utility Windows & Localization

- **Fixed-size tool windows:** `showMaximizeButton` defaults to `window.isResizable`, automatically hiding Maximize and disabling Windows Snap Layouts when `Window(resizable = false)` is used. You can also pass `showMinimizeButton = false` or `showMaximizeButton = false` explicitly.
- **Fullscreen behavior:** By default (`hideTitleBarInFullscreen = false`), the title bar remains visible in `WindowPlacement.Fullscreen` (preserving embedded tabs/search while disabling Windows top-edge resize/drag and collapsing macOS traffic-light insets to `0.dp`). Pass `hideTitleBarInFullscreen = true` for media or distraction-free fullscreen modes.
- **Localized accessibility labels:**
  ```kotlin
  labels = WindowChromeLabels(
      minimize = stringResource(Res.string.cd_minimize),
      maximize = stringResource(Res.string.cd_maximize),
      restore = stringResource(Res.string.cd_restore),
      close = stringResource(Res.string.cd_close),
  )
  ```
