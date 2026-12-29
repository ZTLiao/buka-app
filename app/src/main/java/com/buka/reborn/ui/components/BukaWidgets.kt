package com.buka.reborn.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.buka.reborn.R
import com.buka.reborn.domain.model.ShelfItem
import com.buka.reborn.ui.theme.BukaColors
import com.buka.reborn.ui.theme.BukaRadius
import com.buka.reborn.ui.theme.BukaTextSizes

/**
 * 9-patch / XML selector 原生绘制桥接（下载状态等原始小图标仍在使用）。
 */
@Composable
fun BukaDrawable(
    resId: Int,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
) {
    val context = LocalContext.current
    val drawable = remember(resId, context) { ContextCompat.getDrawable(context, resId) }
    Canvas(modifier) {
        val d = drawable ?: return@Canvas
        d.state = intArrayOf(android.R.attr.state_enabled)
        d.alpha = (alpha * 255).coerceIn(0f, 255f).toInt()
        d.setBounds(0, 0, size.width.toInt(), size.height.toInt())
        drawIntoCanvas { d.draw(it.nativeCanvas) }
    }
}

/** 页面底色：浅灰背景 */
@Composable
fun BukaBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(BukaColors.Bg), content = content)
}

/** 通用圆角卡片容器：白底 + 极轻投影 */
@Composable
fun BukaCard(
    modifier: Modifier = Modifier,
    radius: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .shadow(1.dp, shape, ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
            .clip(shape)
            .background(BukaColors.Card),
        content = content,
    )
}

/** 顶栏：白底 + 居中标题 + 细分割线；返回按钮 44dp 触控区 */
@Composable
fun BukaTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().background(BukaColors.Card)) {
        Box(Modifier.fillMaxWidth().height(54.dp)) {
            if (onBack != null) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 4.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.icon_back),
                        contentDescription = "返回",
                        colorFilter = if (BukaColors.isDark) ColorFilter.tint(BukaColors.ListTitle) else null,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            Text(
                text = title,
                color = BukaColors.ListTitle,
                fontSize = BukaTextSizes.TopBar,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
            )
            Row(
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
        HorizontalDivider(color = BukaColors.Divider, thickness = 0.5.dp)
    }
}

enum class BukaTab { FAVOR, RECOM, SEARCH, MORE }

