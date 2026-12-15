package hr.kotwave.windowchrome

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.sun.jna.CallbackReference
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.Shell32
import com.sun.jna.platform.win32.ShellAPI
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.DWORD
import com.sun.jna.platform.win32.WinDef.HBRUSH
import com.sun.jna.platform.win32.WinDef.HDC
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LPARAM
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.POINT
import com.sun.jna.platform.win32.WinDef.RECT
import com.sun.jna.platform.win32.WinDef.WPARAM
import com.sun.jna.platform.win32.WinNT.HANDLE
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Window
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

internal const val DWMWA_USE_IMMERSIVE_DARK_MODE_PRE_20H1: Int = 19
internal const val DWMWA_USE_IMMERSIVE_DARK_MODE: Int = 20
internal const val DWMWA_WINDOW_CORNER_PREFERENCE: Int = 33
internal const val DWMWA_CAPTION_COLOR: Int = 35
internal const val DWMWA_TEXT_COLOR: Int = 36

internal const val DWMWCP_ROUND: Int = 2

internal const val HTTRANSPARENT: Int = -1
internal const val HTCLIENT: Int = 1
internal const val HTCAPTION: Int = 2
internal const val HTMAXBUTTON: Int = 9
internal const val HTLEFT: Int = 10
internal const val HTRIGHT: Int = 11
internal const val HTTOP: Int = 12
internal const val HTTOPLEFT: Int = 13
internal const val HTTOPRIGHT: Int = 14
internal const val HTBOTTOM: Int = 15
internal const val HTBOTTOMLEFT: Int = 16
internal const val HTBOTTOMRIGHT: Int = 17

private const val DWM_BOOL_FALSE = 0
private const val DWM_BOOL_TRUE = 1
private const val S_OK = 0

private const val GWLP_WNDPROC = -4
private const val WS_THICKFRAME = 0x00040000

private const val WM_ERASEBKGND = 0x0014
private const val WM_NCDESTROY = 0x0082
private const val WM_NCCALCSIZE = 0x0083
private const val WM_NCHITTEST = 0x0084
private const val WM_NCMOUSEMOVE = 0x00A0
private const val WM_NCLBUTTONDOWN = 0x00A1
private const val WM_NCLBUTTONUP = 0x00A2
private const val WM_NCLBUTTONDBLCLK = 0x00A3
private const val WM_NCMOUSELEAVE = 0x02A2

private const val SWP_NOSIZE = 0x0001
private const val SWP_NOMOVE = 0x0002
private const val SWP_NOZORDER = 0x0004
private const val SWP_NOACTIVATE = 0x0010
private const val SWP_FRAMECHANGED = 0x0020

private const val SM_CXFIXEDFRAME = 7
private const val SM_CYFIXEDFRAME = 8
private const val SM_CXSIZEFRAME = 32
private const val SM_CYSIZEFRAME = 33
private const val SM_CXPADDEDBORDER = 92

private const val TME_LEAVE = 0x00000002
private const val TME_NONCLIENT = 0x00000010

private const val ABM_GETSTATE = 0x00000004
private const val ABM_GETTASKBARPOS = 0x00000005
private const val ABM_GETAUTOHIDEBAREX = 0x0000000B
private const val ABS_AUTOHIDE = 0x00000001
private const val ABE_LEFT = 0
private const val ABE_TOP = 1
private const val ABE_RIGHT = 2
private const val ABE_BOTTOM = 3
private const val MONITORINFOF_PRIMARY = 0x00000001

private fun isResizeBorderHit(hit: Int): Boolean = hit in HTLEFT..HTBOTTOMRIGHT

/** Screen edge where an auto-hide Windows taskbar resides on the window's monitor. */
internal enum class TaskbarEdge(val win32Edge: Int) {
    LEFT(ABE_LEFT),
    TOP(ABE_TOP),
    RIGHT(ABE_RIGHT),
    BOTTOM(ABE_BOTTOM),
}

/** Integer rectangle representation used by pure `WM_NCCALCSIZE` calculations. */
internal data class WinRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/** Axis-aligned rectangle in physical client pixels (matches Compose `boundsInWindow()`). */
internal data class PixelRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun contains(x: Int, y: Int): Boolean =
        x >= left && x < right && y >= top && y < bottom
}

