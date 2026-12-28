package com.buka.reborn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

/**
 * 在 iBuka 原版配色（朱橙红 #DD3D1F + 浅灰底 #EEEEEE）基础上做的现代化主题：
 * 浅灰页面底 + 白色圆角卡片 + 克制的分隔线，主色与原版强调色保持一致。
 */
object BukaColors {
    val Bg = Color(0xFFF4F4F6)              // 页面底色
    val Card = Color(0xFFFFFFFF)            // 卡片 / 顶栏 / 底栏
    val CardAlt = Color(0xFFF0F0F3)         // 输入框 / chip / 分段控件底
    val ImgBg = Color(0xFFEBEBEE)           // 封面占位
    val ListTitle = Color(0xFF1F1F1F)       // 标题与正文
    val Text = Color(0xFF8C8C8C)            // 次要文字
    val TopTabText = Color(0xFF555555)      // 未选中 tab 文字
    val Emphasize = Color(0xFFDD3D1F)       // 品牌主色（原版 emphasizeText）
    val EmphasizeSoft = Color(0x14DD3D1F)   // 主色浅底
    val Blue = Color(0xFF3366CC)            // 链接蓝
    val BlueLight = Color(0xFF6698E7)
    val White = Color(0xFFFFFFFF)
    val Black = Color(0xFF000000)
    val ToastBg = Color(0xFF222222)
    val DialogBg = Color(0xE6222222)
    val SplitWhite = Color(0x40FFFFFF)
    val Divider = Color(0xFFEFEFF2)         // 分隔线
    val Outline = Color(0xFFE2E2E6)         // 描边
}

object BukaTextSizes {
    val Title = 16.sp
    val TopBar = 16.sp
    val Section = 16.sp
    val ItemTitle = 13.sp
    val Info = 12.sp
    val Small = 11.sp
}

@Composable
fun BukaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = BukaColors.Emphasize,
            onPrimary = BukaColors.White,
            primaryContainer = BukaColors.EmphasizeSoft,
            onPrimaryContainer = BukaColors.Emphasize,
            secondary = BukaColors.Blue,
            onSecondary = BukaColors.White,
            background = BukaColors.Bg,
            onBackground = BukaColors.ListTitle,
            surface = BukaColors.Card,
            onSurface = BukaColors.ListTitle,
            surfaceVariant = BukaColors.CardAlt,
            onSurfaceVariant = BukaColors.Text,
            surfaceContainer = BukaColors.Card,
            surfaceContainerHigh = BukaColors.CardAlt,
            outline = BukaColors.Outline,
            outlineVariant = BukaColors.Divider,
            error = BukaColors.Emphasize,
        ),
        content = content,
    )
}
