package hr.kotwave.windowchrome

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.WindowState
import java.awt.Dialog
import java.awt.Dimension
import java.awt.Frame
import java.awt.Window
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import kotlin.math.roundToInt

/** Palette for the reusable custom desktop window chrome and OS backing surface. */
@Immutable
public data class WindowChromeColors(
    public val captionBackground: Color,
    public val captionText: Color,
    public val buttonInk: Color,
    public val buttonHoverBackground: Color,
    public val buttonHoverInk: Color,
    public val closeHoverBackground: Color = DefaultCloseHoverBackground,
    public val closeHoverInk: Color = Color.White,
    public val unfocusedButtonInk: Color = buttonInk.copy(alpha = 0.55f),
    public val windowBackground: Color = captionBackground,
    public val windowBorder: Color = buttonInk.copy(alpha = 0.16f),
    public val isDarkTheme: Boolean = windowBackground.luminance() < 0.5f,
) {
    public companion object {
        private val DefaultCloseHoverBackground: Color = Color(0xFFC42B1C)

        /** Ready-to-use dark neutral chrome palette. */
        public fun dark(
            captionBackground: Color = Color(0xFF18191C),
            captionText: Color = Color(0xFFECEEF2),
            buttonInk: Color = Color(0xFFA0A6B2),
            buttonHoverBackground: Color = Color(0xFF2A2D33),
            buttonHoverInk: Color = Color(0xFFFFFFFF),
            closeHoverBackground: Color = DefaultCloseHoverBackground,
            closeHoverInk: Color = Color.White,
            unfocusedButtonInk: Color = buttonInk.copy(alpha = 0.55f),
            windowBackground: Color = captionBackground,
            windowBorder: Color = Color(0x29FFFFFF),
        ): WindowChromeColors = WindowChromeColors(
            captionBackground = captionBackground,
            captionText = captionText,
            buttonInk = buttonInk,
            buttonHoverBackground = buttonHoverBackground,
            buttonHoverInk = buttonHoverInk,
            closeHoverBackground = closeHoverBackground,
            closeHoverInk = closeHoverInk,
            unfocusedButtonInk = unfocusedButtonInk,
            windowBackground = windowBackground,
            windowBorder = windowBorder,
            isDarkTheme = true,
        )

        /** Ready-to-use light neutral chrome palette. */
        public fun light(
            captionBackground: Color = Color(0xFFF3F4F6),
            captionText: Color = Color(0xFF181A1F),
            buttonInk: Color = Color(0xFF525866),
            buttonHoverBackground: Color = Color(0xFFE3E6EC),
            buttonHoverInk: Color = Color(0xFF111317),
            closeHoverBackground: Color = DefaultCloseHoverBackground,
            closeHoverInk: Color = Color.White,
            unfocusedButtonInk: Color = buttonInk.copy(alpha = 0.55f),
            windowBackground: Color = captionBackground,
            windowBorder: Color = Color(0x26000000),
        ): WindowChromeColors = WindowChromeColors(
            captionBackground = captionBackground,
            captionText = captionText,
            buttonInk = buttonInk,
            buttonHoverBackground = buttonHoverBackground,
            buttonHoverInk = buttonHoverInk,
            closeHoverBackground = closeHoverBackground,
            closeHoverInk = closeHoverInk,
            unfocusedButtonInk = unfocusedButtonInk,
            windowBackground = windowBackground,
            windowBorder = windowBorder,
            isDarkTheme = false,
        )
    }
}

/** Localized accessibility labels for the window caption buttons. */
@Immutable
public data class WindowChromeLabels(
    public val minimize: String = "Minimize",
    public val maximize: String = "Maximize",
    public val restore: String = "Restore",
    public val close: String = "Close",
)

internal val LocalTitleBarHitTest = staticCompositionLocalOf<TitleBarHitTestState?> { null }

