package hr.kotwave.windowchrome.sample

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import hr.kotwave.windowchrome.CustomWindowFrame
import hr.kotwave.windowchrome.DesktopOs
import hr.kotwave.windowchrome.LinuxChromeMode
import hr.kotwave.windowchrome.LocalWindowChromeState
import hr.kotwave.windowchrome.MacOsAppearance
import hr.kotwave.windowchrome.WindowChromeColors
import hr.kotwave.windowchrome.configureDesktopWindowChrome
import hr.kotwave.windowchrome.shouldUseUndecoratedWindow
import hr.kotwave.windowchrome.titleBarInteractive
import java.awt.Dimension

private val SidebarWidth = 224.dp

@Immutable
private data class SamplePalette(
    val isDark: Boolean,
    val canvas: Color,
    val sidebar: Color,
    val surface: Color,
    val surfaceHover: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSurface: Color,
    val positive: Color,
    val inactive: Color,
)

private val DarkPalette = SamplePalette(
    isDark = true,
    canvas = Color(0xFF141517),
    sidebar = Color(0xFF1B1D20),
    surface = Color(0xFF1F2227),
    surfaceHover = Color(0xFF292D34),
    border = Color(0xFF2B2F36),
    textPrimary = Color(0xFFECEEF2),
    textSecondary = Color(0xFFB5BBC6),
    textMuted = Color(0xFF7D8594),
    accent = Color(0xFFD97736),
    accentSurface = Color(0x26D97736),
    positive = Color(0xFF3B9A6E),
    inactive = Color(0xFF6B7280),
)

private val LightPalette = SamplePalette(
    isDark = false,
    canvas = Color(0xFFF6F5F2),
    sidebar = Color(0xFFECEAE4),
    surface = Color(0xFFFFFFFF),
    surfaceHover = Color(0xFFE5E2DA),
    border = Color(0xFFD8D4CB),
    textPrimary = Color(0xFF181A1F),
    textSecondary = Color(0xFF454B57),
    textMuted = Color(0xFF6E7480),
    accent = Color(0xFFB85A1B),
    accentSurface = Color(0x1FB85A1B),
    positive = Color(0xFF287D56),
    inactive = Color(0xFF8C929E),
)

private enum class SampleSection(val label: String) {
    Inspector("Chrome inspector"),
    ResizeCheck("Resize calibration"),
}

fun main() {
    configureDesktopWindowChrome(macOsAppearance = MacOsAppearance.System)

    val linuxChromeMode = if (System.getProperty("sample.linuxCustomChrome") == "true") {
        LinuxChromeMode.Custom
    } else {
        LinuxChromeMode.Native
    }

    application {
        val windowState = rememberWindowState(
            placement = WindowPlacement.Floating,
            position = WindowPosition.Aligned(Alignment.Center),
            size = DpSize(1040.dp, 680.dp),
        )
        var isDark by remember { mutableStateOf(true) }
        var showMinimize by remember { mutableStateOf(true) }
        var showMaximize by remember { mutableStateOf(true) }
        var hideBarInFullscreen by remember { mutableStateOf(false) }
        var activeSection by remember { mutableStateOf(SampleSection.Inspector) }
        var titleBarQuery by remember { mutableStateOf("") }

        val palette = if (isDark) DarkPalette else LightPalette
        val chromeColors = remember(palette) {
            if (palette.isDark) {
                WindowChromeColors.dark(
                    captionBackground = palette.canvas,
                    captionText = palette.textPrimary,
                    buttonInk = palette.textSecondary,
                    buttonHoverBackground = palette.surfaceHover,
                    buttonHoverInk = palette.textPrimary,
                    windowBackground = palette.canvas,
                    windowBorder = palette.border,
                )
            } else {
                WindowChromeColors.light(
                    captionBackground = palette.canvas,
                    captionText = palette.textPrimary,
                    buttonInk = palette.textSecondary,
                    buttonHoverBackground = palette.surfaceHover,
                    buttonHoverInk = palette.textPrimary,
                    windowBackground = palette.canvas,
                    windowBorder = palette.border,
                )
            }
        }

        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "Compose Window Chrome",
            undecorated = shouldUseUndecoratedWindow(linuxChromeMode),
        ) {
            LaunchedEffect(window) {
                window.minimumSize = Dimension(720, 480)
            }

            CustomWindowFrame(
                windowState = windowState,
                onCloseRequest = ::exitApplication,
                colors = chromeColors,
                linuxChromeMode = linuxChromeMode,
                showMinimizeButton = showMinimize,
                showMaximizeButton = showMaximize,
                hideTitleBarInFullscreen = hideBarInFullscreen,
                titleBarContent = {
                    SampleTitleBar(
                        palette = palette,
                        query = titleBarQuery,
                        onQueryChange = { titleBarQuery = it },
                        onToggleTheme = { isDark = !isDark },
                    )
                },
            ) {
                SampleBody(
                    palette = palette,
                    windowState = windowState,
                    activeSection = activeSection,
                    onSelectSection = { activeSection = it },
                    titleBarQuery = titleBarQuery,
                    isDark = isDark,
                    onToggleTheme = { isDark = !isDark },
                    showMinimize = showMinimize,
                    onToggleMinimize = { showMinimize = !showMinimize },
                    showMaximize = showMaximize,
                    onToggleMaximize = { showMaximize = !showMaximize },
                    hideBarInFullscreen = hideBarInFullscreen,
                    onToggleHideBarInFullscreen = { hideBarInFullscreen = !hideBarInFullscreen },
                )
            }
        }
    }
}

