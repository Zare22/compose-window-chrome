# Compose Window Chrome

Native custom window chrome for **Compose Multiplatform Desktop** on Windows, macOS, and Linux — **zero JetBrains Runtime (JBR) required**, theme-agnostic, and built to preserve real OS window ergonomics.

[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

## Why Compose Window Chrome?

Compose Multiplatform Desktop sits on AWT/Swing (`JFrame`) and Skiko (`HardwareLayer`), leaving developers on standard JDKs with awkward trade-offs when building custom title bars:

| Approach | Standard JDK (No JBR) | Theme-agnostic (No UI kit) | Win11 Snap Layouts & Aero Snap | Native macOS Traffic Lights | Zero Resize Jitter / Flash |
| --- | :---: | :---: | :---: | :---: | :---: |
| Stock Compose `Window` | Yes | Yes | Yes | No custom bar | Direct3D stretch jitter on Win |
| `Window(undecorated = true)` | Yes | Yes | No | No | Manual edge resize |
| JetBrains Jewel (`DecoratedWindow`) | No (requires JBR) | No (IntelliJ UI) | Partial | Yes | JBR-managed |
| `ComposeWindowStyler` | Yes | Yes | Backdrops/tinting only | Backdrops only | N/A |
| **`compose-window-chrome`** | **Yes (JDK 17+)** | **Yes** | **Yes (`HTMAXBUTTON`)** | **Yes (`apple.awt.*`)** | **Yes** |

### Platform Capabilities

- **Windows 10 / 11:** Native Win32 borderless frame (`GWLP_WNDPROC`, `WM_NCCALCSIZE`, `WM_NCHITTEST`, `WM_ERASEBKGND`, DWM attributes) with full Aero Snap, `Win+Arrow` keyboard snapping, outer resize shadows, rounded corners, right-click system menu, maximized auto-hide taskbar clearance, **Windows 11 Snap Layouts** on Maximize hover, runtime Light/Dark theme switching without re-hooking `WndProc`, and `0px` horizontal resize jitter on Windows x64 (`OPENGL` default policy, configurable).
- **macOS:** Real native red/yellow/green traffic lights over your composable title bar via OpenJDK `apple.awt.*` properties (zero JNA/Objective-C), automatic macOS version-aware title bar alignment (`32.dp` / `80.dp` inset on macOS 26+ Tahoe; `28.dp` / `76.dp` inset on macOS 13–15), and automatic fullscreen inset collapse.
- **Linux:** Keeps native window manager decorations by default (`LinuxChromeMode.Native`) so X11, Wayland, and tiling WMs continue to work untouched, with an opt-in `LinuxChromeMode.Custom` undecorated bar + edge resize handles when desired.

## Installation

Add `hr.kotwave:compose-window-chrome` from Maven Central (already enabled in standard Compose Desktop & KMP builds):

```kotlin
// Pure JVM Compose Desktop (build.gradle.kts)
dependencies {
    implementation("hr.kotwave:compose-window-chrome:0.1.0")
}

// Kotlin Multiplatform (composeApp/build.gradle.kts)
desktopMain.dependencies {
    implementation("hr.kotwave:compose-window-chrome:0.1.0")
}
```

Requirements:
- **JDK 17+** (Temurin, Oracle, Corretto, Azul, or JBR)
- **Kotlin `2.4+`** & **Compose Multiplatform Desktop `1.11+`** (depends only on `runtime`, `foundation`, and `ui` — zero Material 2/3 or OS-specific Skiko runtime dependencies)

## Quick Start

```kotlin
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import hr.kotwave.windowchrome.CustomWindowFrame
import hr.kotwave.windowchrome.LinuxChromeMode
import hr.kotwave.windowchrome.LocalWindowChromeState
import hr.kotwave.windowchrome.MacOsAppearance
import hr.kotwave.windowchrome.WindowChromeColors
import hr.kotwave.windowchrome.configureDesktopWindowChrome
import hr.kotwave.windowchrome.shouldUseUndecoratedWindow

fun main() {
    // Call before application { ... } initializes AWT/Skiko.
    configureDesktopWindowChrome(macOsAppearance = MacOsAppearance.Dark)

    application {
        val windowState = rememberWindowState()
        val linuxChromeMode = LinuxChromeMode.Native

        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "My App",
            undecorated = shouldUseUndecoratedWindow(linuxChromeMode),
        ) {
            CustomWindowFrame(
                windowState = windowState,
                onCloseRequest = ::exitApplication,
                colors = WindowChromeColors.dark(),
                linuxChromeMode = linuxChromeMode,
                titleBarContent = {
                    val chrome = LocalWindowChromeState.current
                    val startPad = if (chrome.insets.leadingTitleBarInset > 0.dp) {
                        chrome.insets.leadingTitleBarInset
                    } else {
                        16.dp
                    }
                    Spacer(Modifier.width(startPad))
                    BasicText("My App")

                    // Mark buttons, tabs, or text fields inside the title bar with
                    // Modifier.titleBarInteractive() so clicks reach Compose instead of dragging.
                },
            ) {
                AppContent()
            }
        }
    }
}
```

### Interactive Controls in the Title Bar

Attach `Modifier.titleBarInteractive()` to any clickable, hoverable, or focusable composable inside `titleBarContent` (tabs, search bars, action buttons):

```kotlin
MyTitleBarButton(
    modifier = Modifier.titleBarInteractive(),
    onClick = onOpenSettings,
)
```

On Windows, `titleBarInteractive()` registers the composable's window-space pixel rectangle so Win32 `WM_NCHITTEST` returns `HTCLIENT` over the control and `HTCAPTION` over surrounding whitespace. On macOS and Linux, Compose pointer handling delivers clicks to interactive children automatically.

### Reading Live Chrome State

Inside `titleBarContent` or `content`, read `LocalWindowChromeState.current` (backed by `compositionLocalOf`, so focus and placement changes only recompose readers rather than the full UI tree):

- `chrome.platform` (`DesktopOs.WINDOWS`, `MACOS`, `LINUX`, `OTHER`)
- `chrome.isCustomChromeActive` (`false` when Linux uses `LinuxChromeMode.Native`)
- `chrome.isWindowFocused` (useful for subtly dimming title text when unfocused)
- `chrome.isMaximized` / `chrome.isFullscreen`
- `chrome.insets.leadingTitleBarInset` (clears macOS traffic lights; collapses to `0.dp` in fullscreen)
- `chrome.insets.trailingCaptionWidth` (matches visible Windows/Linux caption buttons)

## Run the Sample App

An interactive Compose Desktop inspector and resize calibration workbench lives in `:sample`:

```bash
./gradlew :sample:run
```

On Linux, you can also preview opt-in custom chrome mode:

```bash
./gradlew :sample:run -Dsample.linuxCustomChrome=true
```

## Documentation

- [Quick Start & Common Patterns](docs/quick-start.md) — split sidebar seams, Material 3 wiring, dynamic Light/Dark themes, tool windows, and fullscreen behavior
- [Packaging, `jlink` & macOS Notarization](docs/packaging-and-signing.md) — `jdk.unsupported` requirement, macOS Mach-O JAR signing snippet, and local composite-build testing
- [Smooth Desktop Resize Performance Guide](docs/resize-performance.md) — Windows Direct3D vs. OpenGL swapchain stretch, child-HWND `WM_ERASEBKGND`, `LazyVerticalGrid` `FixedSize` reflow, and Coil 3 resize caching
- [Architecture & Platform Deep Dive](docs/architecture.md) — how the Win32 `GWLP_WNDPROC` bridge, Skiko child-HWND pass-through, macOS `apple.awt.*`, and Linux fallback work under the hood

## Contributing

Contributions are welcome via Pull Requests against `main`. See [CONTRIBUTING.md](CONTRIBUTING.md) for the PR policy, local verification commands, and ABI check workflow.

## License

```text
Copyright 2026 Kotwave

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0
```

See [LICENSE](LICENSE) for the full text.
