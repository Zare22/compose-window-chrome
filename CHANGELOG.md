# Changelog

All notable changes to `compose-window-chrome` are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.1.0] - 2026-12-16

### Added
- Initial public release of `hr.kotwave:compose-window-chrome`.
- `configureDesktopWindowChrome(macOsAppearance, windowsRenderApiPolicy)` for pre-AWT macOS appearance and Windows x64 `OPENGL` resize-jitter mitigation (`PreferOpenGlOnX64` default with `KeepDefault` opt-out and full `skiko.renderApi` / `SKIKO_RENDER_API` override support).
- `shouldUseUndecoratedWindow(linuxChromeMode)` helper for `Window(undecorated = ...)`.
- `WindowScope.CustomWindowFrame(...)` with theme-agnostic `WindowChromeColors` (including `.dark()` / `.light()` presets and automatic `isDarkTheme` luminance inference), `WindowChromeLabels` defaults, `showMinimizeButton`, `showMaximizeButton`, and `hideTitleBarInFullscreen`.
- `LocalWindowChromeState` and `LocalWindowChromeInsets` (backed by `compositionLocalOf` to avoid full-tree recomposition on window focus and placement changes).
- `Modifier.titleBarInteractive()` for clickable and focusable controls inside `titleBarContent`.
- **Windows:** Native Win32 borderless frame (`GWLP_WNDPROC`, Skiko child-HWND `HTTRANSPARENT` pass-through, `WM_NCCALCSIZE` with maximized auto-hide taskbar clearance, Win11 `HTMAXBUTTON` Snap Layouts, parent-only `WM_ERASEBKGND` fill with `LRESULT(1)` child pass-through, in-place Light/Dark theme updates without re-hooking `WndProc`, and native focus dimming).
- **macOS:** OpenJDK `apple.awt.*` full-window transparent title bar with native traffic lights, OS-version-aware metrics (`32.dp` / `80.dp` on macOS 26+, `28.dp` / `76.dp` on macOS 13–15), and fullscreen inset collapse.
- **Linux:** Native window manager chrome by default (`LinuxChromeMode.Native`) with opt-in undecorated custom bar and edge resize handles (`LinuxChromeMode.Custom`).
- Interactive `:sample` Compose Desktop inspector and resize calibration app.