/** Snapshot of appearance attributes applied without reinstalling `GWLP_WNDPROC`. */
internal data class WindowsFrameAppearance(
    val captionColor: Color,
    val textColor: Color,
    val windowBackground: Color,
    val isDarkTheme: Boolean,
)

/** Mutable hit-test layout snapshot published by Compose and read on the Win32 `AWT-Windows` thread. */
internal class TitleBarHitTestState {
    @Volatile var titleBarHeightPx: Int = 0
    @Volatile var topResizeBorderPx: Int = 6
    @Volatile var topCornerWidthPx: Int = 12
    @Volatile var isFullscreen: Boolean = false
    @Volatile var maximizeButtonRect: PixelRect? = null
    private val interactiveRects = ConcurrentHashMap<Any, PixelRect>()

    fun putInteractiveRect(key: Any, rect: PixelRect) {
        interactiveRects[key] = rect
    }

    fun removeInteractiveRect(key: Any) {
        interactiveRects.remove(key)
    }

    fun interactiveRectsSnapshot(): Collection<PixelRect> = interactiveRects.values
}

/** Pure `WM_NCCALCSIZE` client rect calculation for floating, maximized (+ auto-hide taskbar), and fullscreen states. */
internal fun computeNcCalcSizeRect(
    proposed: WinRect,
    frameX: Int,
    frameY: Int,
    isMaximized: Boolean,
    isFullscreen: Boolean,
    autoHideTaskbarEdge: TaskbarEdge? = null,
    autoHideInsetPx: Int = 1,
): WinRect {
    if (isFullscreen) {
        return proposed
    }
    var left = proposed.left + frameX
    var top = if (isMaximized) proposed.top + frameY else proposed.top
    var right = proposed.right - frameX
    var bottom = proposed.bottom - frameY
    if (isMaximized && autoHideTaskbarEdge != null && autoHideInsetPx > 0) {
        when (autoHideTaskbarEdge) {
            TaskbarEdge.LEFT -> left += autoHideInsetPx
            TaskbarEdge.TOP -> top += autoHideInsetPx
            TaskbarEdge.RIGHT -> right -= autoHideInsetPx
            TaskbarEdge.BOTTOM -> bottom -= autoHideInsetPx
        }
    }
    return WinRect(left = left, top = top, right = right, bottom = bottom)
}

/** Pure Win32 `WM_NCHITTEST` resolver for a borderless client area. */
internal fun hitTestBorderlessClient(
    clientX: Int,
    clientY: Int,
    clientWidth: Int,
    isMaximized: Boolean,
    isFullscreen: Boolean = false,
    isResizable: Boolean = true,
    titleBarHeightPx: Int,
    topResizeBorderPx: Int,
    topCornerWidthPx: Int,
    maximizeButtonRect: PixelRect?,
    interactiveRects: Iterable<PixelRect>,
): Int {
    if (isFullscreen) {
        return HTCLIENT
    }
    if (isResizable && !isMaximized && clientY in 0 until topResizeBorderPx) {
        return when {
            clientX < topCornerWidthPx -> HTTOPLEFT
            clientX >= clientWidth - topCornerWidthPx -> HTTOPRIGHT
            else -> HTTOP
        }
    }
    if (maximizeButtonRect?.contains(clientX, clientY) == true) {
        return HTMAXBUTTON
    }
    for (rect in interactiveRects) {
        if (rect.contains(clientX, clientY)) return HTCLIENT
    }
    if (clientY in 0 until titleBarHeightPx) {
        return HTCAPTION
    }
    return HTCLIENT
}

/** Converts a Compose [Color] into a Win32 COLORREF (`0x00BBGGRR`). */
internal fun Color.toWin32ColorRef(): Int {
    val argb = toArgb()
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    return (b shl 16) or (g shl 8) or r
}

internal fun interface DwmAttributeSetter {
    fun setIntAttribute(hwnd: Pointer, attribute: Int, value: Int): Int
}

internal fun applyDwmTitleBarAttributes(
    hwnd: Pointer,
    captionColor: Color,
    textColor: Color,
    isDarkTheme: Boolean = true,
    setter: DwmAttributeSetter = nativeDwmSetter,
): Int {
    val darkFlag = if (isDarkTheme) DWM_BOOL_TRUE else DWM_BOOL_FALSE
    var darkModeResult = setter.setIntAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, darkFlag)
    if (darkModeResult != S_OK) {
        darkModeResult = setter.setIntAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_PRE_20H1, darkFlag)
    }
    setter.setIntAttribute(hwnd, DWMWA_CAPTION_COLOR, captionColor.toWin32ColorRef())
    setter.setIntAttribute(hwnd, DWMWA_TEXT_COLOR, textColor.toWin32ColorRef())
    return darkModeResult
}