/** 底部四标签栏：白底 + 原版图标 + 文字标签（选中图标轻微放大） */
@Composable
fun BukaBottomBar(
    current: BukaTab,
    onSelect: (BukaTab) -> Unit,
) {
    val tabs = listOf(
        Triple(BukaTab.FAVOR, "收藏", Pair(R.drawable.icon_tab_favor, R.drawable.icon_tab_favor_s)),
        Triple(BukaTab.RECOM, "推荐", Pair(R.drawable.icon_tab_recom, R.drawable.icon_tab_recom_s)),
        Triple(BukaTab.SEARCH, "搜索", Pair(R.drawable.icon_tab_search, R.drawable.icon_tab_search_s)),
        Triple(BukaTab.MORE, "更多", Pair(R.drawable.icon_tab_more, R.drawable.icon_tab_more_s)),
    )
    Column(Modifier.fillMaxWidth().background(BukaColors.Card)) {
        HorizontalDivider(color = BukaColors.Divider, thickness = 0.5.dp)
        Row(Modifier.fillMaxWidth().height(60.dp)) {
            tabs.forEach { (tab, label, icons) ->
                val selected = tab == current
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.1f else 1f,
                    animationSpec = tween(180),
                    label = "tabIconScale",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Image(
                        painter = painterResource(if (selected) icons.second else icons.first),
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        colorFilter = if (BukaColors.isDark) {
                            ColorFilter.tint(if (selected) BukaColors.Emphasize else BukaColors.Text)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayerScale(iconScale),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        label,
                        color = if (selected) BukaColors.Emphasize else BukaColors.Text,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

private fun Modifier.graphicsLayerScale(scale: Float): Modifier =
    this.graphicsLayer(scaleX = scale, scaleY = scale)

/** 分组标题：品牌色圆角竖条 + 粗标题 + 副标题 + 可选右侧操作 */
@Composable
fun BukaSectionHeader(
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(BukaColors.Emphasize),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            color = BukaColors.ListTitle,
            fontSize = BukaTextSizes.Section,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                subtitle,
                color = BukaColors.Text,
                fontSize = BukaTextSizes.Info,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (action != null) {
            Spacer(Modifier.weight(1f))
            action()
        }
    }
}

/** 封面：3:4 裁剪 + 圆角 + 浅灰占位 */
@Composable
fun BukaCover(
    url: String?,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    radius: Dp = 10.dp,
) {
    Box(
        modifier
            .size(width, height)
            .clip(RoundedCornerShape(radius))
            .background(BukaColors.ImgBg),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(url)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** 头像：圆形裁剪；没有头像 / 加载中 / 加载失败时展示 App 的 logo 兵底 */
@Composable
fun BukaAvatar(
    url: String?,
    size: Dp = 34.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(BukaColors.CardAlt)
            .border(1.dp, BukaColors.Divider, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        // 兵底 logo：青灰色底 + 居中 78% 血轮眼，与页面色调一致
        Image(
            painter = painterResource(R.drawable.brand_logo),
            contentDescription = "剪切漫画",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(0.78f),
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(true)
                    .build(),
                contentDescription = "头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        }
    }
}

/** 加载指示：品牌色环形进度 */
@Composable
fun BukaLoadingAnimation(modifier: Modifier = Modifier) {
    CircularProgressIndicator(
        modifier = modifier.size(34.dp),
        color = BukaColors.Emphasize,
        strokeWidth = 3.dp,
        trackColor = BukaColors.EmphasizeSoft,
    )
}

/** 空状态提示：柔和的圆形图标 + 标题 + 说明 + 可选操作 */
@Composable
fun BukaEmptyState(
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.AutoStories,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(BukaColors.EmphasizeSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = BukaColors.Emphasize.copy(alpha = 0.85f),
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            title,
            color = BukaColors.ListTitle,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                color = BukaColors.Text,
                fontSize = BukaTextSizes.Info,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

/**
 * 首页推荐 / 搜索结果共用的封面卡片。
 * 封面 3:4 竖版圆角 + 柔和投影，标题与最新章节直接排在封面上方，按压时轻微缩放。
 */
@Composable
fun ShelfCard(
    item: ShelfItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = tween(120),
        label = "shelfCardScale",
    )
    val shape = RoundedCornerShape(BukaRadius.Md)
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayerScale(scale)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .shadow(4.dp, shape, ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
                .clip(shape)
                .background(BukaColors.ImgBg),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(item.cover.ifBlank { null })
                    .crossfade(true)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            item.title,
            color = BukaColors.ListTitle,
            fontSize = BukaTextSizes.ItemTitle,
            fontWeight = FontWeight.Medium,
            lineHeight = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            item.lastChapter.ifBlank { " " },
            color = BukaColors.Text,
            fontSize = BukaTextSizes.Small,
            lineHeight = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        )
    }
}

/** 品牌色主按钮：大圆角 + 柔和主色投影 + 可选前置图标 */
@Composable
fun BukaPrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .height(46.dp)
            .then(
                if (enabled) {
                    Modifier.shadow(
                        4.dp,
                        shape,
                        ambientColor = BukaColors.Emphasize.copy(alpha = 0.35f),
                        spotColor = BukaColors.Emphasize.copy(alpha = 0.35f),
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(if (enabled) BukaColors.Emphasize else BukaColors.Emphasize.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = BukaColors.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, color = BukaColors.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** 白底描边次按钮；selected 时切为主色浅底强调态 */
@Composable
fun BukaSecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val bg = if (selected) BukaColors.EmphasizeSoft else BukaColors.Card
    val fg = if (selected) BukaColors.Emphasize else BukaColors.ListTitle
    val stroke = if (selected) BukaColors.Emphasize.copy(alpha = 0.35f) else BukaColors.Outline
    Box(
        modifier
            .height(46.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, stroke, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text,
                color = fg,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}

/** 统一浮层提示（错误 / 同步 / 操作结果） */
@Composable
fun BukaToast(
    message: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .shadow(6.dp, shape, ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
            .clip(shape)
            .background(BukaColors.ToastBg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 11.dp),
    ) {
        Text(message, color = BukaColors.White, fontSize = BukaTextSizes.Info, lineHeight = 17.sp, maxLines = 2)
    }
}

/** 骨架屏占位块：柔和呼吸动画 */
@Composable
fun BukaSkeleton(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    Box(modifier.clip(shape).background(BukaColors.ImgBg.copy(alpha = alpha)))
}

/** 悬浮「回到顶部」按钮 */
@Composable
fun BukaScrollToTopButton(
    visible: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.8f),
        exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.8f),
    ) {
        val shape = CircleShape
        Box(
            Modifier
                .size(44.dp)
                .shadow(6.dp, shape, ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
                .clip(shape)
                .background(BukaColors.Card)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = "回到顶部",
                tint = BukaColors.Emphasize,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