/**
 * Marks a composable inside [CustomWindowFrame]'s `titleBarContent` as interactive (`HTCLIENT`)
 * so clicks/drags reach Compose instead of dragging the window as `HTCAPTION`.
 */
public fun Modifier.titleBarInteractive(): Modifier = this then TitleBarInteractiveElement

private object TitleBarInteractiveElement : ModifierNodeElement<TitleBarInteractiveNode>() {
    override fun create(): TitleBarInteractiveNode = TitleBarInteractiveNode()

    override fun update(node: TitleBarInteractiveNode) = Unit

    override fun InspectorInfo.inspectableProperties() {
        name = "titleBarInteractive"
    }

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = System.identityHashCode(this)
}

private class TitleBarInteractiveNode :
    Modifier.Node(),
    CompositionLocalConsumerModifierNode,
    GlobalPositionAwareModifierNode {

    private var registeredState: TitleBarHitTestState? = null

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val state = currentValueOf(LocalTitleBarHitTest)
        if (registeredState != null && registeredState !== state) {
            registeredState?.removeInteractiveRect(this)
        }
        registeredState = state
        if (state != null && coordinates.isAttached) {
            val b = coordinates.boundsInWindow()
            state.putInteractiveRect(this, PixelRect(b.left, b.top, b.right, b.bottom))
        }
    }

    override fun onDetach() {
        registeredState?.removeInteractiveRect(this)
        registeredState = null
    }
}

/** Standard width of a single Windows/Linux caption button (`46.dp`). */
public val WindowChromeCaptionButtonWidth: Dp = 46.dp

/** Standard width of the full 3-button Windows/Linux caption cluster (`138.dp`). */
public val WindowChromeCaptionClusterWidth: Dp = WindowChromeCaptionButtonWidth * 3

private val TopResizeBorderDp = 5.dp
private val TopCornerWidthDp = 12.dp

internal fun captionClusterWidth(
    showMinimizeButton: Boolean,
    showMaximizeButton: Boolean,
): Dp {
    val count = 1 + (if (showMinimizeButton) 1 else 0) + (if (showMaximizeButton) 1 else 0)
    return WindowChromeCaptionButtonWidth * count
}

@Composable
private fun rememberWindowFocusedState(window: Window): Boolean {
    var focused by remember(window) { mutableStateOf(if (window.isDisplayable) window.isFocused else true) }
    DisposableEffect(window) {
        val listener = object : WindowFocusListener {
            override fun windowGainedFocus(e: WindowEvent) {
                focused = true
            }

            override fun windowLostFocus(e: WindowEvent) {
                focused = false
            }
        }
        window.addWindowFocusListener(listener)
        if (window.isDisplayable) {
            focused = window.isFocused
        }
        onDispose {
            window.removeWindowFocusListener(listener)
        }
    }
    return focused
}

/**
 * Reusable cross-platform Compose Desktop window frame.
 *
 * - **Windows:** native Win32 borderless frame with custom right-side caption buttons, full native
 *   Aero Snap, `Win+Arrow` snapping, edge resize, drop shadow, rounded corners, auto-hide taskbar
 *   clearance, and Win11 Snap Layouts (`HTMAXBUTTON`).
 * - **macOS:** OpenJDK `apple.awt.fullWindowContent` + `transparentTitleBar` with native left-side
 *   traffic lights and automatic [LocalWindowChromeState] / [LocalWindowChromeInsets] clearance.
 * - **Linux:** keeps native WM chrome by default ([LinuxChromeMode.Native]), or renders an opt-in
 *   undecorated Compose bar + resize handles when [linuxChromeMode] is [LinuxChromeMode.Custom].
 */
