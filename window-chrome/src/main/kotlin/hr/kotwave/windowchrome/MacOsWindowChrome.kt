package hr.kotwave.windowchrome

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import java.awt.Window
import javax.swing.RootPaneContainer

internal const val MAC_APPLICATION_APPEARANCE_PROP: String = "apple.awt.application.appearance"
internal const val MAC_FULL_WINDOW_CONTENT_PROP: String = "apple.awt.fullWindowContent"
internal const val MAC_TRANSPARENT_TITLE_BAR_PROP: String = "apple.awt.transparentTitleBar"
internal const val MAC_WINDOW_TITLE_VISIBLE_PROP: String = "apple.awt.windowTitleVisible"

/** macOS native `NSWindow` title bar height and traffic-light horizontal clearance. */
internal data class MacOsTitleBarMetrics(
    val height: Dp,
    val trafficLightsInset: Dp,
)

/**
 * Returns macOS native `NSWindow` title bar height and traffic-light clearance for [osVersion].
 * macOS 26+ uses a 32pt title bar (14pt traffic lights centered at y=16pt, ending at x=69pt);
 * earlier macOS releases use a 28pt title bar (12pt traffic lights centered at y=14pt, ending at x=64pt).
 */
internal fun macOsTitleBarMetrics(osVersion: String = System.getProperty("os.version").orEmpty()): MacOsTitleBarMetrics {
    val major = osVersion.substringBefore('.').toIntOrNull() ?: 0
    return if (major >= 26) {
        MacOsTitleBarMetrics(height = 32.dp, trafficLightsInset = 80.dp)
    } else {
        MacOsTitleBarMetrics(height = 28.dp, trafficLightsInset = 76.dp)
    }
}

/** Computes the leading title bar inset needed to clear native macOS traffic light buttons. */
internal fun macOsLeadingInset(
    placement: WindowPlacement,
    metrics: MacOsTitleBarMetrics = macOsTitleBarMetrics(),
): Dp = if (placement == WindowPlacement.Fullscreen) 0.dp else metrics.trafficLightsInset

/** Configures OpenJDK's macOS transparent full-window title bar client properties and backing color on [window]. */
internal fun applyMacOsFullWindowChrome(
    window: Window,
    windowBackground: Color,
    os: DesktopOs = currentDesktopOs(),
) {
    if (os != DesktopOs.MACOS) return
    applyAwtBackground(window, java.awt.Color(windowBackground.toArgb()))
    val rootPane = (window as? RootPaneContainer)?.rootPane ?: return
    rootPane.putClientProperty(MAC_FULL_WINDOW_CONTENT_PROP, true)
    rootPane.putClientProperty(MAC_TRANSPARENT_TITLE_BAR_PROP, true)
    rootPane.putClientProperty(MAC_WINDOW_TITLE_VISIBLE_PROP, false)
}
