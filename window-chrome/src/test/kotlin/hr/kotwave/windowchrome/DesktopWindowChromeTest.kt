package hr.kotwave.windowchrome

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Rectangle
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopWindowChromeTest {

    @Test
    fun currentDesktopOsClassifiesAllSupportedPlatforms() {
        assertEquals(DesktopOs.WINDOWS, currentDesktopOs("Windows 11"))
        assertEquals(DesktopOs.WINDOWS, currentDesktopOs("windows 10"))
        assertEquals(DesktopOs.MACOS, currentDesktopOs("Mac OS X"))
        assertEquals(DesktopOs.MACOS, currentDesktopOs("Darwin"))
        assertEquals(DesktopOs.LINUX, currentDesktopOs("Linux"))
        assertEquals(DesktopOs.OTHER, currentDesktopOs("FreeBSD"))
        assertEquals(DesktopOs.OTHER, currentDesktopOs(""))
    }

    @Test
    fun shouldUseUndecoratedWindowOnlyForLinuxCustomOptIn() {
        assertTrue(shouldUseUndecoratedWindowInternal(LinuxChromeMode.Custom, DesktopOs.LINUX))
        assertFalse(shouldUseUndecoratedWindowInternal(LinuxChromeMode.Native, DesktopOs.LINUX))
        assertFalse(shouldUseUndecoratedWindowInternal(LinuxChromeMode.Custom, DesktopOs.WINDOWS))
        assertFalse(shouldUseUndecoratedWindowInternal(LinuxChromeMode.Native, DesktopOs.WINDOWS))
        assertFalse(shouldUseUndecoratedWindowInternal(LinuxChromeMode.Custom, DesktopOs.MACOS))
        assertFalse(shouldUseUndecoratedWindowInternal(LinuxChromeMode.Native, DesktopOs.MACOS))
        assertFalse(shouldUseUndecoratedWindowInternal(LinuxChromeMode.Custom, DesktopOs.OTHER))
    }

    @Test
    fun configureDesktopWindowChromeSetsMacAppearanceOnlyOnMacOs() {
        val macProps = mutableMapOf<String, String>()
        configureDesktopWindowChromeInternal(
            macOsAppearance = MacOsAppearance.Dark,
            os = DesktopOs.MACOS,
        ) { k, v -> macProps[k] = v }
        assertEquals(mapOf(MAC_APPLICATION_APPEARANCE_PROP to "NSAppearanceNameDarkAqua"), macProps)

        val lightProps = mutableMapOf<String, String>()
        configureDesktopWindowChromeInternal(
            macOsAppearance = MacOsAppearance.Light,
            os = DesktopOs.MACOS,
        ) { k, v -> lightProps[k] = v }
        assertEquals(mapOf(MAC_APPLICATION_APPEARANCE_PROP to "NSAppearanceNameAqua"), lightProps)

        val systemProps = mutableMapOf<String, String>()
        configureDesktopWindowChromeInternal(
            macOsAppearance = MacOsAppearance.System,
            os = DesktopOs.MACOS,
        ) { k, v -> systemProps[k] = v }
        assertEquals(mapOf(MAC_APPLICATION_APPEARANCE_PROP to "system"), systemProps)

        val linuxProps = mutableMapOf<String, String>()
        configureDesktopWindowChromeInternal(
            macOsAppearance = MacOsAppearance.Dark,
            os = DesktopOs.LINUX,
        ) { k, v -> linuxProps[k] = v }
        assertTrue(linuxProps.isEmpty())
    }

    @Test
    fun configureDesktopWindowChromeRespectsWindowsRenderApiPolicyAndOverrides() {
        val winX64 = mutableMapOf<String, String>()
        configureDesktopWindowChromeInternal(
            windowsRenderApiPolicy = WindowsRenderApiPolicy.PreferOpenGlOnX64,
            os = DesktopOs.WINDOWS,
            osArch = "amd64",
            getProperty = { null },
            getEnv = { null },
        ) { k, v -> winX64[k] = v }
        assertEquals(mapOf(SKIKO_RENDER_API_PROP to "OPENGL"), winX64)

        val keepDefault = mutableMapOf<String, String>()
        configureDesktopWindowChromeInternal(
            windowsRenderApiPolicy = WindowsRenderApiPolicy.KeepDefault,
            os = DesktopOs.WINDOWS,
            osArch = "amd64",
            getProperty = { null },
            getEnv = { null },
        ) { k, v -> keepDefault[k] = v }
        assertTrue(keepDefault.isEmpty())

        val winArm64 = mutableMapOf<String, String>()
        configureDesktopWindowChromeInternal(
            windowsRenderApiPolicy = WindowsRenderApiPolicy.PreferOpenGlOnX64,
            os = DesktopOs.WINDOWS,
            osArch = "aarch64",
            getProperty = { null },
            getEnv = { null },
        ) { k, v -> winArm64[k] = v }
        assertTrue(winArm64.isEmpty())

        val propOverride = mutableMapOf<String, String>()
        configureDesktopWindowChromeInternal(
            windowsRenderApiPolicy = WindowsRenderApiPolicy.PreferOpenGlOnX64,
            os = DesktopOs.WINDOWS,
            osArch = "x86_64",
            getProperty = { if (it == SKIKO_RENDER_API_PROP) "DIRECT3D" else null },
            getEnv = { null },
        ) { k, v -> propOverride[k] = v }
        assertTrue(propOverride.isEmpty())

        val envOverride = mutableMapOf<String, String>()
        configureDesktopWindowChromeInternal(
            windowsRenderApiPolicy = WindowsRenderApiPolicy.PreferOpenGlOnX64,
            os = DesktopOs.WINDOWS,
            osArch = "amd64",
            getProperty = { null },
            getEnv = { if (it == SKIKO_RENDER_API_ENV) "SOFTWARE_FAST" else null },
        ) { k, v -> envOverride[k] = v }
        assertTrue(envOverride.isEmpty())
    }

    @Test
    fun colorPresetsAndLabelsProvideErgonomicDefaults() {
        val dark = WindowChromeColors.dark()
        assertTrue(dark.isDarkTheme)

        val light = WindowChromeColors.light()
        assertFalse(light.isDarkTheme)

        val inferredLight = WindowChromeColors(
            captionBackground = Color(0xFFF5F5F5),
            captionText = Color(0xFF111111),
            buttonInk = Color(0xFF444444),
            buttonHoverBackground = Color(0xFFE0E0E0),
            buttonHoverInk = Color(0xFF000000),
        )
        assertFalse(inferredLight.isDarkTheme)

        val inferredDark = WindowChromeColors(
            captionBackground = Color(0xFF121212),
            captionText = Color(0xFFEEEEEE),
            buttonInk = Color(0xFFAAAAAA),
            buttonHoverBackground = Color(0xFF282828),
            buttonHoverInk = Color(0xFFFFFFFF),
        )
        assertTrue(inferredDark.isDarkTheme)

        val labels = WindowChromeLabels()
        assertEquals("Minimize", labels.minimize)
        assertEquals("Maximize", labels.maximize)
        assertEquals("Restore", labels.restore)
        assertEquals("Close", labels.close)
    }

    @Test
    fun captionClusterWidthScalesWithVisibleButtons() {
        assertEquals(WindowChromeCaptionClusterWidth, captionClusterWidth(showMinimizeButton = true, showMaximizeButton = true))
        assertEquals(WindowChromeCaptionButtonWidth * 2, captionClusterWidth(showMinimizeButton = true, showMaximizeButton = false))
        assertEquals(WindowChromeCaptionButtonWidth * 2, captionClusterWidth(showMinimizeButton = false, showMaximizeButton = true))
        assertEquals(WindowChromeCaptionButtonWidth, captionClusterWidth(showMinimizeButton = false, showMaximizeButton = false))
    }

    @Test
    fun macOsTitleBarMetricsMatchOsVersionAndLeadingInsetClearsTrafficLights() {
        val mac26Plus = macOsTitleBarMetrics("27.2.1")
        assertEquals(32.dp, mac26Plus.height)
        assertEquals(80.dp, mac26Plus.trafficLightsInset)

        val macSequoia = macOsTitleBarMetrics("15.4.1")
        assertEquals(28.dp, macSequoia.height)
        assertEquals(76.dp, macSequoia.trafficLightsInset)

        assertEquals(80.dp, macOsLeadingInset(WindowPlacement.Floating, mac26Plus))
        assertEquals(80.dp, macOsLeadingInset(WindowPlacement.Maximized, mac26Plus))
        assertEquals(0.dp, macOsLeadingInset(WindowPlacement.Fullscreen, mac26Plus))
    }

    @Test
    fun applyMacOsFullWindowChromeSetsRootPanePropertiesOnlyOnMacOs() {
        if (GraphicsEnvironment.isHeadless()) return

        var fullContent: Any? = null
        var transparentBar: Any? = null
        var titleVisible: Any? = null
        var bgRgb: Int? = null
        var windowsProp: Any? = null

        SwingUtilities.invokeAndWait {
            val macFrame = JFrame()
            try {
                applyMacOsFullWindowChrome(macFrame, Color(0xFF12110B), os = DesktopOs.MACOS)
                fullContent = macFrame.rootPane.getClientProperty(MAC_FULL_WINDOW_CONTENT_PROP)
                transparentBar = macFrame.rootPane.getClientProperty(MAC_TRANSPARENT_TITLE_BAR_PROP)
                titleVisible = macFrame.rootPane.getClientProperty(MAC_WINDOW_TITLE_VISIBLE_PROP)
                bgRgb = macFrame.contentPane.background.rgb
            } finally {
                macFrame.dispose()
            }

            val winFrame = JFrame()
            try {
                applyMacOsFullWindowChrome(winFrame, Color(0xFF12110B), os = DesktopOs.WINDOWS)
                windowsProp = winFrame.rootPane.getClientProperty(MAC_FULL_WINDOW_CONTENT_PROP)
            } finally {
                winFrame.dispose()
            }
        }

        assertEquals(true, fullContent)
        assertEquals(true, transparentBar)
        assertEquals(false, titleVisible)
        assertEquals(0xFF12110B.toInt(), bgRgb)
        assertNull(windowsProp)
    }

    @Test
    fun computeResizedBoundsClampsAllEdgesToMinimumSize() {
        val start = Rectangle(100, 100, 900, 700)

        assertEquals(
            Rectangle(200, 100, 800, 700),
            computeResizedBounds(start, dx = 250, dy = 0, edge = ResizeEdge.LEFT, minWidth = 800, minHeight = 600),
        )
        assertEquals(
            Rectangle(100, 100, 800, 700),
            computeResizedBounds(start, dx = -300, dy = 0, edge = ResizeEdge.RIGHT, minWidth = 800, minHeight = 600),
        )
        assertEquals(
            Rectangle(100, 200, 900, 600),
            computeResizedBounds(start, dx = 0, dy = 250, edge = ResizeEdge.TOP, minWidth = 800, minHeight = 600),
        )
        assertEquals(
            Rectangle(100, 100, 900, 600),
            computeResizedBounds(start, dx = 0, dy = -300, edge = ResizeEdge.BOTTOM, minWidth = 800, minHeight = 600),
        )
        assertEquals(
            Rectangle(150, 200, 850, 600),
            computeResizedBounds(start, dx = 50, dy = 200, edge = ResizeEdge.TOP_LEFT, minWidth = 800, minHeight = 600),
        )
        assertEquals(
            Rectangle(200, 100, 800, 820),
            computeResizedBounds(start, dx = 250, dy = 120, edge = ResizeEdge.BOTTOM_LEFT, minWidth = 800, minHeight = 600),
        )
        assertEquals(
            Rectangle(100, 100, 1020, 600),
            computeResizedBounds(start, dx = 120, dy = -300, edge = ResizeEdge.BOTTOM_RIGHT, minWidth = 800, minHeight = 600),
        )
    }

    @Test
    fun computeRestoreDragBoundsAnchorsProportionallyUnderPointer() {
        val maximized = Rectangle(0, 0, 2000, 1040)
        val restoredSize = Dimension(1200, 800)

        val centerDrag = computeRestoreDragBounds(
            maximizedBounds = maximized,
            restoredSize = restoredSize,
            pressScreenPoint = Point(1000, 18),
            currentScreenPoint = Point(1020, 28),
        )
        assertEquals(Rectangle(420, 10, 1200, 800), centerDrag)

        val farLeftDrag = computeRestoreDragBounds(
            maximizedBounds = maximized,
            restoredSize = restoredSize,
            pressScreenPoint = Point(20, 18),
            currentScreenPoint = Point(30, 28),
        )
        assertEquals(Rectangle(-90, 10, 1200, 800), farLeftDrag)
    }
}
