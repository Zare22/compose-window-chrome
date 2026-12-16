# Architecture & Platform Deep Dive

This document explains how `compose-window-chrome` achieves native window behavior across Windows, macOS, and Linux on standard OpenJDK runtimes without bundling JetBrains Runtime (JBR).

## High-Level Flow

```mermaid
flowchart TD
    A["main()"] --> B["configureDesktopWindowChrome(macOsAppearance, windowsRenderApiPolicy)"]
    A --> C["Window(undecorated = shouldUseUndecoratedWindow(linuxChromeMode))"]
    C --> D["CustomWindowFrame(...)"]
    D -->|Windows| E["WindowsBorderlessFrame\nGWLP_WNDPROC + child HWND hook\nWM_NCCALCSIZE + WM_NCHITTEST\nWM_ERASEBKGND + DWM attributes"]
    D -->|macOS| F["MacOsWindowChrome\napple.awt.fullWindowContent\napple.awt.transparentTitleBar\nOS-version traffic-light metrics"]
    D -->|Linux Native| G["Pass-through to content()\nNative WM chrome"]
    D -->|Linux Custom| H["LinuxCustomChrome\nUndecorated bar + drag/restore gestures\n+ 7-edge resize handles"]
```

---

## Windows (`WindowsBorderlessFrame.kt`)

Rather than setting `Window(undecorated = true)` (which strips Aero Snap, `Win+Arrow`, Snap Layouts, outer shadows, and native resize borders), `compose-window-chrome` keeps a **decorated** Win32 window and removes only the OS-painted title bar strip via Win32 non-client message interception.

### 1. Why `GWLP_WNDPROC` Instead of `comctl32.SetWindowSubclass`
AWT creates `SunAwtFrame` and `SunAwtCanvas` HWNDs on the native `AWT-Windows` toolkit thread, while Compose composition and Swing effects run on `AWT-EventQueue-0`. Calling `comctl32.SetWindowSubclass` across threads silently returns `FALSE`. Replacing the window procedure via `User32.SetWindowLongPtr(hwnd, GWLP_WNDPROC, ...)` and chaining to `CallWindowProcW` works reliably cross-thread when paired with three safety guards:
- Pre-populate `origProcRef` with `GetWindowLongPtr` *before* calling `SetWindowLongPtr` so concurrent messages on `AWT-Windows` never observe a `null` previous procedure.
- Hold strong JVM references to every installed `WinUser.WindowProc` callback until `WM_NCDESTROY` or `close()` to prevent GC crashes.
- Wrap callback bodies in `try / catch (Throwable)` falling through to `CallWindowProcW` so JVM exceptions never unwind across native Win32 frames.

### 2. Removing the Native Title Bar Without Double Title Bars (`WM_NCCALCSIZE`)
Calling `DefWindowProc` before adjusting `WM_NCCALCSIZE` lets AWT's `AwtWindow::WmNcCalcSize` cache `insets.top = 31`, leaving both a native title bar and the custom Compose bar stacked underneath.

Instead, `WindowsBorderlessFrame` computes the DPI-exact frame border thickness using `GetSystemMetricsForDpi(SM_CXSIZEFRAME / SM_CYSIZEFRAME / SM_CXPADDEDBORDER, GetDpiForWindow(hwnd))`, adjusts `rgrc[0]` directly:
- **Floating:** trims `left`, `right`, and `bottom` by the invisible resize border while keeping `top` flush so the Compose title bar starts at pixel `y = 0`.
- **Maximized:** trims all four sides by the frame border, and if `SHAppBarMessage(ABM_GETSTATE)` reports `ABS_AUTOHIDE`, queries `ABM_GETAUTOHIDEBAREX` on the window's monitor and insets the matching screen edge by `1px` so hovering reveals the auto-hide taskbar.
- **Fullscreen:** preserves the proposed bounds untouched.

Returning `LRESULT(0)` followed by `SetWindowPos(..., SWP_FRAMECHANGED)` and `window.revalidate()` aligns AWT `insets.top == 0` with physical Win32 client origin `y == 0`.

### 3. Passing Hit-Tests Through Skiko's Heavyweight Child Canvas (`WM_NCHITTEST`)
Skiko renders inside a heavyweight child `SunAwtCanvas` HWND covering 100% of the client area, which receives `WM_NCHITTEST` before the parent `SunAwtFrame`. `WindowsBorderlessFrame` enumerates child HWNDs (`EnumChildWindows`, plus a deferred `SwingUtilities.invokeLater` pass) and returns `HTTRANSPARENT (-1)` whenever the cursor falls over any non-client target (`HTCAPTION`, `HTMAXBUTTON`, `HTTOP`, `HTTOPLEFT`, `HTTOPRIGHT`).

Screen coordinates from `lParam` are unpacked as signed 16-bit integers (`.toShort().toInt()` to support negative secondary monitor coordinates) and translated with `ClientToScreen(frameHwnd, (0, 0))`, matching Compose's `LayoutCoordinates.boundsInWindow()` physical pixels 1:1 across DPI scales.