@Composable
public fun WindowScope.CustomWindowFrame(
    windowState: WindowState,
    onCloseRequest: () -> Unit,
    colors: WindowChromeColors = WindowChromeColors.dark(),
    labels: WindowChromeLabels = WindowChromeLabels(),
    titleBarHeight: Dp = 36.dp,
    macOsTitleBarHeight: Dp? = null,
    linuxChromeMode: LinuxChromeMode = LinuxChromeMode.Native,
    showMinimizeButton: Boolean = true,
    showMaximizeButton: Boolean = (window as? Frame)?.isResizable ?: (window as? Dialog)?.isResizable ?: true,
    hideTitleBarInFullscreen: Boolean = false,
    titleBarContent: @Composable RowScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    val os = remember { currentDesktopOs() }
    val isWindowFocused = rememberWindowFocusedState(window)
    when {
        os == DesktopOs.WINDOWS -> WindowsCustomWindowFrame(
            windowState = windowState,
            colors = colors,
            labels = labels,
            isWindowFocused = isWindowFocused,
            onCloseRequest = onCloseRequest,
            titleBarHeight = titleBarHeight,
            showMinimizeButton = showMinimizeButton,
            showMaximizeButton = showMaximizeButton,
            hideTitleBarInFullscreen = hideTitleBarInFullscreen,
            titleBarContent = titleBarContent,
            content = content,
        )
        os == DesktopOs.MACOS -> MacOsCustomWindowFrame(
            windowState = windowState,
            colors = colors,
            isWindowFocused = isWindowFocused,
            titleBarHeightOverride = macOsTitleBarHeight,
            hideTitleBarInFullscreen = hideTitleBarInFullscreen,
            titleBarContent = titleBarContent,
            content = content,
        )
        os == DesktopOs.LINUX && linuxChromeMode == LinuxChromeMode.Custom -> LinuxCustomWindowFrame(
            windowState = windowState,
            colors = colors,
            labels = labels,
            isWindowFocused = isWindowFocused,
            onCloseRequest = onCloseRequest,
            titleBarHeight = titleBarHeight,
            showMinimizeButton = showMinimizeButton,
            showMaximizeButton = showMaximizeButton,
            hideTitleBarInFullscreen = hideTitleBarInFullscreen,
            titleBarContent = titleBarContent,
            content = content,
        )
        else -> {
            DisposableEffect(window, colors.windowBackground) {
                applyAwtBackground(window, java.awt.Color(colors.windowBackground.toArgb()))
                onDispose {}
            }
            val isMaximized = windowState.placement == WindowPlacement.Maximized
            val isFullscreen = windowState.placement == WindowPlacement.Fullscreen
            val insets = remember { WindowChromeInsets() }
            val chromeState = remember(os, isWindowFocused, isMaximized, isFullscreen) {
                WindowChromeState(
                    platform = os,
                    isCustomChromeActive = false,
                    isWindowFocused = isWindowFocused,
                    isMaximized = isMaximized,
                    isFullscreen = isFullscreen,
                    insets = insets,
                )
            }
            CompositionLocalProvider(
                LocalWindowChromeState provides chromeState,
                LocalWindowChromeInsets provides insets,
            ) {
                content()
            }
        }
    }
}

