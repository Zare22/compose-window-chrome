# Smooth Desktop Resize Performance Guide

Real-world findings gathered while building and profiling custom window chrome on Compose Multiplatform Desktop (`1.11.1`, Skiko `0.150.2`, Coil `3.5.0`, 144Hz Windows 11 hardware). Items 1 and 2 are handled automatically by `compose-window-chrome`; items 3 and 4 are app-level patterns worth applying in any responsive desktop app.

---

## 1. Windows Direct3D DXGI Swapchain Stretch Jitter *(Handled by Library)*

### Symptom
Dragging a window border on Windows causes the **entire window** — including static left-anchored elements like a fixed sidebar or header title — to visibly stretch and jitter horizontally (`±4–8px` measured at `x ≈ 231px`, scaling linearly across the window as `x * ΔW / W`).

### Root Cause
Verified via controlled Win32 `SetWindowPos` A/B probing on stock native Compose `Window` (without custom window chrome): this is a Windows + Skiko `DIRECT3D` swapchain behavior, not caused by custom chrome. When `AWT-Windows` resizes the native `HWND` ahead of EDT buffer reallocation, DWM stretches the previously presented DXGI swapchain across the new bounds until a new frame is presented.

Neither `skiko.rendering.windows.waitForFrameVsyncOnRedrawImmediately=true` nor `compose.swing.render.on.graphics=true` eliminates the stretch under `DIRECT3D`.

### Mitigation
`configureDesktopWindowChrome()` defaults to `WindowsRenderApiPolicy.PreferOpenGlOnX64`:
- On **Windows x64** (`amd64` / `x86_64`), sets `skiko.renderApi = "OPENGL"` unless `skiko.renderApi` or `SKIKO_RENDER_API` is already configured. Measured horizontal jitter drops to **`0px`** on both left-edge and right-edge resizes, and Skiko's x64 fallback chain (`OPENGL -> SOFTWARE_FAST -> SOFTWARE_COMPAT`) safely falls back to `SOFTWARE_FAST` (also `0px` jitter) if a host lacks OpenGL drivers.
- On **Windows ARM64**, leaves Skiko on its default backend queue (`ANGLE -> DIRECT3D -> SOFTWARE_FAST -> SOFTWARE_COMPAT`), because Skiko's Windows ARM64 runtime does not ship an OpenGL backend.
- Pass `windowsRenderApiPolicy = WindowsRenderApiPolicy.KeepDefault` if your app specifically requires `DIRECT3D`.

---

## 2. Child Canvas `WM_ERASEBKGND` Under OpenGL & Software Backends *(Handled by Library)*

### The Trap
In a custom Win32 borderless frame (`GWLP_WNDPROC`), running GDI `FillRect` inside `WM_ERASEBKGND` on **child `SunAwtCanvas` HWNDs** (Skiko's rendering surface) is masked under `DIRECT3D` (DXGI bypasses GDI), but wipes `OPENGL` and `SOFTWARE_FAST` framebuffers blank during resize (`35/45` blank frames in live probing).

### The Rule
`compose-window-chrome` handles `WM_ERASEBKGND` differently per HWND role:
- **Parent `SunAwtFrame` HWND:** Fills newly exposed resize strips with a themed GDI `HBRUSH` so dark windows never flash white.
- **Child `SunAwtCanvas` HWNDs:** Returns `LRESULT(1)` without calling GDI `FillRect`, producing `0` blank frames and `0px` jitter across both `OPENGL` and `SOFTWARE_FAST`.

---

## 3. Desktop `LazyVerticalGrid` Reflow: `FixedSize` vs. `Adaptive` & `animateItem()` *(App-Level)*

### Why `GridCells.Adaptive` Feels "Bouncy" During Desktop Resize
`GridCells.Adaptive(minSize = 150.dp)` continuously stretches every card (`150.dp -> ~200.dp`, `+20–35%` width and corresponding height growth on aspect-ratio cards) on every pixel of drag, then snaps back down when column `N + 1` fits. Every pixel of horizontal drag forces re-measurement of every visible card, image, and text block.

**Recommendation for desktop/expanded layouts:** Use `GridCells.FixedSize(164.dp)` (while keeping `GridCells.Fixed(...)` on compact mobile layouts). Cards stay rock-solid between column breakpoints with zero per-pixel size bubble.

### `Modifier.animateItem()` Cost on High-Refresh Displays (144Hz)
Measured on a 144Hz (`6.94ms` frame budget) Windows host during a `4 -> 5` column swap:
- Bare `Box` grid (no `animateItem`): `3.1–3.6ms` swap frame, `0.3ms` steady
- Bare `Box` grid + `animateItem`: `6.1–6.7ms` swap frame (`+3.1ms` overhead from `LazyLayoutItemAnimator`), `0.8ms` steady
- Full media tile + Coil + `animateItem`: `8.1–8.6ms` swap frame, `1.2ms` steady

For utility and library-style desktop apps, omitting `animateItem()` on resize-driven grids keeps column swaps comfortably inside a 144Hz frame budget.

---

## 4. Coil 3 Image Caching Across Resize (`Size.ORIGINAL`) *(App-Level)*

Passing a bare URL string to Coil's `AsyncImage(model = url)` uses `ConstraintsSizeResolver`. When a bounded-resolution thumbnail or grid cover (e.g. `264x352`) first loads into a smaller slot (`44x56` or `150x200`), Coil downscales it and caches `isSampled = true`. If that tile is evicted and remounted slightly wider, Coil rejects the smaller sampled bitmap, re-decodes from disk, and replays crossfade from the placeholder.

For already-bounded grid/thumbnail variants, pass a remembered `ImageRequest` with `.size(Size.ORIGINAL)` so the bitmap is cached unsampled (`isSampled = false`) and shared with 100% memory-cache hit rate across tile widths. Keep container-constrained sizing for large full-bleed hero images (`1080p+`).