### 4. Windows 11 Snap Layouts (`HTMAXBUTTON`)
Returning `HTMAXBUTTON (9)` over the custom Maximize button enables the native Windows 11 Snap Layouts flyout on hover, and redirects pointer messages to non-client events:
- `WM_NCMOUSEMOVE` + `TrackMouseEvent(TME_NONCLIENT | TME_LEAVE)` + `WM_NCMOUSELEAVE` synchronize hover visuals in Compose.
- `WM_NCLBUTTONDOWN`, `WM_NCLBUTTONDBLCLK`, and `WM_NCLBUTTONUP` return `LRESULT(0)` and toggle `WindowPlacement.Maximized` on `UP`, avoiding legacy Win32 button painting artifacts or dropped rapid clicks.

### 5. Flicker-Free, Zero-Jitter Resize & In-Place Theme Updates
- **Windows x64 Direct3D DXGI swapchain stretch (`WindowsRenderApiPolicy.PreferOpenGlOnX64`):** On Windows, Skiko defaults to `DIRECT3D`. During live window resizing, `AWT-Windows` resizes the native HWND ahead of EDT buffer reallocation, causing DWM to stretch the previously presented DXGI swapchain horizontally across the new bounds (`±4–8px` measured at `x ≈ 231px`, scaling as `x * ΔW / W` — verified via `SetWindowPos` A/B probing on stock native Compose `Window`, independent of custom chrome). Neither `skiko.rendering.windows.waitForFrameVsyncOnRedrawImmediately=true` nor `compose.swing.render.on.graphics=true` eliminates the stretch. Calling `configureDesktopWindowChrome()` defaults to `skiko.renderApi = "OPENGL"` on Windows x64 (respecting any explicit `skiko.renderApi` property or `SKIKO_RENDER_API` env var), dropping horizontal jitter to **`0px`** on both left-edge and right-edge resizes. Skiko's x64 fallback chain (`OPENGL -> SOFTWARE_FAST -> SOFTWARE_COMPAT`) safely falls back to `SOFTWARE_FAST` (also `0px` jitter) if OpenGL drivers are unavailable, while Windows ARM64 stays on Skiko's default backend queue (`ANGLE -> DIRECT3D -> SOFTWARE_FAST -> SOFTWARE_COMPAT`) because Skiko's Windows ARM64 artifact has no OpenGL backend. Consumers requiring `DIRECT3D` can opt out with `WindowsRenderApiPolicy.KeepDefault`.
- **Parent vs. child `WM_ERASEBKGND` split:**
  - **Parent `SunAwtFrame` HWND:** paints newly exposed resize strips with a themed GDI `HBRUSH` guarded by `synchronized(brushLock)` + `AtomicReference<HBRUSH?>` so dark windows never flash white.
  - **Child `SunAwtCanvas` HWNDs:** returns `LRESULT(1)` **without** calling GDI `FillRect`. Calling GDI `FillRect` on the child canvas is hidden under `DIRECT3D` (DXGI bypasses GDI) but wipes `OPENGL` and `SOFTWARE_FAST` framebuffers blank during resize (`35/45` blank frames in live probing), whereas returning `LRESULT(1)` produces `0` blank frames and `0px` jitter.
- **In-place appearance updates:** `WindowsBorderlessFrame` attaches once per `window`. Changing Light/Dark theme or palette colors swaps the `HBRUSH`, updates `DWMWA_USE_IMMERSIVE_DARK_MODE` (`1`/`0`), `DWMWA_CAPTION_COLOR`, `DWMWA_TEXT_COLOR`, and updates AWT container backgrounds without unhooking `GWLP_WNDPROC`.

---

## macOS (`MacOsWindowChrome.kt`)

OpenJDK's macOS AWT implementation exposes native `NSWindow` full-size content view properties on `JRootPane` without any JNA or Objective-C bridge:
- Process startup: `apple.awt.application.appearance`
- Window `JRootPane` client properties: `apple.awt.fullWindowContent = true`, `apple.awt.transparentTitleBar = true`, `apple.awt.windowTitleVisible = false`

Because macOS 26 (Tahoe) increased the native title bar height and traffic-light metrics compared to macOS 13–15:
- **macOS 26+:** `32.dp` title bar height and `80.dp` leading clearance (`14pt` traffic lights centered at `y = 16pt`).
- **macOS 13–15:** `28.dp` title bar height and `76.dp` leading clearance (`12pt` traffic lights centered at `y = 14pt`).

In `WindowPlacement.Fullscreen`, `leadingTitleBarInset` automatically collapses to `0.dp` and `WindowDraggableArea` is disabled.

---

## Linux (`LinuxCustomChrome.kt`)

Linux desktop environments span GNOME/Mutter, KDE/KWin, Wayland compositors, and tiling WMs (Hyprland, Sway, i3) with conflicting expectations around client-side decorations.

- **`LinuxChromeMode.Native` (default):** leaves the native window manager frame untouched and reports `isCustomChromeActive = false` via `LocalWindowChromeState`.
- **`LinuxChromeMode.Custom` (opt-in):** uses `Window(undecorated = true)` with a Compose title bar, drag-to-move (including proportional drag-out of maximized windows), OS-interval double-click maximize, and 7-edge/corner resize handles enforcing `window.minimumSize`.

---

## Focus Tracking & Recomposition Discipline

- Window focus is tracked cross-platform via AWT `WindowFocusListener` (zero native code).
- `LocalWindowChromeState` and `LocalWindowChromeInsets` use `compositionLocalOf` instead of `staticCompositionLocalOf`, ensuring focus or placement updates recompose only composables that read chrome state — never the full application subtree.
