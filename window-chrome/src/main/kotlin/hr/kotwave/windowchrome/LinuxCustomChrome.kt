package hr.kotwave.windowchrome

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Frame
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window
import kotlin.math.abs
import kotlin.math.roundToInt

private val ResizeEdgeThickness = 5.dp
private val ResizeCornerSize = 10.dp
private const val DefaultDoubleClickIntervalMs = 500L
private const val DoubleClickMaxTravelPx = 8
private const val TitleBarDragSlopPx = 5

internal enum class ResizeEdge(val awtCursor: Int) {
    LEFT(Cursor.W_RESIZE_CURSOR),
    RIGHT(Cursor.E_RESIZE_CURSOR),
    TOP(Cursor.N_RESIZE_CURSOR),
    BOTTOM(Cursor.S_RESIZE_CURSOR),
    TOP_LEFT(Cursor.NW_RESIZE_CURSOR),
    BOTTOM_LEFT(Cursor.SW_RESIZE_CURSOR),
    BOTTOM_RIGHT(Cursor.SE_RESIZE_CURSOR),
}

/** Computes new screen bounds for an edge/corner drag while enforcing minimum window dimensions. */
internal fun computeResizedBounds(
    start: Rectangle,
    dx: Int,
    dy: Int,
    edge: ResizeEdge,
    minWidth: Int,
    minHeight: Int,
): Rectangle {
    var x = start.x
    var y = start.y
    var width = start.width
    var height = start.height

    when (edge) {
        ResizeEdge.LEFT, ResizeEdge.TOP_LEFT, ResizeEdge.BOTTOM_LEFT -> {
            val clampedDx = dx.coerceAtMost(start.width - minWidth)
            x = start.x + clampedDx
            width = start.width - clampedDx
        }
        ResizeEdge.RIGHT, ResizeEdge.BOTTOM_RIGHT -> {
            width = (start.width + dx).coerceAtLeast(minWidth)
        }
        ResizeEdge.TOP, ResizeEdge.BOTTOM -> Unit
    }

    when (edge) {
        ResizeEdge.TOP, ResizeEdge.TOP_LEFT -> {
            val clampedDy = dy.coerceAtMost(start.height - minHeight)
            y = start.y + clampedDy
            height = start.height - clampedDy
        }
        ResizeEdge.BOTTOM, ResizeEdge.BOTTOM_LEFT, ResizeEdge.BOTTOM_RIGHT -> {
            height = (start.height + dy).coerceAtLeast(minHeight)
        }
        ResizeEdge.LEFT, ResizeEdge.RIGHT -> Unit
    }

    return Rectangle(x, y, width, height)
}

/** Computes restored floating bounds anchored proportionally under the pointer when dragging out of maximized state. */
internal fun computeRestoreDragBounds(
    maximizedBounds: Rectangle,
    restoredSize: Dimension,
    pressScreenPoint: Point,
    currentScreenPoint: Point,
): Rectangle {
    val ratio = if (maximizedBounds.width > 0) {
        ((pressScreenPoint.x - maximizedBounds.x).toFloat() / maximizedBounds.width).coerceIn(0.1f, 0.9f)
    } else {
        0.5f
    }
    val localPressY = (pressScreenPoint.y - maximizedBounds.y).coerceIn(0, restoredSize.height.coerceAtLeast(1))
    val x = (currentScreenPoint.x - restoredSize.width * ratio).roundToInt()
    val y = currentScreenPoint.y - localPressY
    return Rectangle(x, y, restoredSize.width, restoredSize.height)
}

private fun systemDoubleClickIntervalMs(): Long =
    (Toolkit.getDefaultToolkit().getDesktopProperty("awt.multiClickInterval") as? Int)?.toLong()
        ?.takeIf { it > 0L }
        ?: DefaultDoubleClickIntervalMs