@Structure.FieldOrder("cxLeftWidth", "cxRightWidth", "cyTopHeight", "cyBottomHeight")
internal open class Margins(
    @JvmField var cxLeftWidth: Int = 0,
    @JvmField var cxRightWidth: Int = 0,
    @JvmField var cyTopHeight: Int = 0,
    @JvmField var cyBottomHeight: Int = 0,
) : Structure()

@Structure.FieldOrder("cbSize", "dwFlags", "hwndTrack", "dwHoverTime")
internal open class TrackMouseEventStruct(
    @JvmField var cbSize: Int = 0,
    @JvmField var dwFlags: Int = 0,
    @JvmField var hwndTrack: HWND? = null,
    @JvmField var dwHoverTime: Int = 0,
) : Structure() {
    init {
        cbSize = size()
    }
}

private interface Dwmapi : StdCallLibrary {
    fun DwmSetWindowAttribute(
        hwnd: Pointer,
        dwAttribute: Int,
        pvAttribute: IntByReference,
        cbAttribute: Int,
    ): Int

    fun DwmExtendFrameIntoClientArea(
        hwnd: Pointer,
        pMarInset: Margins,
    ): Int
}

private interface Gdi32Ex : StdCallLibrary {
    fun CreateSolidBrush(color: Int): HBRUSH
    fun DeleteObject(ho: HANDLE): Boolean
}

private interface User32Ex : StdCallLibrary {
    fun IsZoomed(hWnd: HWND): Boolean
    fun GetClientRect(hWnd: HWND, lpRect: RECT): Boolean
    fun FillRect(hDC: HDC, lprc: RECT, hbr: HBRUSH): Int
    fun ClientToScreen(hWnd: HWND, lpPoint: POINT): Boolean
    fun GetDpiForWindow(hWnd: HWND): Int
    fun GetSystemMetrics(nIndex: Int): Int
    fun GetSystemMetricsForDpi(nIndex: Int, dpi: Int): Int
    fun CallWindowProcW(
        lpPrevWndFunc: Pointer,
        hWnd: HWND,
        msg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): LRESULT

    fun SetWindowPos(
        hWnd: HWND,
        hWndInsertAfter: HWND?,
        x: Int,
        y: Int,
        cx: Int,
        cy: Int,
        uFlags: Int,
    ): Boolean

    fun EnumChildWindows(hWndParent: HWND, lpEnumFunc: WinUser.WNDENUMPROC, lParam: Pointer?): Boolean
    fun TrackMouseEvent(lpEventTrack: TrackMouseEventStruct): Boolean
}

private val dwmapi: Dwmapi by lazy { Native.load("dwmapi", Dwmapi::class.java) }
private val gdi32: Gdi32Ex by lazy { Native.load("gdi32", Gdi32Ex::class.java) }
private val user32: User32Ex by lazy { Native.load("user32", User32Ex::class.java) }

private val nativeDwmSetter = DwmAttributeSetter { hwnd, attribute, value ->
    dwmapi.DwmSetWindowAttribute(hwnd, attribute, IntByReference(value), Int.SIZE_BYTES)
}

private data class HookedChild(
    val hwnd: HWND,
    val originalProc: Pointer,
    val callback: WinUser.WindowProc,
)

/** Handle returned by [WindowsBorderlessFrame.attach] supporting in-place updates and teardown. */
internal interface WindowsBorderlessFrameHandle : AutoCloseable {
    fun updateAppearance(appearance: WindowsFrameAppearance)
    fun notifyFrameChanged()
}

/**
 * Installs a native Win32 borderless frame (`GWLP_WNDPROC`, `WM_NCCALCSIZE`, `WM_NCHITTEST`,
 * `WM_ERASEBKGND`, and DWM shadow/corner/theme attributes) on a decorated AWT [Window] so Compose
 * renders the title bar while Windows handles snapping, edge resizing, and Win11 Snap Layouts.
 */
