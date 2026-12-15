package hr.kotwave.windowchrome

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.awt.Container
import javax.swing.JFrame

/** Desktop OS classification used by [CustomWindowFrame] to select the platform chrome backend. */
public enum class DesktopOs {
    WINDOWS,
    MACOS,
    LINUX,
    OTHER,
}

/** Controls whether Linux windows use native window manager decorations or an undecorated custom bar. */
public enum class LinuxChromeMode {
    /** Keeps native Linux WM decorations (recommended default for X11, Wayland, and tiling WMs). */
    Native,

    /** Renders an undecorated custom Compose title bar with drag, maximize, and edge resize handles. */
    Custom,
}

/** macOS `apple.awt.application.appearance` value applied before AWT initializes. */
public enum class MacOsAppearance(
    public val awtPropertyValue: String,
) {
    System("system"),
    Light("NSAppearanceNameAqua"),
    Dark("NSAppearanceNameDarkAqua"),
}

/** Controls how [configureDesktopWindowChrome] configures Skiko's Windows rendering backend. */
public enum class WindowsRenderApiPolicy {
    /**
     * Sets `skiko.renderApi = OPENGL` on Windows x64 unless `skiko.renderApi` or
     * `SKIKO_RENDER_API` is already configured, avoiding Direct3D DXGI swapchain stretch jitter
     * during live window resize. Leaves Windows ARM64 on Skiko's default backend queue.
     */
    PreferOpenGlOnX64,

    /** Leaves Skiko's default rendering backend untouched. */
    KeepDefault,
}

/** Safe horizontal insets reserved by the window chrome around `titleBarContent`. */
@Immutable
public data class WindowChromeInsets(
    public val leadingTitleBarInset: Dp = 0.dp,
    public val trailingCaptionWidth: Dp = 0.dp,
)

/** Live chrome state exposed inside [CustomWindowFrame] via [LocalWindowChromeState]. */
@Immutable
public data class WindowChromeState(
    public val platform: DesktopOs = DesktopOs.OTHER,
    public val isCustomChromeActive: Boolean = false,
    public val isWindowFocused: Boolean = true,
    public val isMaximized: Boolean = false,
    public val isFullscreen: Boolean = false,
    public val insets: WindowChromeInsets = WindowChromeInsets(),
)

/**
 * Dynamic [ProvidableCompositionLocal] exposing [WindowChromeState] to `titleBarContent` and window content.
 * Uses `compositionLocalOf` so focus and placement transitions only recompose active readers.
 */
public val LocalWindowChromeState: ProvidableCompositionLocal<WindowChromeState> =
    compositionLocalOf { WindowChromeState() }

/** Exposes active [WindowChromeInsets] (macOS traffic lights or Windows/Linux caption cluster) to `titleBarContent`. */
public val LocalWindowChromeInsets: ProvidableCompositionLocal<WindowChromeInsets> =
    compositionLocalOf { WindowChromeInsets() }

internal fun currentDesktopOs(osName: String = System.getProperty("os.name").orEmpty()): DesktopOs = when {
    osName.startsWith("Windows", ignoreCase = true) -> DesktopOs.WINDOWS
    osName.startsWith("Mac", ignoreCase = true) || osName.contains("Darwin", ignoreCase = true) -> DesktopOs.MACOS
    osName.startsWith("Linux", ignoreCase = true) -> DesktopOs.LINUX
    else -> DesktopOs.OTHER
}

internal fun isWindowsOs(osName: String = System.getProperty("os.name").orEmpty()): Boolean =
    currentDesktopOs(osName) == DesktopOs.WINDOWS

internal const val SKIKO_RENDER_API_PROP: String = "skiko.renderApi"
internal const val SKIKO_RENDER_API_ENV: String = "SKIKO_RENDER_API"

/**
 * Configures process-level AWT and Skiko properties before Compose Desktop's `application { ... }` starts.
 *
 * Call this at the top of `main()` prior to creating any AWT or Compose windows:
 * - On **macOS**, sets `apple.awt.application.appearance` according to [macOsAppearance].
 * - On **Windows x64**, applies [windowsRenderApiPolicy] (defaulting to `skiko.renderApi = OPENGL`
 *   unless `skiko.renderApi` or `SKIKO_RENDER_API` is already set).
 */
public fun configureDesktopWindowChrome(
    macOsAppearance: MacOsAppearance = MacOsAppearance.System,
    windowsRenderApiPolicy: WindowsRenderApiPolicy = WindowsRenderApiPolicy.PreferOpenGlOnX64,
) {
    configureDesktopWindowChromeInternal(
        macOsAppearance = macOsAppearance,
        windowsRenderApiPolicy = windowsRenderApiPolicy,
    )
}

internal fun configureDesktopWindowChromeInternal(
    macOsAppearance: MacOsAppearance = MacOsAppearance.System,
    windowsRenderApiPolicy: WindowsRenderApiPolicy = WindowsRenderApiPolicy.PreferOpenGlOnX64,
    os: DesktopOs = currentDesktopOs(),
    osArch: String = System.getProperty("os.arch").orEmpty(),
    getProperty: (String) -> String? = System::getProperty,
    getEnv: (String) -> String? = System::getenv,
    setProperty: (String, String) -> Unit = System::setProperty,
) {
    when (os) {
        DesktopOs.MACOS -> setProperty(MAC_APPLICATION_APPEARANCE_PROP, macOsAppearance.awtPropertyValue)
        DesktopOs.WINDOWS -> {
            if (windowsRenderApiPolicy != WindowsRenderApiPolicy.PreferOpenGlOnX64) return
            val isX64 = osArch.equals("amd64", ignoreCase = true) || osArch.equals("x86_64", ignoreCase = true)
            val alreadyConfigured = !getProperty(SKIKO_RENDER_API_PROP).isNullOrBlank() ||
                !getEnv(SKIKO_RENDER_API_ENV).isNullOrBlank()
            if (isX64 && !alreadyConfigured) {
                setProperty(SKIKO_RENDER_API_PROP, "OPENGL")
            }
        }
        DesktopOs.LINUX, DesktopOs.OTHER -> Unit
    }
}

/**
 * Returns whether Compose Desktop `Window(undecorated = ...)` should be `true` for the current OS
 * and [linuxChromeMode].
 */
public fun shouldUseUndecoratedWindow(
    linuxChromeMode: LinuxChromeMode = LinuxChromeMode.Native,
): Boolean = shouldUseUndecoratedWindowInternal(linuxChromeMode = linuxChromeMode)

internal fun shouldUseUndecoratedWindowInternal(
    linuxChromeMode: LinuxChromeMode = LinuxChromeMode.Native,
    os: DesktopOs = currentDesktopOs(),
): Boolean = os == DesktopOs.LINUX && linuxChromeMode == LinuxChromeMode.Custom

/** Applies [color] recursively to an AWT container, Swing root/content panes, and child components. */
internal fun applyAwtBackground(container: Container, color: java.awt.Color) {
    container.background = color
    if (container is JFrame) {
        container.rootPane?.background = color
        container.contentPane?.background = color
    }
    for (child in container.components) {
        child.background = color
        if (child is Container) applyAwtBackground(child, color)
    }
}