/** Unified drag-to-move (including drag-out of maximized) and double-click maximize/restore gesture handler. */
@Composable
internal fun Modifier.customTitleBarGestures(
    window: Window,
    windowState: WindowState,
    lastFloatingSize: Dimension,
    allowDoubleClickMaximize: Boolean,
    onDoubleClick: () -> Unit,
): Modifier {
    val currentOnDoubleClick by rememberUpdatedState(onDoubleClick)
    val currentAllowDoubleClick by rememberUpdatedState(allowDoubleClickMaximize)
    return pointerInput(window, windowState) {
        val doubleClickWindowMs = systemDoubleClickIntervalMs()
        var lastTapMs = 0L
        var lastTapScreenPos: Point? = null

        awaitPointerEventScope {
            while (true) {
                val pressEvent = awaitPointerEvent(PointerEventPass.Main)
                if (pressEvent.type != PointerEventType.Press || !pressEvent.buttons.isPrimaryPressed) {
                    continue
                }
                if (pressEvent.changes.any { it.isConsumed }) continue
                val pressScreen = MouseInfo.getPointerInfo()?.location ?: continue
                val now = System.currentTimeMillis()
                val prevTap = lastTapScreenPos
                val isDoubleClick = currentAllowDoubleClick &&
                    prevTap != null &&
                    (now - lastTapMs) <= doubleClickWindowMs &&
                    abs(pressScreen.x - prevTap.x) <= DoubleClickMaxTravelPx &&
                    abs(pressScreen.y - prevTap.y) <= DoubleClickMaxTravelPx

                if (isDoubleClick) {
                    lastTapMs = 0L
                    lastTapScreenPos = null
                    pressEvent.changes.forEach { it.consume() }
                    currentOnDoubleClick()
                    while (true) {
                        val next = awaitPointerEvent(PointerEventPass.Main)
                        next.changes.forEach { it.consume() }
                        if (!next.buttons.isPrimaryPressed || next.type == PointerEventType.Release) break
                    }
                    continue
                }

                var dragging = false
                var dragAnchorScreen = pressScreen
                var dragStartWindowOrigin = Point(window.x, window.y)
                val startedMaximized = windowState.placement == WindowPlacement.Maximized
                val maximizedSnapshot = Rectangle(window.bounds)

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (!event.buttons.isPrimaryPressed || event.type == PointerEventType.Release) {
                        if (!dragging && event.changes.none { it.isConsumed }) {
                            lastTapMs = now
                            lastTapScreenPos = pressScreen
                        }
                        break
                    }
                    if (event.type == PointerEventType.Move) {
                        val currentScreen = MouseInfo.getPointerInfo()?.location ?: continue
                        val dx = currentScreen.x - pressScreen.x
                        val dy = currentScreen.y - pressScreen.y
                        if (!dragging && (abs(dx) >= TitleBarDragSlopPx || abs(dy) >= TitleBarDragSlopPx)) {
                            dragging = true
                            lastTapMs = 0L
                            lastTapScreenPos = null
                            if (startedMaximized) {
                                val restoredBounds = computeRestoreDragBounds(
                                    maximizedBounds = maximizedSnapshot,
                                    restoredSize = lastFloatingSize,
                                    pressScreenPoint = pressScreen,
                                    currentScreenPoint = currentScreen,
                                )
                                (window as? Frame)?.extendedState = Frame.NORMAL
                                windowState.placement = WindowPlacement.Floating
                                windowState.position = WindowPosition(restoredBounds.x.dp, restoredBounds.y.dp)
                                windowState.size = DpSize(restoredBounds.width.dp, restoredBounds.height.dp)
                                window.bounds = restoredBounds
                                dragAnchorScreen = currentScreen
                                dragStartWindowOrigin = Point(restoredBounds.x, restoredBounds.y)
                            } else {
                                dragAnchorScreen = pressScreen
                                dragStartWindowOrigin = Point(window.x, window.y)
                            }
                        }
                        if (dragging) {
                            event.changes.forEach { it.consume() }
                            window.setLocation(
                                dragStartWindowOrigin.x + (currentScreen.x - dragAnchorScreen.x),
                                dragStartWindowOrigin.y + (currentScreen.y - dragAnchorScreen.y),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Edge and corner resize strips for opt-in undecorated Linux windows. */
@Composable
internal fun BoxScope.UndecoratedResizeHandles(
    window: Window,
    titleBarHeight: Dp,
    trailingCaptionWidth: Dp,
) {
    ResizeHandle(
        window = window,
        edge = ResizeEdge.TOP,
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .padding(start = ResizeCornerSize, end = trailingCaptionWidth)
            .height(ResizeEdgeThickness),
    )
    ResizeHandle(
        window = window,
        edge = ResizeEdge.BOTTOM,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = ResizeCornerSize)
            .height(ResizeEdgeThickness),
    )
    ResizeHandle(
        window = window,
        edge = ResizeEdge.LEFT,
        modifier = Modifier
            .align(Alignment.CenterStart)
            .fillMaxHeight()
            .padding(vertical = ResizeCornerSize)
            .width(ResizeEdgeThickness),
    )
    ResizeHandle(
        window = window,
        edge = ResizeEdge.RIGHT,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(top = titleBarHeight, bottom = ResizeCornerSize)
            .width(ResizeEdgeThickness),
    )
    ResizeHandle(
        window = window,
        edge = ResizeEdge.TOP_LEFT,
        modifier = Modifier.align(Alignment.TopStart).size(ResizeCornerSize),
    )
    ResizeHandle(
        window = window,
        edge = ResizeEdge.BOTTOM_LEFT,
        modifier = Modifier.align(Alignment.BottomStart).size(ResizeCornerSize),
    )
    ResizeHandle(
        window = window,
        edge = ResizeEdge.BOTTOM_RIGHT,
        modifier = Modifier.align(Alignment.BottomEnd).size(ResizeCornerSize),
    )
}

@Composable
private fun ResizeHandle(
    window: Window,
    edge: ResizeEdge,
    modifier: Modifier,
) {
    val cursor = remember(edge) { PointerIcon(Cursor(edge.awtCursor)) }
    Box(
        modifier
            .pointerHoverIcon(cursor)
            .pointerInput(window, edge) {
                var startBounds: Rectangle? = null
                var startPointer: Point? = null
                detectDragGestures(
                    onDragStart = {
                        startBounds = Rectangle(window.bounds)
                        startPointer = MouseInfo.getPointerInfo()?.location
                    },
                    onDragEnd = {
                        startBounds = null
                        startPointer = null
                    },
                    onDragCancel = {
                        startBounds = null
                        startPointer = null
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val initialBounds = startBounds ?: return@detectDragGestures
                        val initialPointer = startPointer ?: return@detectDragGestures
                        val currentPointer = MouseInfo.getPointerInfo()?.location ?: return@detectDragGestures
                        val minSize = window.minimumSize
                        val updated = computeResizedBounds(
                            start = initialBounds,
                            dx = currentPointer.x - initialPointer.x,
                            dy = currentPointer.y - initialPointer.y,
                            edge = edge,
                            minWidth = minSize.width.coerceAtLeast(200),
                            minHeight = minSize.height.coerceAtLeast(150),
                        )
                        window.bounds = updated
                    },
                )
            },
    )
}