@Composable
private fun RowScope.SampleTitleBar(
    palette: SamplePalette,
    query: String,
    onQueryChange: (String) -> Unit,
    onToggleTheme: () -> Unit,
) {
    val chrome = LocalWindowChromeState.current
    val leadingPad = if (chrome.insets.leadingTitleBarInset > 0.dp) {
        chrome.insets.leadingTitleBarInset
    } else {
        16.dp
    }
    val titleColor = if (chrome.isWindowFocused) palette.textPrimary else palette.textMuted

    // Left sidebar seam matching the navigation rail below.
    Row(
        Modifier
            .width(SidebarWidth)
            .fillMaxHeight()
            .background(palette.sidebar)
            .drawBehind {
                drawLine(
                    color = palette.border,
                    start = Offset(size.width, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1f,
                )
            }
            .padding(start = leadingPad, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (chrome.isWindowFocused) palette.positive else palette.inactive),
        )
        BasicText(
            text = "Window Chrome",
            style = TextStyle(
                color = titleColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }

    // Main title bar region: interactive search field + theme toggle surrounded by native drag area.
    Row(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .background(palette.canvas)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .titleBarInteractive()
                .width(220.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                BasicText(
                    text = "Filter diagnostics",
                    style = TextStyle(color = palette.textMuted, fontSize = 11.sp),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.textPrimary, fontSize = 11.sp),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.weight(1f))

        TitleBarActionChip(
            label = if (palette.isDark) "Light" else "Dark",
            palette = palette,
            onClick = onToggleTheme,
        )
    }
}

@Composable
private fun TitleBarActionChip(
    label: String,
    palette: SamplePalette,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Box(
        Modifier
            .titleBarInteractive()
            .height(24.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (hovered) palette.surfaceHover else palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(4.dp))
            .hoverable(interactionSource)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun SampleBody(
    palette: SamplePalette,
    windowState: androidx.compose.ui.window.WindowState,
    activeSection: SampleSection,
    onSelectSection: (SampleSection) -> Unit,
    titleBarQuery: String,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    showMinimize: Boolean,
    onToggleMinimize: () -> Unit,
    showMaximize: Boolean,
    onToggleMaximize: () -> Unit,
    hideBarInFullscreen: Boolean,
    onToggleHideBarInFullscreen: () -> Unit,
) {
    val chrome = LocalWindowChromeState.current
    val renderApi = remember { System.getProperty("skiko.renderApi") ?: "Platform default" }

    Row(Modifier.fillMaxSize().background(palette.canvas)) {
        // Left sidebar continuing the title bar seam seamlessly.
        Column(
            Modifier
                .width(SidebarWidth)
                .fillMaxHeight()
                .background(palette.sidebar)
                .drawBehind {
                    drawLine(
                        color = palette.border,
                        start = Offset(size.width, 0f),
                        end = Offset(size.width, size.height),
                        strokeWidth = 1f,
                    )
                }
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (section in SampleSection.entries) {
                val selected = section == activeSection
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) palette.accentSurface else Color.Transparent)
                        .clickable { onSelectSection(section) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicText(
                        text = section.label,
                        style = TextStyle(
                            color = if (selected) palette.accent else palette.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        ),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(
                    text = "Quick verification",
                    style = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                BasicText(
                    text = "Hover Maximize on Windows 11 for Snap Layouts, press Win+Left/Right to snap, or drag any edge to inspect resize stability.",
                    style = TextStyle(
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    ),
                )
            }
        }

        // Main content pane.
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            when (activeSection) {
                SampleSection.Inspector -> {
                    InspectorSection(
                        palette = palette,
                        chrome = chrome,
                        renderApi = renderApi,
                        query = titleBarQuery,
                        windowState = windowState,
                        isDark = isDark,
                        onToggleTheme = onToggleTheme,
                        showMinimize = showMinimize,
                        onToggleMinimize = onToggleMinimize,
                        showMaximize = showMaximize,
                        onToggleMaximize = onToggleMaximize,
                        hideBarInFullscreen = hideBarInFullscreen,
                        onToggleHideBarInFullscreen = onToggleHideBarInFullscreen,
                    )
                }
                SampleSection.ResizeCheck -> {
                    ResizeCalibrationSection(palette = palette)
                }
            }
        }
    }
}

@Composable
private fun InspectorSection(
    palette: SamplePalette,
    chrome: hr.kotwave.windowchrome.WindowChromeState,
    renderApi: String,
    query: String,
    windowState: androidx.compose.ui.window.WindowState,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    showMinimize: Boolean,
    onToggleMinimize: () -> Unit,
    showMaximize: Boolean,
    onToggleMaximize: () -> Unit,
    hideBarInFullscreen: Boolean,
    onToggleHideBarInFullscreen: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(
            text = "Window chrome state",
            style = TextStyle(
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
        BasicText(
            text = "Live telemetry from LocalWindowChromeState and runtime frame controls.",
            style = TextStyle(color = palette.textMuted, fontSize = 13.sp),
        )
    }

    val rows = listOf(
        "Platform" to when (chrome.platform) {
            DesktopOs.WINDOWS -> "Windows"
            DesktopOs.MACOS -> "macOS"
            DesktopOs.LINUX -> "Linux"
            DesktopOs.OTHER -> "Other"
        },
        "Custom chrome" to if (chrome.isCustomChromeActive) "Active" else "Native OS",
        "Window focus" to if (chrome.isWindowFocused) "Focused" else "Unfocused",
        "Placement" to when {
            chrome.isFullscreen -> "Fullscreen"
            chrome.isMaximized -> "Maximized"
            else -> "Floating"
        },
        "Leading inset" to "${chrome.insets.leadingTitleBarInset.value.toInt()} dp",
        "Trailing caption width" to "${chrome.insets.trailingCaptionWidth.value.toInt()} dp",
        "Skiko render API" to renderApi,
    ).filter { (label, value) ->
        query.isBlank() ||
            label.contains(query, ignoreCase = true) ||
            value.contains(query, ignoreCase = true)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp)),
    ) {
        rows.forEachIndexed { index, (label, value) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = label,
                    style = TextStyle(color = palette.textSecondary, fontSize = 13.sp),
                )
                BasicText(
                    text = value,
                    style = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
            if (index < rows.lastIndex) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
            text = "Runtime controls",
            style = TextStyle(
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToggleButton(
                label = if (isDark) "Theme: Dark" else "Theme: Light",
                active = true,
                palette = palette,
                onClick = onToggleTheme,
            )
            ToggleButton(
                label = "Minimize button",
                active = showMinimize,
                palette = palette,
                onClick = onToggleMinimize,
            )
            ToggleButton(
                label = "Maximize button",
                active = showMaximize,
                palette = palette,
                onClick = onToggleMaximize,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToggleButton(
                label = "Hide bar in fullscreen",
                active = hideBarInFullscreen,
                palette = palette,
                onClick = onToggleHideBarInFullscreen,
            )
            ToggleButton(
                label = if (windowState.placement == WindowPlacement.Fullscreen) "Exit fullscreen" else "Enter fullscreen",
                active = windowState.placement == WindowPlacement.Fullscreen,
                palette = palette,
                onClick = {
                    windowState.placement = if (windowState.placement == WindowPlacement.Fullscreen) {
                        WindowPlacement.Floating
                    } else {
                        WindowPlacement.Fullscreen
                    }
                },
            )
        }
    }
}

@Composable
private fun ColumnScope.ResizeCalibrationSection(palette: SamplePalette) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(
            text = "Resize calibration ruler",
            style = TextStyle(
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
        BasicText(
            text = "Drag the right window border steadily. Fixed-spacing vertical ticks and the sidebar seam stay stationary with 0px stretch.",
            style = TextStyle(color = palette.textMuted, fontSize = 13.sp),
        )
    }

    Box(
        Modifier
            .fillMaxWidth()
            .weight(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp)),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stepPx = 40.dp.toPx()
            var x = stepPx
            var index = 1
            while (x < size.width) {
                val isMajor = index % 4 == 0
                drawLine(
                    color = if (isMajor) palette.accent.copy(alpha = 0.65f) else palette.border,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = if (isMajor) 1.5f else 1f,
                )
                x += stepPx
                index++
            }
        }
    }
}

@Composable
private fun ToggleButton(
    label: String,
    active: Boolean,
    palette: SamplePalette,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val bg = when {
        active -> palette.accentSurface
        hovered -> palette.surfaceHover
        else -> palette.surface
    }
    val borderColor = if (active) palette.accent.copy(alpha = 0.6f) else palette.border
    val textColor = if (active) palette.accent else palette.textSecondary

    Box(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
            .hoverable(interactionSource)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = textColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}