@Composable
private fun WindowScope.WindowsCustomWindowFrame(
    windowState: WindowState,
    colors: WindowChromeColors,
    labels: WindowChromeLabels,
    isWindowFocused: Boolean,
    onCloseRequest: () -> Unit,
    titleBarHeight: Dp,
    showMinimizeButton: Boolean,
    showMaximizeButton: Boolean,
    hideTitleBarInFullscreen: Boolean,
    titleBarContent: @Composable RowScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val hitTestState = remember { TitleBarHitTestState() }
    var maximizeNcHovered by remember { mutableStateOf(false) }
    val isMaximized = windowState.placement == WindowPlacement.Maximized
    val isFullscreen = windowState.placement == WindowPlacement.Fullscreen
    val showTitleBar = !(isFullscreen && hideTitleBarInFullscreen)
    val effectiveShowMaximize = showMaximizeButton && !isFullscreen

    // Keep fullscreen flag synchronized immediately before SwingWindow UpdateEffect triggers WM_NCCALCSIZE.
    hitTestState.isFullscreen = isFullscreen
    if (!effectiveShowMaximize) {
        hitTestState.maximizeButtonRect = null
    }

    val currentAllowMaximize by rememberUpdatedState(effectiveShowMaximize)
    val toggleMaximize = remember(windowState) {
        {
            if (currentAllowMaximize && windowState.placement != WindowPlacement.Fullscreen) {
                windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                    WindowPlacement.Floating
                } else {
                    WindowPlacement.Maximized
                }
            }
        }
    }
    val currentToggleMaximize by rememberUpdatedState(toggleMaximize)

    LaunchedEffect(density, titleBarHeight, showTitleBar, isFullscreen, effectiveShowMaximize) {
        if (!effectiveShowMaximize) {
            maximizeNcHovered = false
        }
        with(density) {
            hitTestState.titleBarHeightPx = if (showTitleBar) titleBarHeight.toPx().roundToInt() else 0
            hitTestState.topResizeBorderPx = TopResizeBorderDp.toPx().roundToInt()
            hitTestState.topCornerWidthPx = TopCornerWidthDp.toPx().roundToInt()
        }
    }

    val appearance = remember(
        colors.captionBackground,
        colors.captionText,
        colors.windowBackground,
        colors.isDarkTheme,
    ) {
        WindowsFrameAppearance(
            captionColor = colors.captionBackground,
            textColor = colors.captionText,
            windowBackground = colors.windowBackground,
            isDarkTheme = colors.isDarkTheme,
        )
    }
    val handleRef = remember(window) { mutableStateOf<WindowsBorderlessFrameHandle?>(null) }
    var lastAppliedAppearance by remember(window) { mutableStateOf<WindowsFrameAppearance?>(null) }
    var lastAppliedFullscreen by remember(window) { mutableStateOf<Boolean?>(null) }

    DisposableEffect(window) {
        val initial = appearance
        val handle = WindowsBorderlessFrame.attach(
            window = window,
            hitTestState = hitTestState,
            initialAppearance = initial,
            onMaximizeHoverChanged = { maximizeNcHovered = it },
            onToggleMaximize = { currentToggleMaximize() },
        )
        lastAppliedAppearance = initial
        lastAppliedFullscreen = isFullscreen
        handleRef.value = handle
        onDispose {
            handleRef.value = null
            lastAppliedAppearance = null
            lastAppliedFullscreen = null
            maximizeNcHovered = false
            handle.close()
        }
    }

    LaunchedEffect(handleRef.value, appearance) {
        val handle = handleRef.value ?: return@LaunchedEffect
        if (lastAppliedAppearance != appearance) {
            handle.updateAppearance(appearance)
            lastAppliedAppearance = appearance
        }
    }

    LaunchedEffect(handleRef.value, isFullscreen) {
        val handle = handleRef.value ?: return@LaunchedEffect
        if (lastAppliedFullscreen != null && lastAppliedFullscreen != isFullscreen) {
            handle.notifyFrameChanged()
            lastAppliedFullscreen = isFullscreen
        }
    }

    val trailingWidth = remember(showMinimizeButton, effectiveShowMaximize, showTitleBar) {
        if (showTitleBar) captionClusterWidth(showMinimizeButton, effectiveShowMaximize) else 0.dp
    }
    val insets = remember(trailingWidth) { WindowChromeInsets(trailingCaptionWidth = trailingWidth) }
    val chromeState = remember(isWindowFocused, isMaximized, isFullscreen, insets) {
        WindowChromeState(
            platform = DesktopOs.WINDOWS,
            isCustomChromeActive = true,
            isWindowFocused = isWindowFocused,
            isMaximized = isMaximized,
            isFullscreen = isFullscreen,
            insets = insets,
        )
    }

    CompositionLocalProvider(
        LocalTitleBarHitTest provides hitTestState,
        LocalWindowChromeState provides chromeState,
        LocalWindowChromeInsets provides insets,
    ) {
        Column(Modifier.fillMaxSize()) {
            if (showTitleBar) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(titleBarHeight)
                        .background(colors.captionBackground),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                        content = titleBarContent,
                    )
                    CaptionButtonCluster(
                        colors = colors,
                        labels = labels,
                        isWindowFocused = isWindowFocused,
                        isMaximized = isMaximized,
                        showMinimizeButton = showMinimizeButton,
                        showMaximizeButton = effectiveShowMaximize,
                        maximizeExternalHovered = maximizeNcHovered,
                        onMinimize = { windowState.isMinimized = true },
                        onToggleMaximize = toggleMaximize,
                        onClose = onCloseRequest,
                        minimizeModifier = Modifier.titleBarInteractive(),
                        maximizeModifier = Modifier.onGloballyPositioned { coords ->
                            val b = coords.boundsInWindow()
                            hitTestState.maximizeButtonRect = PixelRect(b.left, b.top, b.right, b.bottom)
                        },
                        closeModifier = Modifier.titleBarInteractive(),
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun WindowScope.MacOsCustomWindowFrame(
    windowState: WindowState,
    colors: WindowChromeColors,
    isWindowFocused: Boolean,
    titleBarHeightOverride: Dp?,
    hideTitleBarInFullscreen: Boolean,
    titleBarContent: @Composable RowScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    DisposableEffect(window, colors.windowBackground) {
        applyMacOsFullWindowChrome(window = window, windowBackground = colors.windowBackground)
        onDispose {}
    }

    val metrics = remember { macOsTitleBarMetrics() }
    val resolvedHeight = titleBarHeightOverride ?: metrics.height
    val isMaximized = windowState.placement == WindowPlacement.Maximized
    val isFullscreen = windowState.placement == WindowPlacement.Fullscreen
    val showTitleBar = !(isFullscreen && hideTitleBarInFullscreen)
    val leadingInset = macOsLeadingInset(windowState.placement, metrics)
    val insets = remember(leadingInset) { WindowChromeInsets(leadingTitleBarInset = leadingInset) }
    val chromeState = remember(isWindowFocused, isMaximized, isFullscreen, insets) {
        WindowChromeState(
            platform = DesktopOs.MACOS,
            isCustomChromeActive = true,
            isWindowFocused = isWindowFocused,
            isMaximized = isMaximized,
            isFullscreen = isFullscreen,
            insets = insets,
        )
    }

    val currentTitleBarContent by rememberUpdatedState(titleBarContent)
    // Preserve titleBarContent state and focus across fullscreen transitions.
    val movableTitleBar = remember {
        movableContentOf<Dp, Color> { barHeight, barBg ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .background(barBg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                currentTitleBarContent()
            }
        }
    }

    CompositionLocalProvider(
        LocalWindowChromeState provides chromeState,
        LocalWindowChromeInsets provides insets,
    ) {
        Column(Modifier.fillMaxSize()) {
            if (showTitleBar) {
                if (isFullscreen) {
                    movableTitleBar(resolvedHeight, colors.captionBackground)
                } else {
                    WindowDraggableArea(Modifier.fillMaxWidth()) {
                        movableTitleBar(resolvedHeight, colors.captionBackground)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun WindowScope.LinuxCustomWindowFrame(
    windowState: WindowState,
    colors: WindowChromeColors,
    labels: WindowChromeLabels,
    isWindowFocused: Boolean,
    onCloseRequest: () -> Unit,
    titleBarHeight: Dp,
    showMinimizeButton: Boolean,
    showMaximizeButton: Boolean,
    hideTitleBarInFullscreen: Boolean,
    titleBarContent: @Composable RowScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    DisposableEffect(window) {
        // Disable Compose's built-in 8.dp undecorated resizer overlay so it does not intercept caption buttons.
        val composeWindow = window as? ComposeWindow
        val previousThickness = composeWindow?.undecoratedResizerThickness
        if (composeWindow != null) {
            composeWindow.undecoratedResizerThickness = 0.dp
        }
        onDispose {
            if (composeWindow != null && previousThickness != null) {
                composeWindow.undecoratedResizerThickness = previousThickness
            }
        }
    }

    DisposableEffect(window, colors.windowBackground) {
        applyAwtBackground(window, java.awt.Color(colors.windowBackground.toArgb()))
        onDispose {}
    }

    val isMaximized = windowState.placement == WindowPlacement.Maximized
    val isFullscreen = windowState.placement == WindowPlacement.Fullscreen
    val isEdgeToEdge = isMaximized || isFullscreen
    val showTitleBar = !(isFullscreen && hideTitleBarInFullscreen)
    val effectiveShowMaximize = showMaximizeButton && !isFullscreen

    val lastFloatingSize = remember {
        val w = if (windowState.size.width.isSpecified) windowState.size.width.value.roundToInt() else 800
        val h = if (windowState.size.height.isSpecified) windowState.size.height.value.roundToInt() else 600
        Dimension(w.coerceAtLeast(400), h.coerceAtLeast(300))
    }

    LaunchedEffect(windowState.placement, windowState.size) {
        if (windowState.placement == WindowPlacement.Floating && windowState.size.isSpecified) {
            val w = windowState.size.width.value.roundToInt()
            val h = windowState.size.height.value.roundToInt()
            if (w > 0 && h > 0) lastFloatingSize.setSize(w, h)
        }
    }

    val currentAllowMaximize by rememberUpdatedState(effectiveShowMaximize)
    val toggleMaximize = remember(window, windowState) {
        {
            if (currentAllowMaximize && windowState.placement != WindowPlacement.Fullscreen) {
                val currentlyMaximized = windowState.placement == WindowPlacement.Maximized
                if (!currentlyMaximized && window.width > 0 && window.height > 0) {
                    lastFloatingSize.setSize(window.width, window.height)
                }
                windowState.placement = if (currentlyMaximized) {
                    WindowPlacement.Floating
                } else {
                    WindowPlacement.Maximized
                }
            }
        }
    }

    val trailingWidth = remember(showMinimizeButton, effectiveShowMaximize, showTitleBar) {
        if (showTitleBar) captionClusterWidth(showMinimizeButton, effectiveShowMaximize) else 0.dp
    }
    val insets = remember(trailingWidth) { WindowChromeInsets(trailingCaptionWidth = trailingWidth) }
    val chromeState = remember(isWindowFocused, isMaximized, isFullscreen, insets) {
        WindowChromeState(
            platform = DesktopOs.LINUX,
            isCustomChromeActive = true,
            isWindowFocused = isWindowFocused,
            isMaximized = isMaximized,
            isFullscreen = isFullscreen,
            insets = insets,
        )
    }

    CompositionLocalProvider(
        LocalWindowChromeState provides chromeState,
        LocalWindowChromeInsets provides insets,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (isEdgeToEdge) Modifier else Modifier.border(1.dp, colors.windowBorder)),
        ) {
            Column(Modifier.fillMaxSize()) {
                if (showTitleBar) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(titleBarHeight)
                            .background(colors.captionBackground),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(
                                    if (isFullscreen) {
                                        Modifier
                                    } else {
                                        Modifier.customTitleBarGestures(
                                            window = window,
                                            windowState = windowState,
                                            lastFloatingSize = lastFloatingSize,
                                            allowDoubleClickMaximize = effectiveShowMaximize,
                                            onDoubleClick = toggleMaximize,
                                        )
                                    },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            content = titleBarContent,
                        )
                        CaptionButtonCluster(
                            colors = colors,
                            labels = labels,
                            isWindowFocused = isWindowFocused,
                            isMaximized = isMaximized,
                            showMinimizeButton = showMinimizeButton,
                            showMaximizeButton = effectiveShowMaximize,
                            maximizeExternalHovered = false,
                            onMinimize = { windowState.isMinimized = true },
                            onToggleMaximize = toggleMaximize,
                            onClose = onCloseRequest,
                        )
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    content()
                }
            }
            val isWindowResizable = (window as? Frame)?.isResizable ?: (window as? Dialog)?.isResizable ?: true
            if (!isEdgeToEdge && isWindowResizable) {
                UndecoratedResizeHandles(
                    window = window,
                    titleBarHeight = if (showTitleBar) titleBarHeight else 0.dp,
                    trailingCaptionWidth = trailingWidth,
                )
            }
        }
    }
}

@Composable
private fun CaptionButtonCluster(
    colors: WindowChromeColors,
    labels: WindowChromeLabels,
    isWindowFocused: Boolean,
    isMaximized: Boolean,
    showMinimizeButton: Boolean,
    showMaximizeButton: Boolean,
    maximizeExternalHovered: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
    minimizeModifier: Modifier = Modifier,
    maximizeModifier: Modifier = Modifier,
    closeModifier: Modifier = Modifier,
) {
    if (showMinimizeButton) {
        CaptionButton(
            colors = colors,
            contentDescription = labels.minimize,
            isWindowFocused = isWindowFocused,
            modifier = minimizeModifier,
            onClick = onMinimize,
        ) { ink ->
            val y = size.height / 2f
            drawLine(ink, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.25.dp.toPx(), cap = StrokeCap.Round)
        }
    }
    if (showMaximizeButton) {
        CaptionButton(
            colors = colors,
            contentDescription = if (isMaximized) labels.restore else labels.maximize,
            isWindowFocused = isWindowFocused,
            externalHovered = maximizeExternalHovered,
            modifier = maximizeModifier,
            onClick = onToggleMaximize,
        ) { ink ->
            val stroke = Stroke(width = 1.25.dp.toPx(), join = StrokeJoin.Round)
            if (isMaximized) {
                val inset = 2.dp.toPx()
                val boxSize = size.width - inset
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(0f, inset),
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(1.dp.toPx()),
                    style = stroke,
                )
                val backPath = Path().apply {
                    moveTo(inset, inset)
                    lineTo(inset, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, boxSize)
                    lineTo(boxSize, boxSize)
                }
                drawPath(backPath, color = ink, style = stroke)
            } else {
                drawRoundRect(
                    color = ink,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(1.dp.toPx()),
                    style = stroke,
                )
            }
        }
    }
    CaptionButton(
        colors = colors,
        contentDescription = labels.close,
        isWindowFocused = isWindowFocused,
        destructive = true,
        modifier = closeModifier,
        onClick = onClose,
    ) { ink ->
        val strokeWidth = 1.25.dp.toPx()
        drawLine(ink, Offset.Zero, Offset(size.width, size.height), strokeWidth, StrokeCap.Round)
        drawLine(ink, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth, StrokeCap.Round)
    }
}

@Composable
private fun CaptionButton(
    colors: WindowChromeColors,
    contentDescription: String,
    isWindowFocused: Boolean,
    destructive: Boolean = false,
    externalHovered: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    drawGlyph: DrawScope.(Color) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pointerHovered by interactionSource.collectIsHoveredAsState()
    val hovered = pointerHovered || externalHovered

    val targetBg = when {
        hovered && destructive -> colors.closeHoverBackground
        hovered -> colors.buttonHoverBackground
        else -> Color.Transparent
    }
    val targetInk = when {
        hovered && destructive -> colors.closeHoverInk
        hovered -> colors.buttonHoverInk
        !isWindowFocused -> colors.unfocusedButtonInk
        else -> colors.buttonInk
    }
    val bg by animateColorAsState(targetBg, tween(120))
    val ink by animateColorAsState(targetInk, tween(120))

    Box(
        modifier
            .width(WindowChromeCaptionButtonWidth)
            .fillMaxHeight()
            .background(bg)
            .hoverable(interactionSource)
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(10.dp)) {
            drawGlyph(ink)
        }
    }
}