internal class WindowsBorderlessFrame private constructor(
    private val window: Window,
    private val frameHwnd: HWND,
    private val originalFrameProc: Pointer,
    @Suppress("unused") private val frameCallback: WinUser.WindowProc,
    private val hookedChildren: ConcurrentHashMap<Long, HookedChild>,
    private val brushLock: Any,
    private val backgroundBrushRef: AtomicReference<HBRUSH?>,
) : WindowsBorderlessFrameHandle {

    private val closed = AtomicBoolean(false)

    val isClosed: Boolean get() = closed.get()

    override fun updateAppearance(appearance: WindowsFrameAppearance) {
        if (closed.get()) return
        val newBrush = gdi32.CreateSolidBrush(appearance.windowBackground.toWin32ColorRef())
        var oldBrush: HBRUSH? = null
        var discardNew = false
        synchronized(brushLock) {
            if (closed.get()) {
                discardNew = true
            } else {
                oldBrush = backgroundBrushRef.getAndSet(newBrush)
            }
        }
        if (discardNew) {
            runCatching { gdi32.DeleteObject(newBrush) }
            return
        }
        if (oldBrush != null) {
            runCatching { gdi32.DeleteObject(oldBrush) }
        }
        runCatching {
            applyDwmTitleBarAttributes(
                hwnd = frameHwnd.pointer,
                captionColor = appearance.captionColor,
                textColor = appearance.textColor,
                isDarkTheme = appearance.isDarkTheme,
            )
        }
        applyAwtBackground(window, java.awt.Color(appearance.windowBackground.toArgb()))
    }

    override fun notifyFrameChanged() {
        if (closed.get()) return
        runCatching {
            user32.SetWindowPos(
                frameHwnd,
                null,
                0,
                0,
                0,
                0,
                SWP_FRAMECHANGED or SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE,
            )
        }
        SwingUtilities.invokeLater {
            if (!closed.get() && window.isDisplayable) {
                window.revalidate()
                window.repaint()
            }
        }
    }

    override fun close() {
        closeInternal(isWindowDestroying = false)
    }

    internal fun closeInternal(isWindowDestroying: Boolean) {
        if (!closed.compareAndSet(false, true)) return
        val children = hookedChildren.values.toList()
        hookedChildren.clear()
        for (child in children) {
            runCatching {
                User32.INSTANCE.SetWindowLongPtr(child.hwnd, GWLP_WNDPROC, child.originalProc)
            }
        }
        runCatching {
            User32.INSTANCE.SetWindowLongPtr(frameHwnd, GWLP_WNDPROC, originalFrameProc)
        }
        if (!isWindowDestroying && window.isDisplayable) {
            runCatching {
                dwmapi.DwmExtendFrameIntoClientArea(frameHwnd.pointer, Margins(0, 0, 0, 0))
                user32.SetWindowPos(
                    frameHwnd,
                    null,
                    0,
                    0,
                    0,
                    0,
                    SWP_FRAMECHANGED or SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE,
                )
            }
        }
        synchronized(brushLock) {
            val brush = backgroundBrushRef.getAndSet(null)
            if (brush != null) {
                runCatching { gdi32.DeleteObject(brush) }
            }
        }
        activeFrames.remove(Pointer.nativeValue(frameHwnd.pointer))
    }

    companion object {
        // Strong references keep JNA WindowProc callbacks reachable until WM_NCDESTROY or close().
        private val activeFrames = ConcurrentHashMap<Long, WindowsBorderlessFrame>()

        fun attach(
            window: Window,
            hitTestState: TitleBarHitTestState,
            initialAppearance: WindowsFrameAppearance,
            onMaximizeHoverChanged: (Boolean) -> Unit,
            onToggleMaximize: () -> Unit,
            osName: String = System.getProperty("os.name").orEmpty(),
        ): WindowsBorderlessFrameHandle {
            if (!isWindowsOs(osName)) {
                return object : WindowsBorderlessFrameHandle {
                    override fun updateAppearance(appearance: WindowsFrameAppearance) = Unit
                    override fun notifyFrameChanged() = Unit
                    override fun close() = Unit
                }
            }

            val latestAppearance = AtomicReference(initialAppearance)
            val cancelled = AtomicBoolean(false)
            val attachedRef = AtomicReference<WindowsBorderlessFrame?>(null)
            applyAwtBackground(window, java.awt.Color(initialAppearance.windowBackground.toArgb()))

            var listener: WindowAdapter? = null

            fun tryInstall(): Boolean {
                if (cancelled.get() || attachedRef.get() != null || !window.isDisplayable) {
                    return attachedRef.get() != null
                }
                val installed = runCatching {
                    val pointer = Native.getComponentPointer(window) ?: return false
                    install(
                        window = window,
                        framePointer = pointer,
                        hitTestState = hitTestState,
                        latestAppearance = latestAppearance,
                        onMaximizeHoverChanged = onMaximizeHoverChanged,
                        onToggleMaximize = onToggleMaximize,
                    )
                }.onFailure { err ->
                    System.err.println("WindowsBorderlessFrame attach failed: ${err::class.java.name}: ${err.message}")
                }.getOrNull() ?: return false

                if (cancelled.get() || !attachedRef.compareAndSet(null, installed)) {
                    installed.close()
                    return false
                }
                return true
            }

            if (!tryInstall()) {
                val adapter = object : WindowAdapter() {
                    override fun windowOpened(e: WindowEvent) {
                        window.removeWindowListener(this)
                        tryInstall()
                    }
                }
                listener = adapter
                window.addWindowListener(adapter)
            }

            return object : WindowsBorderlessFrameHandle {
                override fun updateAppearance(appearance: WindowsFrameAppearance) {
                    latestAppearance.set(appearance)
                    if (cancelled.get()) return
                    val current = attachedRef.get()
                    if (current != null) {
                        current.updateAppearance(appearance)
                    } else {
                        applyAwtBackground(window, java.awt.Color(appearance.windowBackground.toArgb()))
                    }
                }

                override fun notifyFrameChanged() {
                    if (cancelled.get()) return
                    attachedRef.get()?.notifyFrameChanged()
                }

                override fun close() {
                    cancelled.set(true)
                    listener?.let { window.removeWindowListener(it) }
                    attachedRef.getAndSet(null)?.close()
                }
            }
        }

        private fun systemMetricForWindow(hwnd: HWND, metric: Int): Int = runCatching {
            val dpi = user32.GetDpiForWindow(hwnd).takeIf { it > 0 } ?: 96
            user32.GetSystemMetricsForDpi(metric, dpi)
        }.getOrElse {
            user32.GetSystemMetrics(metric)
        }

        private fun isWindowStyleResizable(hwnd: HWND): Boolean = runCatching {
            (User32.INSTANCE.GetWindowLong(hwnd, WinUser.GWL_STYLE) and WS_THICKFRAME) != 0
        }.getOrDefault(true)

        private fun isWindowFullscreen(window: Window, hitTestState: TitleBarHitTestState): Boolean {
            if (hitTestState.isFullscreen) return true
            return runCatching { window.graphicsConfiguration?.device?.fullScreenWindow === window }.getOrDefault(false)
        }

        private fun detectAutoHideTaskbarEdge(hwnd: HWND): TaskbarEdge? = runCatching {
            val stateData = ShellAPI.APPBARDATA()
            stateData.cbSize.setValue(stateData.size().toLong())
            val state = Shell32.INSTANCE.SHAppBarMessage(DWORD(ABM_GETSTATE.toLong()), stateData).toInt()
            if ((state and ABS_AUTOHIDE) == 0) return null

            val monitor = User32.INSTANCE.MonitorFromWindow(hwnd, WinUser.MONITOR_DEFAULTTONEAREST)
            val monitorInfo = WinUser.MONITORINFO()
            monitorInfo.cbSize = monitorInfo.size()
            val hasMonitorInfo = monitor != null && User32.INSTANCE.GetMonitorInfo(monitor, monitorInfo).booleanValue()

            if (hasMonitorInfo) {
                for (edge in listOf(TaskbarEdge.BOTTOM, TaskbarEdge.TOP, TaskbarEdge.LEFT, TaskbarEdge.RIGHT)) {
                    val query = ShellAPI.APPBARDATA()
                    query.cbSize.setValue(query.size().toLong())
                    query.uEdge.setValue(edge.win32Edge.toLong())
                    query.rc.left = monitorInfo.rcMonitor.left
                    query.rc.top = monitorInfo.rcMonitor.top
                    query.rc.right = monitorInfo.rcMonitor.right
                    query.rc.bottom = monitorInfo.rcMonitor.bottom
                    val barHwnd = Shell32.INSTANCE.SHAppBarMessage(DWORD(ABM_GETAUTOHIDEBAREX.toLong()), query).toLong()
                    if (barHwnd != 0L) return edge
                }
                if ((monitorInfo.dwFlags and MONITORINFOF_PRIMARY) == 0) return null
            }

            val posData = ShellAPI.APPBARDATA()
            posData.cbSize.setValue(posData.size().toLong())
            val ok = Shell32.INSTANCE.SHAppBarMessage(DWORD(ABM_GETTASKBARPOS.toLong()), posData).toLong() != 0L
            if (!ok) return null
            TaskbarEdge.entries.firstOrNull { it.win32Edge == posData.uEdge.toInt() }
        }.getOrNull()

        private fun install(
            window: Window,
            framePointer: Pointer,
            hitTestState: TitleBarHitTestState,
            latestAppearance: AtomicReference<WindowsFrameAppearance>,
            onMaximizeHoverChanged: (Boolean) -> Unit,
            onToggleMaximize: () -> Unit,
        ): WindowsBorderlessFrame {
            val frameHwnd = HWND(framePointer)
            val frameKey = Pointer.nativeValue(framePointer)
            activeFrames.remove(frameKey)?.close()

            val initialAppearance = latestAppearance.get()
            val brushLock = Any()
            val backgroundBrushRef = AtomicReference<HBRUSH?>(
                gdi32.CreateSolidBrush(initialAppearance.windowBackground.toWin32ColorRef()),
            )
            val hookedChildren = ConcurrentHashMap<Long, HookedChild>()
            val instanceRef = AtomicReference<WindowsBorderlessFrame?>()

            try {
                var maximizeHovered = false
                var maximizePressed = false
                var trackingNcLeave = false

                fun updateMaxHover(hovered: Boolean) {
                    if (maximizeHovered == hovered) return
                    maximizeHovered = hovered
                    SwingUtilities.invokeLater { onMaximizeHoverChanged(hovered) }
                }

                fun eraseWithBackground(hwnd: HWND, wParam: WPARAM): LRESULT? {
                    val hdcPtr = Pointer(wParam.toLong())
                    if (Pointer.nativeValue(hdcPtr) == 0L) return null
                    synchronized(brushLock) {
                        val brush = backgroundBrushRef.get() ?: return null
                        val rect = RECT()
                        if (user32.GetClientRect(hwnd, rect)) {
                            user32.FillRect(HDC(hdcPtr), rect, brush)
                        }
                        return LRESULT(1)
                    }
                }

                fun hitTestAtScreen(lParam: LPARAM): Int {
                    val raw = lParam.toLong()
                    val screenX = (raw and 0xFFFFL).toShort().toInt()
                    val screenY = ((raw ushr 16) and 0xFFFFL).toShort().toInt()
                    val origin = POINT(0, 0)
                    val clientRect = RECT()
                    if (!user32.ClientToScreen(frameHwnd, origin) || !user32.GetClientRect(frameHwnd, clientRect)) {
                        return HTCLIENT
                    }
                    return hitTestBorderlessClient(
                        clientX = screenX - origin.x,
                        clientY = screenY - origin.y,
                        clientWidth = clientRect.right - clientRect.left,
                        isMaximized = user32.IsZoomed(frameHwnd),
                        isFullscreen = isWindowFullscreen(window, hitTestState),
                        isResizable = isWindowStyleResizable(frameHwnd),
                        titleBarHeightPx = hitTestState.titleBarHeightPx,
                        topResizeBorderPx = hitTestState.topResizeBorderPx,
                        topCornerWidthPx = hitTestState.topCornerWidthPx,
                        maximizeButtonRect = hitTestState.maximizeButtonRect,
                        interactiveRects = hitTestState.interactiveRectsSnapshot(),
                    )
                }

                fun hookChildWindows() {
                    user32.EnumChildWindows(
                        frameHwnd,
                        WinUser.WNDENUMPROC { childHwnd, _ ->
                            val childKey = Pointer.nativeValue(childHwnd.pointer)
                            if (!hookedChildren.containsKey(childKey)) {
                                // Pre-populate original WndProc before SetWindowLongPtr activates the callback.
                                val currentChildProc = User32.INSTANCE.GetWindowLongPtr(childHwnd, GWLP_WNDPROC)
                                val origChildProcRef = AtomicReference<Pointer?>(currentChildProc?.toPointer())
                                val childProc = WinUser.WindowProc { hwnd, uMsg, wParam, lParam ->
                                    val prev = origChildProcRef.get()
                                    try {
                                        when (uMsg) {
                                            WM_ERASEBKGND -> {
                                                // Mark child-HWND background erased without running GDI FillRect over the canvas.
                                                return@WindowProc LRESULT(1)
                                            }
                                            WM_NCHITTEST -> {
                                                if (hitTestAtScreen(lParam) != HTCLIENT) {
                                                    return@WindowProc LRESULT(HTTRANSPARENT.toLong())
                                                }
                                            }
                                            WM_NCDESTROY -> {
                                                hookedChildren.remove(childKey)
                                                if (prev != null) {
                                                    User32.INSTANCE.SetWindowLongPtr(hwnd, GWLP_WNDPROC, prev)
                                                }
                                            }
                                        }
                                    } catch (_: Throwable) {
                                        // Fall through to the original WndProc so exceptions never cross native boundaries.
                                    }
                                    if (prev != null) {
                                        user32.CallWindowProcW(prev, hwnd, uMsg, wParam, lParam)
                                    } else {
                                        LRESULT(0)
                                    }
                                }
                                val prev = User32.INSTANCE.SetWindowLongPtr(
                                    childHwnd,
                                    GWLP_WNDPROC,
                                    CallbackReference.getFunctionPointer(childProc),
                                )
                                if (prev != null && Pointer.nativeValue(prev) != 0L) {
                                    origChildProcRef.set(prev)
                                    hookedChildren[childKey] = HookedChild(childHwnd, prev, childProc)
                                }
                            }
                            true
                        },
                        null,
                    )
                }

                // Pre-populate original WndProc before SetWindowLongPtr activates the callback.
                val currentFrameProc = User32.INSTANCE.GetWindowLongPtr(frameHwnd, GWLP_WNDPROC)
                val origFrameProcRef = AtomicReference<Pointer?>(currentFrameProc?.toPointer())
                val frameProc = WinUser.WindowProc { hwnd, uMsg, wParam, lParam ->
                    val prev = origFrameProcRef.get()
                    try {
                        when (uMsg) {
                            WM_ERASEBKGND -> {
                                eraseWithBackground(hwnd, wParam)?.let { return@WindowProc it }
                            }
                            WM_NCCALCSIZE -> {
                                // Both wParam == 0 (LPRECT) and wParam != 0 (NCCALCSIZE_PARAMS.rgrc[0]) store RECT at offset 0.
                                if (lParam.toLong() != 0L) {
                                    val rectPtr = Pointer(lParam.toLong())
                                    val proposed = WinRect(
                                        left = rectPtr.getInt(0),
                                        top = rectPtr.getInt(4),
                                        right = rectPtr.getInt(8),
                                        bottom = rectPtr.getInt(12),
                                    )
                                    val isZoomed = user32.IsZoomed(hwnd)
                                    val isFullscreen = isWindowFullscreen(window, hitTestState)
                                    val isResizable = isWindowStyleResizable(hwnd)
                                    val frameX: Int
                                    val frameY: Int
                                    if (isResizable) {
                                        val pad = systemMetricForWindow(hwnd, SM_CXPADDEDBORDER)
                                        frameX = systemMetricForWindow(hwnd, SM_CXSIZEFRAME) + pad
                                        frameY = systemMetricForWindow(hwnd, SM_CYSIZEFRAME) + pad
                                    } else {
                                        frameX = systemMetricForWindow(hwnd, SM_CXFIXEDFRAME)
                                        frameY = systemMetricForWindow(hwnd, SM_CYFIXEDFRAME)
                                    }
                                    val autoHideEdge = if (isZoomed && !isFullscreen) {
                                        detectAutoHideTaskbarEdge(hwnd)
                                    } else {
                                        null
                                    }
                                    val adjusted = computeNcCalcSizeRect(
                                        proposed = proposed,
                                        frameX = frameX,
                                        frameY = frameY,
                                        isMaximized = isZoomed,
                                        isFullscreen = isFullscreen,
                                        autoHideTaskbarEdge = autoHideEdge,
                                    )
                                    rectPtr.setInt(0, adjusted.left)
                                    rectPtr.setInt(4, adjusted.top)
                                    rectPtr.setInt(8, adjusted.right)
                                    rectPtr.setInt(12, adjusted.bottom)
                                    return@WindowProc LRESULT(0)
                                }
                            }
                            WM_NCHITTEST -> {
                                val fullscreen = isWindowFullscreen(window, hitTestState)
                                val resizable = isWindowStyleResizable(hwnd)
                                if (!fullscreen && resizable && prev != null) {
                                    val defHit = user32.CallWindowProcW(prev, hwnd, uMsg, wParam, lParam).toInt()
                                    if (isResizeBorderHit(defHit)) {
                                        return@WindowProc LRESULT(defHit.toLong())
                                    }
                                }
                                return@WindowProc LRESULT(hitTestAtScreen(lParam).toLong())
                            }
                            WM_NCMOUSEMOVE -> {
                                val overMax = wParam.toInt() == HTMAXBUTTON
                                updateMaxHover(overMax)
                                if (overMax && !trackingNcLeave) {
                                    trackingNcLeave = user32.TrackMouseEvent(
                                        TrackMouseEventStruct(
                                            dwFlags = TME_NONCLIENT or TME_LEAVE,
                                            hwndTrack = hwnd,
                                        ),
                                    )
                                }
                            }
                            WM_NCMOUSELEAVE -> {
                                trackingNcLeave = false
                                maximizePressed = false
                                updateMaxHover(false)
                            }
                            WM_NCLBUTTONDOWN, WM_NCLBUTTONDBLCLK -> {
                                if (wParam.toInt() == HTMAXBUTTON) {
                                    maximizePressed = true
                                    return@WindowProc LRESULT(0)
                                }
                            }
                            WM_NCLBUTTONUP -> {
                                if (wParam.toInt() == HTMAXBUTTON && maximizePressed) {
                                    maximizePressed = false
                                    SwingUtilities.invokeLater { onToggleMaximize() }
                                    return@WindowProc LRESULT(0)
                                }
                                maximizePressed = false
                            }
                            WM_NCDESTROY -> {
                                instanceRef.get()?.closeInternal(isWindowDestroying = true)
                            }
                        }
                    } catch (_: Throwable) {
                        // Fall through to the original WndProc so exceptions never cross native boundaries.
                    }
                    if (prev != null) {
                        user32.CallWindowProcW(prev, hwnd, uMsg, wParam, lParam)
                    } else {
                        LRESULT(0)
                    }
                }

                val previousProc = User32.INSTANCE.SetWindowLongPtr(
                    frameHwnd,
                    GWLP_WNDPROC,
                    CallbackReference.getFunctionPointer(frameProc),
                ) ?: error("SetWindowLongPtr(GWLP_WNDPROC) returned null for frame HWND")
                origFrameProcRef.set(previousProc)

                val instance = WindowsBorderlessFrame(
                    window = window,
                    frameHwnd = frameHwnd,
                    originalFrameProc = previousProc,
                    frameCallback = frameProc,
                    hookedChildren = hookedChildren,
                    brushLock = brushLock,
                    backgroundBrushRef = backgroundBrushRef,
                )
                instanceRef.set(instance)
                activeFrames[frameKey] = instance

                hookChildWindows()
                SwingUtilities.invokeLater {
                    if (!instance.isClosed) {
                        val currentAppearance = latestAppearance.get()
                        applyAwtBackground(window, java.awt.Color(currentAppearance.windowBackground.toArgb()))
                        hookChildWindows()
                    }
                }

                applyDwmTitleBarAttributes(
                    hwnd = framePointer,
                    captionColor = initialAppearance.captionColor,
                    textColor = initialAppearance.textColor,
                    isDarkTheme = initialAppearance.isDarkTheme,
                )
                dwmapi.DwmSetWindowAttribute(
                    framePointer,
                    DWMWA_WINDOW_CORNER_PREFERENCE,
                    IntByReference(DWMWCP_ROUND),
                    Int.SIZE_BYTES,
                )
                dwmapi.DwmExtendFrameIntoClientArea(framePointer, Margins(cyTopHeight = 1))
                user32.SetWindowPos(
                    frameHwnd,
                    null,
                    0,
                    0,
                    0,
                    0,
                    SWP_FRAMECHANGED or SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE,
                )
                SwingUtilities.invokeLater {
                    if (!instance.isClosed) {
                        window.revalidate()
                        window.repaint()
                    }
                }

                return instance
            } catch (t: Throwable) {
                val created = instanceRef.get()
                if (created != null) {
                    created.close()
                } else {
                    synchronized(brushLock) {
                        backgroundBrushRef.getAndSet(null)?.let { runCatching { gdi32.DeleteObject(it) } }
                    }
                }
                throw t
            }
        }
    }
}
