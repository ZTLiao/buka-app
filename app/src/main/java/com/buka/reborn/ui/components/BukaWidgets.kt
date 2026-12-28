package com.buka.reborn.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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

/** 通用圆角卡片容器 */
@Composable
fun BukaCard(
    modifier: Modifier = Modifier,
    radius: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .clip(shape)
            .background(BukaColors.Card),
        content = content,
    )
}

/** 顶栏：白底 + 居中标题 + 细分隔线 */
@Composable
fun BukaTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().background(BukaColors.Card)) {
        Box(Modifier.fillMaxWidth().height(52.dp)) {
            if (onBack != null) {
                Image(
                    painter = painterResource(R.drawable.icon_back),
                    contentDescription = "返回",
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clickable(onClick = onBack)
                        .padding(12.dp)
                        .size(24.dp),
                )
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
        HorizontalDivider(color = BukaColors.Divider)
    }
}

enum class BukaTab { FAVOR, RECOM, SEARCH, MORE }

/** 底部四标签栏：白底 + 原版图标 + 文字标签 */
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
        HorizontalDivider(color = BukaColors.Divider)
        Row(Modifier.fillMaxWidth().height(58.dp)) {
            tabs.forEach { (tab, label, icons) ->
                val selected = tab == current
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
                        modifier = Modifier.size(25.dp),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        label,
                        color = if (selected) BukaColors.Emphasize else BukaColors.Text,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** 分组标题：品牌色小竖条 + 粗标题 + 副标题 */
@Composable
fun BukaSectionHeader(
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(16.dp)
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
    }
}

/** 封面：3:4 裁剪 + 圆角 + 浅灰占位 */
@Composable
fun BukaCover(
    url: String?,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(width, height)
            .clip(RoundedCornerShape(8.dp))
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

/** 空状态提示 */
@Composable
fun BukaEmptyState(
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = BukaColors.ListTitle, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = BukaColors.Text, fontSize = BukaTextSizes.Info)
        }
    }
}

/**
 * 首页推荐 / 搜索结果共用的封面卡片。
 * 封面统一按 3:4 竖版比例裁剪，圆角白卡 + 轻微投影，标题与章节固定占位。
 */
@Composable
fun ShelfCard(
    item: ShelfItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .fillMaxWidth()
            .shadow(2.dp, shape)
            .clip(shape)
            .background(BukaColors.Card)
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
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
        Text(
            item.title,
            color = BukaColors.ListTitle,
            fontSize = BukaTextSizes.ItemTitle,
            fontWeight = FontWeight.Medium,
            lineHeight = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 7.dp),
        )
        Text(
            item.lastChapter.ifBlank { " " },
            color = BukaColors.Text,
            fontSize = BukaTextSizes.Small,
            lineHeight = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 8.dp),
        )
    }
}

/** 品牌色主按钮 */
@Composable
fun BukaPrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) BukaColors.Emphasize else BukaColors.Emphasize.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = BukaColors.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** 白底描边次按钮 */
@Composable
fun BukaSecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .height(42.dp)
            .clip(shape)
            .background(BukaColors.Card)
            .border(1.dp, BukaColors.Outline, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = BukaColors.ListTitle, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
