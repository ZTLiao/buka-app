package com.buka.reborn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.domain.model.RankAudience
import com.buka.reborn.domain.model.RankPeriod
import com.buka.reborn.domain.model.ShelfItem
import com.buka.reborn.ui.components.*
import com.buka.reborn.ui.theme.BukaColors
import com.buka.reborn.ui.theme.BukaTextSizes
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Locale

/**
 * 排行榜（对齐拷贝漫画 App）：
 *  - 时间维度：日榜 / 周榜 / 月榜 / 总榜（/api/v3/ranks date_type）
 *  - 内容类型：漫画 / 轻小说（type 1 / 5）
 *  - 受众：全部 / 男频 / 女频（audience_type）
 * 列表展示排名（前 3 名品牌色徽标）、封面、标题、作者、人气与最新章节。
 */
@Composable
fun RankRoute(
    onBack: () -> Unit,
    onOpenDetail: (ContentKind, String, String) -> Unit,
    vm: RankViewModel = hiltViewModel(),
) {
    Column(Modifier.fillMaxSize()) {
        BukaTopBar("排行榜", onBack)
        RankBody(vm = vm, onOpenDetail = onOpenDetail)
    }
}

/** 排行榜主体（筛选 + 列表）：可被独立页面或首页「榜单」tab 内嵌 */
@Composable
fun RankBody(
    vm: RankViewModel,
    onOpenDetail: (ContentKind, String, String) -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val listState = rememberLazyListState()

    // 滚到接近底部时自动加载下一页
    LaunchedEffect(listState, ui.items.size, ui.loading, ui.endReached, ui.error) {
        if (ui.loading || ui.endReached || ui.error != null) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { last ->
                if (ui.items.isNotEmpty() && last >= ui.items.size - 4) vm.loadMore()
            }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(BukaColors.Card)) {
            // 时间维度下划线 tab
            Row(Modifier.fillMaxWidth().height(46.dp)) {
                RankPeriod.entries.forEach { period ->
                    val selected = period == ui.period
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { vm.setPeriod(period) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                period.label,
                                color = if (selected) BukaColors.ListTitle else BukaColors.Text,
                                fontSize = if (selected) 16.sp else 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier
                                    .width(if (selected) 20.dp else 0.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(BukaColors.Emphasize),
                            )
                        }
                    }
                }
            }
            // 内容类型 + 受众筛选
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContentKind.entries.forEachIndexed { idx, kind ->
                    if (idx > 0) Spacer(Modifier.width(6.dp))
                    RankChip(
                        text = if (kind == ContentKind.NOVEL) "轻小说" else "漫画",
                        selected = ui.kind == kind,
                    ) { vm.setKind(kind) }
                }
                Spacer(Modifier.weight(1f))
                RankAudience.entries.forEachIndexed { idx, audience ->
                    if (idx > 0) Spacer(Modifier.width(6.dp))
                    RankChip(text = audience.label, selected = ui.audience == audience) {
                        vm.setAudience(audience)
                    }
                }
            }
            HorizontalDivider(color = BukaColors.Divider, thickness = 0.5.dp)
        }
        Box(Modifier.fillMaxSize()) {
            when {
                ui.loading && ui.items.isEmpty() -> BukaLoadingAnimation(Modifier.align(Alignment.Center))
                ui.error != null && ui.items.isEmpty() -> Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BukaEmptyState("排行榜加载失败", ui.error.orEmpty())
                    BukaSecondaryButton("重试", Modifier.width(120.dp)) { vm.reload() }
                }
                ui.items.isEmpty() -> BukaEmptyState("榜单暂无内容", "换一个榜单或筛选看看", Modifier.align(Alignment.Center))
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        ui.items,
                        key = { idx, item -> "$idx:${item.kind.value}:${item.pathWord}" },
                    ) { idx, item ->
                        RankRow(idx + 1, item) {
                            onOpenDetail(item.kind, item.pathWord, item.title)
                        }
                    }
                    item {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                ui.loadingMore -> BukaLoadingAnimation()
                                ui.endReached -> Text(
                                    "— 已经到底啦 —",
                                    color = BukaColors.Text,
                                    fontSize = BukaTextSizes.Info,
                                )
                                else -> Text(
                                    "上拉加载更多",
                                    color = BukaColors.Text,
                                    fontSize = BukaTextSizes.Info,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text,
        color = if (selected) BukaColors.Emphasize else BukaColors.Text,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) BukaColors.EmphasizeSoft else BukaColors.CardAlt)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** 排名徽标：第 1 名品牌色实心，2~3 名品牌色浅底，其余灰色数字 */
@Composable
private fun RankBadge(rank: Int) {
    Box(
        Modifier
            .width(28.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(
                when (rank) {
                    1 -> BukaColors.Emphasize
                    2, 3 -> BukaColors.EmphasizeSoft
                    else -> Color.Transparent
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$rank",
            color = when (rank) {
                1 -> BukaColors.White
                2, 3 -> BukaColors.Emphasize
                else -> BukaColors.Text
            },
            fontSize = if (rank <= 3) 14.sp else 13.sp,
            fontWeight = if (rank <= 3) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

@Composable
private fun RankRow(rank: Int, item: ShelfItem, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(16.dp), ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
            .clip(RoundedCornerShape(16.dp))
            .background(BukaColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RankBadge(rank)
        Spacer(Modifier.width(8.dp))
        BukaCover(item.cover.ifBlank { null }, 54.dp, 72.dp, radius = 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = BukaColors.ListTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                item.author.ifBlank { "佚名" },
                color = BukaColors.Text,
                fontSize = BukaTextSizes.Info,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val hot = formatPopular(item.popular)
                if (hot.isNotBlank()) {
                    Text(
                        "人气 $hot",
                        color = BukaColors.Emphasize,
                        fontSize = BukaTextSizes.Small,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (item.lastChapter.isNotBlank()) {
                    if (hot.isNotBlank()) {
                        Text("  ·  ", color = BukaColors.Text, fontSize = BukaTextSizes.Small)
                    }
                    Text(
                        item.lastChapter,
                        color = BukaColors.Text,
                        fontSize = BukaTextSizes.Small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }
    }
}

/** 人气值缩写：1234 / 1.2万 / 1.3亿 */
private fun formatPopular(n: Int): String = when {
    n <= 0 -> ""
    n >= 100_000_000 -> String.format(Locale.US, "%.1f亿", n / 100_000_000.0)
    n >= 10_000 -> String.format(Locale.US, "%.1f万", n / 10_000.0)
    else -> n.toString()
}
