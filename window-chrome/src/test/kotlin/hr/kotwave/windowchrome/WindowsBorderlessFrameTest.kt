package hr.kotwave.windowchrome

import androidx.compose.ui.graphics.Color
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.POINT
import com.sun.jna.platform.win32.WinDef.RECT
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Insets
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WindowsBorderlessFrameTest {

    @Test
    fun colorRefEncodesBgrAndDropsAlpha() {
        assertEquals(0x000B1112, Color(0xFF12110B).toWin32ColorRef())
        assertEquals(0x00D8E5F0, Color(0xFFF0E5D8).toWin32ColorRef())
        assertEquals(0x00332211, Color(0x80112233).toWin32ColorRef())
    }

    @Test
    fun isWindowsOsMatchesOnlyWindowsNames() {
        assertTrue(isWindowsOs("Windows 11"))
        assertTrue(isWindowsOs("Windows 10"))
        assertTrue(isWindowsOs("windows server 2022"))
        assertFalse(isWindowsOs("Mac OS X"))
        assertFalse(isWindowsOs("Linux"))
        assertFalse(isWindowsOs(""))
    }

    @Test
    fun applyDwmTitleBarAttributesSupportsDarkAndLightThemes() {
        val darkCalls = mutableListOf<Pair<Int, Int>>()
        val fakeHwnd = Pointer.createConstant(0x1234L)
        val darkCaption = Color(0xFF12110B)
        val darkText = Color(0xFFF0E5D8)

        val darkResult = applyDwmTitleBarAttributes(
            hwnd = fakeHwnd,
            captionColor = darkCaption,
            textColor = darkText,
            isDarkTheme = true,
        ) { hwnd, attribute, value ->
            assertEquals(fakeHwnd, hwnd)
            darkCalls += attribute to value
            0
        }

        assertEquals(0, darkResult)
        assertEquals(
            listOf(
                DWMWA_USE_IMMERSIVE_DARK_MODE to 1,
                DWMWA_CAPTION_COLOR to darkCaption.toWin32ColorRef(),
                DWMWA_TEXT_COLOR to darkText.toWin32ColorRef(),
            ),
            darkCalls,
        )

        val lightCalls = mutableListOf<Pair<Int, Int>>()
        val lightCaption = Color(0xFFF3F4F6)
        val lightText = Color(0xFF181A1F)
        val lightResult = applyDwmTitleBarAttributes(
            hwnd = fakeHwnd,
            captionColor = lightCaption,
            textColor = lightText,
            isDarkTheme = false,
        ) { _, attribute, value ->
            lightCalls += attribute to value
            0
        }

        assertEquals(0, lightResult)
        assertEquals(
            listOf(
                DWMWA_USE_IMMERSIVE_DARK_MODE to 0,
                DWMWA_CAPTION_COLOR to lightCaption.toWin32ColorRef(),
                DWMWA_TEXT_COLOR to lightText.toWin32ColorRef(),
            ),
            lightCalls,
        )
    }

    @Test
    fun applyDwmTitleBarAttributesFallsBackToPre20H1DarkModeWhenAttribute20Fails() {
        val calls = mutableListOf<Pair<Int, Int>>()
        val fakeHwnd = Pointer.createConstant(0x1234L)
        val caption = Color(0xFF12110B)
        val text = Color(0xFFF0E5D8)

        val result = applyDwmTitleBarAttributes(
            hwnd = fakeHwnd,
            captionColor = caption,
            textColor = text,
            isDarkTheme = true,
        ) { _, attribute, value ->
            calls += attribute to value
            if (attribute == DWMWA_USE_IMMERSIVE_DARK_MODE) -2147024809 else 0
        }

        assertEquals(0, result)
        assertEquals(
            listOf(
                DWMWA_USE_IMMERSIVE_DARK_MODE to 1,
                DWMWA_USE_IMMERSIVE_DARK_MODE_PRE_20H1 to 1,
                DWMWA_CAPTION_COLOR to caption.toWin32ColorRef(),
                DWMWA_TEXT_COLOR to text.toWin32ColorRef(),
            ),
            calls,
        )
    }

    @Test
    fun computeNcCalcSizeRectHandlesFloatingMaximizedAutoHideTaskbarAndFullscreen() {
        val proposed = WinRect(left = -8, top = -8, right = 1928, bottom = 1088)

        // Floating keeps top intact so custom title bar occupies the full top edge.
        assertEquals(
            WinRect(left = 0, top = -8, right = 1920, bottom = 1080),
            computeNcCalcSizeRect(
                proposed = proposed,
                frameX = 8,
                frameY = 8,
                isMaximized = false,
                isFullscreen = false,
                autoHideTaskbarEdge = TaskbarEdge.BOTTOM,
            ),
        )

        // Maximized without auto-hide taskbar trims all 4 invisible resize borders.
        assertEquals(
            WinRect(left = 0, top = 0, right = 1920, bottom = 1080),
            computeNcCalcSizeRect(
                proposed = proposed,
                frameX = 8,
                frameY = 8,
                isMaximized = true,
                isFullscreen = false,
                autoHideTaskbarEdge = null,
            ),
        )

        // Maximized with auto-hide taskbar insets the matching monitor edge by 1px.
        assertEquals(
            WinRect(left = 0, top = 0, right = 1920, bottom = 1079),
            computeNcCalcSizeRect(proposed, 8, 8, isMaximized = true, isFullscreen = false, autoHideTaskbarEdge = TaskbarEdge.BOTTOM),
        )
        assertEquals(
            WinRect(left = 0, top = 1, right = 1920, bottom = 1080),
            computeNcCalcSizeRect(proposed, 8, 8, isMaximized = true, isFullscreen = false, autoHideTaskbarEdge = TaskbarEdge.TOP),
        )
        assertEquals(
            WinRect(left = 1, top = 0, right = 1920, bottom = 1080),
            computeNcCalcSizeRect(proposed, 8, 8, isMaximized = true, isFullscreen = false, autoHideTaskbarEdge = TaskbarEdge.LEFT),
        )
        assertEquals(
            WinRect(left = 0, top = 0, right = 1919, bottom = 1080),
            computeNcCalcSizeRect(proposed, 8, 8, isMaximized = true, isFullscreen = false, autoHideTaskbarEdge = TaskbarEdge.RIGHT),
        )

        // Fullscreen preserves the proposed bounds untouched.
        val fsRect = WinRect(0, 0, 1920, 1080)
        assertEquals(
            fsRect,
            computeNcCalcSizeRect(fsRect, 8, 8, isMaximized = false, isFullscreen = true, autoHideTaskbarEdge = TaskbarEdge.BOTTOM),
        )
    }

    @Test
    fun hitTestRoutesResizeBordersMaximizeInteractiveCaptionAndFullscreen() {
        val minimizeRect = PixelRect(1062f, 0f, 1108f, 36f)
        val maximizeRect = PixelRect(1108f, 0f, 1154f, 36f)
        val closeRect = PixelRect(1154f, 0f, 1200f, 36f)
        val interactive = listOf(minimizeRect, closeRect)

        fun hit(
            x: Int,
            y: Int,
            maximized: Boolean = false,
            fullscreen: Boolean = false,
            resizable: Boolean = true,
        ): Int = hitTestBorderlessClient(
            clientX = x,
            clientY = y,
            clientWidth = 1200,
            isMaximized = maximized,
            isFullscreen = fullscreen,
            isResizable = resizable,
            titleBarHeightPx = 36,
            topResizeBorderPx = 5,
            topCornerWidthPx = 12,
            maximizeButtonRect = maximizeRect,
            interactiveRects = interactive,
        )

        // Floating top resize edge and corners
        assertEquals(HTTOPLEFT, hit(4, 2))
        assertEquals(HTTOP, hit(500, 2))
        assertEquals(HTTOPRIGHT, hit(1195, 2))

        // Non-resizable windows disable top resize edge and corners
        assertEquals(HTCAPTION, hit(4, 2, resizable = false))
        assertEquals(HTCAPTION, hit(500, 2, resizable = false))
        assertEquals(HTCLIENT, hit(1195, 2, resizable = false)) // Close button reaches top edge

        // Maximized disables top resize edge so top-row clicks reach buttons & caption directly
        assertEquals(HTCAPTION, hit(500, 0, maximized = true))
        assertEquals(HTMAXBUTTON, hit(1130, 0, maximized = true))
        assertEquals(HTCLIENT, hit(1199, 0, maximized = true))

        // Fullscreen passes all coordinates straight to Compose (no resize border, no caption drag, no Snap Layouts)
        assertEquals(HTCLIENT, hit(4, 2, fullscreen = true))
        assertEquals(HTCLIENT, hit(500, 18, fullscreen = true))
        assertEquals(HTCLIENT, hit(1130, 18, fullscreen = true))

        // Title bar regions
        assertEquals(HTCAPTION, hit(300, 18))
        assertEquals(HTCLIENT, hit(1080, 18)) // Minimize
        assertEquals(HTMAXBUTTON, hit(1130, 18)) // Maximize -> Win11 Snap Layouts
        assertEquals(HTCLIENT, hit(1180, 18)) // Close

        // App body below title bar
        assertEquals(HTCLIENT, hit(300, 36))
        assertEquals(HTCLIENT, hit(300, 200))
    }

    @Test
    fun realWindowsFrameAttachesUpdatesAppearanceInPlaceAndDetachesCleanly() {
        if (!isWindowsOs() || GraphicsEnvironment.isHeadless()) return

        var hwnd: Pointer? = null
        var darkModeHresult: Int? = null
        var topClientOffsetPx: Int? = null
        var frameInsets: Insets? = null
        var initialBgRgb: Int? = null
        var updatedBgRgb: Int? = null
        val darkBg = Color(0xFF12110B)
        val lightBg = Color(0xFFF3F4F6)

        SwingUtilities.invokeAndWait {
            val frame = JFrame()
            frame.size = Dimension(800, 600)
            try {
                frame.addNotify()
                hwnd = Native.getComponentPointer(frame)
                val handle = WindowsBorderlessFrame.attach(
                    window = frame,
                    hitTestState = TitleBarHitTestState().apply { titleBarHeightPx = 36 },
                    initialAppearance = WindowsFrameAppearance(
                        captionColor = darkBg,
                        textColor = Color(0xFFF0E5D8),
                        windowBackground = darkBg,
                        isDarkTheme = true,
                    ),
                    onMaximizeHoverChanged = {},
                    onToggleMaximize = {},
                )
                try {
                    val ptr = hwnd
                    if (ptr != null) {
                        darkModeHresult = applyDwmTitleBarAttributes(ptr, darkBg, Color(0xFFF0E5D8), isDarkTheme = true)
                        val winRect = RECT()
                        val origin = POINT(0, 0)
                        val h = HWND(ptr)
                        User32.INSTANCE.GetWindowRect(h, winRect)
                        Native.load("user32", Win32TestUser32::class.java).ClientToScreen(h, origin)
                        topClientOffsetPx = origin.y - winRect.top
                    }
                    frame.validate()
                    frameInsets = frame.insets
                    initialBgRgb = frame.contentPane.background.rgb

                    // Live theme update must update backing color without unhooking WndProc.
                    handle.updateAppearance(
                        WindowsFrameAppearance(
                            captionColor = lightBg,
                            textColor = Color(0xFF181A1F),
                            windowBackground = lightBg,
                            isDarkTheme = false,
                        ),
                    )
                    updatedBgRgb = frame.contentPane.background.rgb
                } finally {
                    handle.close()
                }
            } finally {
                frame.dispose()
            }
        }

        assertNotNull(hwnd, "Expected Native.getComponentPointer to return a Win32 HWND")
        assertEquals(0, darkModeHresult, "Expected DwmSetWindowAttribute to return S_OK (0)")
        assertEquals(0, topClientOffsetPx, "Expected Win32 client top to flush-align with window top; frameInsets=$frameInsets")
        assertEquals(0, frameInsets?.top, "Expected AWT JFrame insets.top to be 0; frameInsets=$frameInsets")
        assertEquals(0xFF12110B.toInt(), initialBgRgb, "Expected initial AWT contentPane background to match darkBg")
        assertEquals(0xFFF3F4F6.toInt(), updatedBgRgb, "Expected updated AWT contentPane background to match lightBg")
    }
}

private interface Win32TestUser32 : com.sun.jna.win32.StdCallLibrary {
    fun ClientToScreen(hwnd: HWND, lpPoint: POINT): Boolean
}
