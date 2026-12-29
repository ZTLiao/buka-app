package com.buka.reborn.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 主题色板：浅色沿用 iBuka 原版朱橙红 + 浅灰底；
 * 深色使用深灰蓝底 + 提亮品牌色，保证夜间对比度。
 */
data class BukaPalette(
    val bg: Color,
    val card: Color,
    val cardAlt: Color,
    val imgBg: Color,
    val listTitle: Color,
    val text: Color,
    val textLight: Color,
    val topTabText: Color,
    val emphasize: Color,
    val emphasizeDeep: Color,
    val emphasizeSoft: Color,
    val blue: Color,
    val blueLight: Color,
    val white: Color,
    val black: Color,
    val toastBg: Color,
    val dialogBg: Color,
    val splitWhite: Color,
    val divider: Color,
    val outline: Color,
    val shadow: Color,
    val isDark: Boolean = false,
)

private val LightPalette = BukaPalette(
    bg = Color(0xFFF5F5F7),
    card = Color(0xFFFFFFFF),
    cardAlt = Color(0xFFF1F1F4),
    imgBg = Color(0xFFEAEAEF),
    listTitle = Color(0xFF1C1C1E),
    text = Color(0xFF8A8A90),
    textLight = Color(0xFFB4B4BA),
    topTabText = Color(0xFF55555A),
    emphasize = Color(0xFFDD3D1F),
    emphasizeDeep = Color(0xFFC43217),
    emphasizeSoft = Color(0x14DD3D1F),
    blue = Color(0xFF3366CC),
    blueLight = Color(0xFF6698E7),
    white = Color(0xFFFFFFFF),
    black = Color(0xFF000000),
    toastBg = Color(0xF02A2A2E),
    dialogBg = Color(0xE6222222),
    splitWhite = Color(0x40FFFFFF),
    divider = Color(0xFFF0F0F3),
    outline = Color(0xFFE6E6EA),
    shadow = Color(0x1A1C1C1E),
    isDark = false,
)

private val DarkPalette = BukaPalette(
    bg = Color(0xFF0F1012),
    card = Color(0xFF1A1B1E),
    cardAlt = Color(0xFF26282C),
    imgBg = Color(0xFF2C2E33),
    listTitle = Color(0xFFF1F1F3),
    text = Color(0xFF9A9AA3),
    textLight = Color(0xFF6C6D75),
    topTabText = Color(0xFFB6B6BE),
    emphasize = Color(0xFFF05033),
    emphasizeDeep = Color(0xFFDD3D1F),
    emphasizeSoft = Color(0x24F05033),
    blue = Color(0xFF7BA3F0),
    blueLight = Color(0xFF9DBCF5),
    white = Color(0xFFFFFFFF),
    black = Color(0xFF000000),
    toastBg = Color(0xF23A3A40),
    dialogBg = Color(0xE62A2A2E),
    splitWhite = Color(0x33FFFFFF),
    divider = Color(0xFF26272B),
    outline = Color(0xFF33343A),
    shadow = Color(0x66000000),
    isDark = true,
)

/** 全局色板状态（快照状态，读取时会自动订阅主题切换） */
private val paletteState = mutableStateOf(LightPalette)

/**
 * 全应用颜色入口：读取 [paletteState] 以跟随浅色 / 深色主题实时切换，
 * 既有 `BukaColors.X` 调用点无需改动。
 */
object BukaColors {
    val Bg: Color get() = paletteState.value.bg
    val Card: Color get() = paletteState.value.card
    val CardAlt: Color get() = paletteState.value.cardAlt
    val ImgBg: Color get() = paletteState.value.imgBg
    val ListTitle: Color get() = paletteState.value.listTitle
    val Text: Color get() = paletteState.value.text
    val TextLight: Color get() = paletteState.value.textLight
    val TopTabText: Color get() = paletteState.value.topTabText
    val Emphasize: Color get() = paletteState.value.emphasize
    val EmphasizeDeep: Color get() = paletteState.value.emphasizeDeep
    val EmphasizeSoft: Color get() = paletteState.value.emphasizeSoft
    val Blue: Color get() = paletteState.value.blue
    val BlueLight: Color get() = paletteState.value.blueLight
    val White: Color get() = paletteState.value.white
    val Black: Color get() = paletteState.value.black
    val ToastBg: Color get() = paletteState.value.toastBg
    val DialogBg: Color get() = paletteState.value.dialogBg
    val SplitWhite: Color get() = paletteState.value.splitWhite
    val Divider: Color get() = paletteState.value.divider
    val Outline: Color get() = paletteState.value.outline
    val Shadow: Color get() = paletteState.value.shadow
    val isDark: Boolean get() = paletteState.value.isDark
}

/** 统一圆角规范 */
object BukaRadius {
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 20.dp
}

/** 统一间距规范 */
object BukaSpacing {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 20.dp
}

/** 统一字号规范 */
object BukaTextSizes {
    val Hero = 20.sp
    val Title = 17.sp
    val TopBar = 17.sp
    val Section = 17.sp
    val Body = 14.sp
    val ItemTitle = 13.sp
    val Info = 12.sp
    val Small = 11.sp
}

@Composable
fun BukaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    paletteState.value = palette
    MaterialTheme(
        colorScheme = if (darkTheme) {
            darkColorScheme(
                primary = palette.emphasize,
                onPrimary = palette.white,
                primaryContainer = palette.emphasizeSoft,
                onPrimaryContainer = palette.emphasize,
                secondary = palette.blue,
                onSecondary = palette.white,
                background = palette.bg,
                onBackground = palette.listTitle,
                surface = palette.card,
                onSurface = palette.listTitle,
                surfaceVariant = palette.cardAlt,
                onSurfaceVariant = palette.text,
                surfaceContainer = palette.card,
                surfaceContainerHigh = palette.cardAlt,
                outline = palette.outline,
                outlineVariant = palette.divider,
                error = palette.emphasize,
            )
        } else {
            lightColorScheme(
                primary = palette.emphasize,
                onPrimary = palette.white,
                primaryContainer = palette.emphasizeSoft,
                onPrimaryContainer = palette.emphasize,
                secondary = palette.blue,
                onSecondary = palette.white,
                background = palette.bg,
                onBackground = palette.listTitle,
                surface = palette.card,
                onSurface = palette.listTitle,
                surfaceVariant = palette.cardAlt,
                onSurfaceVariant = palette.text,
                surfaceContainer = palette.card,
                surfaceContainerHigh = palette.cardAlt,
                outline = palette.outline,
                outlineVariant = palette.divider,
                error = palette.emphasize,
            )
        },
        content = content,
    )
}
