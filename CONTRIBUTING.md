# Contributing to Compose Window Chrome

Thank you for considering a contribution to `compose-window-chrome`.

## Pull Request Policy

`main` is a protected branch. All changes — including maintainer changes — must go through a Pull Request with:

1. **Passing CI checks** across Windows, macOS, and Linux (`Build & Test` + ABI check).
2. **Code owner review** (`@Zare22`).
3. **Resolved review conversations** and clean commit history (no force-pushes to `main`).

## Development Workflow

1. Fork the repository or create a topic branch from `main` (e.g., `fix/win11-auto-hide-taskbar` or `feat/macos-toolbar-height`).
2. Keep changes focused and include unit tests (and live `JFrame` tests where applicable) in the same PR.
3. Run the verification suite locally before opening a PR:

```bash
./gradlew :compose-window-chrome:check :compose-window-chrome:checkKotlinAbi :sample:compileKotlin --console=plain
```

On Windows PowerShell:

```powershell
.\gradlew.bat :compose-window-chrome:check :compose-window-chrome:checkKotlinAbi :sample:compileKotlin --console=plain
```

4. If your PR intentionally adds or updates public API declarations:
   - Keep `explicitApi()` annotations clean (`public` / `internal`) and add KDoc.
   - Regenerate the ABI dump and commit the updated file under `window-chrome/api/`:

```bash
./gradlew :compose-window-chrome:updateKotlinAbi
```

5. Try interactive changes in the `:sample` app:

```bash
./gradlew :sample:run
```

On Linux, you can also test the opt-in custom chrome mode:

```bash
./gradlew :sample:run -Dsample.linuxCustomChrome=true
```

## Platform & Native Code Guidelines

- **Windows (`WindowsBorderlessFrame.kt`):**
  - Never replace `SetWindowLongPtr(GWLP_WNDPROC)` with `comctl32.SetWindowSubclass` (fails cross-thread on AWT).
  - Never run GDI `FillRect` inside child-HWND `WM_ERASEBKGND` — return `LRESULT(1)` so Skiko `OPENGL` and `SOFTWARE_FAST` framebuffers are not cleared on resize.
  - Keep JNA `Structure` subclasses JVM-public (`internal open class`), keep strong references to all `WindowProc` callbacks until `WM_NCDESTROY`/`close()`, and never let Kotlin exceptions unwind across native callbacks.
- **macOS (`MacOsWindowChrome.kt`):**
  - Avoid adding JNA/Objective-C bridges where OpenJDK `apple.awt.*` client properties suffice.
  - Verify traffic-light alignment on both macOS 26+ (`32.dp`) and earlier macOS (`28.dp`) where possible.
- **Library Dependencies (`window-chrome/build.gradle.kts`):**
  - Never depend on `compose.desktop.currentOs` or `compose.desktop` (Material 2) in `main` dependencies — stick to `compose-runtime`, `compose-foundation`, and `compose-ui` so OS-specific Skiko binaries and Material toolkits are never baked into published POMs.
  - Keep `:compose-window-chrome` free of Material 2/3 or app-specific theme dependencies.

## Licensing

By submitting a pull request, you agree that your contributions will be licensed under the [Apache License 2.0](LICENSE).
