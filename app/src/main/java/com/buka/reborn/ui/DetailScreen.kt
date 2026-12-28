package com.buka.reborn.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.buka.reborn.R
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.ui.components.*
import com.buka.reborn.ui.theme.BukaColors
import com.buka.reborn.ui.theme.BukaTextSizes

@Composable
fun DetailRoute(
    onBack: () -> Unit,
    onOpenReader: (ContentKind, String, String, String) -> Unit,
    onOpenDownloads: (ContentKind, String, String) -> Unit,
    vm: DetailViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsState()
    var descExpanded by rememberSaveable { mutableStateOf(false) }
    var reverse by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 目录 / 1 相关评论
    LaunchedEffect(tab, ui.detail?.item?.uuid) {
        if (tab == 1 && ui.comments.isEmpty()) vm.loadComments()
    }
    if (ui.downloadMessage != null) {
        LaunchedEffect(ui.downloadMessage) {
            kotlinx.coroutines.delay(2600)
            vm.clearDownloadMessage()
        }
    }

    BukaBackground {
        Column(Modifier.fillMaxSize()) {
            BukaTopBar(
                title = ui.title.ifBlank { "作品详情" },
                onBack = onBack,
                actions = {
                    Text(
                        "下载",
                        color = BukaColors.Emphasize,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .fillMaxHeight()
                            .clickable { onOpenDownloads(ui.kind, ui.pathWord, ui.title) }
                            .padding(horizontal = 16.dp)
                            .wrapContentHeight(Alignment.CenterVertically),
                    )
                },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (ui.loading && ui.detail == null) {
                    BukaLoadingAnimation(Modifier.align(Alignment.Center))
                } else if (ui.error != null && ui.detail == null) {
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(ui.error.orEmpty(), color = BukaColors.ListTitle, fontSize = BukaTextSizes.Info)
                        Spacer(Modifier.height(12.dp))
                        BukaPrimaryButton("重试", Modifier.width(120.dp)) { vm.load() }
                    }
                } else {
                    val detail = ui.detail
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                        if (detail != null) {
                            item {
                                DetailInfoBlock(
                                    detail = detail,
                                    collected = ui.collected,
                                    expanded = descExpanded,
                                    onToggleExpand = { descExpanded = !descExpanded },
                                    onToggleFavorite = { vm.toggleFavorite() },
                                    onStartRead = {
                                        val first = if (reverse) ui.chapters.lastOrNull() else ui.chapters.firstOrNull()
                                        if (first != null) {
                                            onOpenReader(ui.kind, ui.pathWord, first.uuid, detail.item.title)
                                        }
                                    },
                                )
                            }
                        }
                        item {
                            // 目录 / 相关评论 分段切换
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, top = 10.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(BukaColors.Card)
                                    .padding(4.dp),
                            ) {
                                listOf(
                                    Triple(0, "目录", R.drawable.detail_recom_icon),
                                    Triple(1, "相关评论", R.drawable.detail_comment_icon),
                                ).forEach { (id, label, icon) ->
                                    val selected = tab == id
                                    Row(
                                        Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) BukaColors.EmphasizeSoft else Color.Transparent)
                                            .clickable { tab = id }
                                            .padding(vertical = 9.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Image(
                                            painter = painterResource(icon),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            label,
                                            color = if (selected) BukaColors.Emphasize else BukaColors.Text,
                                            fontSize = 14.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    }
                                }
                            }
                        }
                        if (tab == 0) {
                            item {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "共 ${ui.chapters.size} ${if (ui.kind == ContentKind.NOVEL) "卷" else "话"}",
                                        color = BukaColors.ListTitle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        if (reverse) "倒序 ↑" else "正序 ↓",
                                        color = BukaColors.Emphasize,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { reverse = !reverse }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            if ((ui.detail?.groups?.size ?: 0) > 1 && ui.kind == ContentKind.COMIC) {
                                item {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 12.dp, vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        ui.detail?.groups?.forEach { g ->
                                            val selected = g.pathWord == ui.groupPath
                                            Text(
                                                g.name.ifBlank { g.pathWord },
                                                color = if (selected) BukaColors.White else BukaColors.ListTitle,
                                                fontSize = 12.sp,
                                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(if (selected) BukaColors.Emphasize else BukaColors.Card)
                                                    .clickable { vm.load(groupPath = g.pathWord) }
                                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                            val ordered = if (reverse) ui.chapters.reversed() else ui.chapters
                            itemsIndexed(ordered) { idx, ch ->
                                val shape = when {
                                    ordered.size == 1 -> RoundedCornerShape(14.dp)
                                    idx == 0 -> RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
                                    idx == ordered.lastIndex -> RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)
                                    else -> RoundedCornerShape(0.dp)
                                }
                                Box(
                                    Modifier
                                        .padding(horizontal = 12.dp)
                                        .fillMaxWidth()
                                        .clip(shape)
                                        .background(BukaColors.Card),
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .clickable {
                                                onOpenReader(ui.kind, ui.pathWord, ch.uuid, ui.detail?.item?.title.orEmpty())
                                            }
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            ch.name,
                                            color = BukaColors.ListTitle,
                                            fontSize = 14.sp,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (ch.size > 0) {
                                            Text(
                                                "${ch.size}${if (ui.kind == ContentKind.NOVEL) "字" else "页"}",
                                                color = BukaColors.Text,
                                                fontSize = BukaTextSizes.Info,
                                            )
                                        }
                                        if (ui.kind == ContentKind.COMIC) {
                                            Spacer(Modifier.width(4.dp))
                                            BukaDrawable(
                                                resId = R.drawable.checkdl_m,
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clickable { vm.downloadChapter(ch) }
                                                    .padding(6.dp),
                                            )
                                        }
                                    }
                                    if (idx != ordered.lastIndex) {
                                        HorizontalDivider(
                                            color = BukaColors.Divider,
                                            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 16.dp),
                                        )
                                    }
                                }
                            }
                            item {
                                if (ui.detail != null && ui.chapters.isNotEmpty()) {
                                    Spacer(Modifier.height(12.dp))
                                    BukaSecondaryButton(
                                        "加载更多",
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                    ) { vm.load(offset = ui.chapters.size) }
                                }
                            }
                        } else {
                            if (ui.comments.isEmpty() && !ui.commentsLoading) {
                                item { BukaEmptyState("暂无评论", "评论功能暂未开放或还没有人留言") }
                            }
                            items(ui.comments) { c ->
                                Box(Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) {
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(BukaColors.Card)
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                c.author.ifBlank { "匿名用户" },
                                                color = BukaColors.Emphasize,
                                                fontSize = BukaTextSizes.Info,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(c.time, color = BukaColors.Text, fontSize = BukaTextSizes.Small)
                                        }
                                        Spacer(Modifier.height(5.dp))
                                        Text(c.content, color = BukaColors.ListTitle, fontSize = 13.sp, lineHeight = 20.sp)
                                    }
                                }
                            }
                            if (ui.comments.isNotEmpty()) {
                                item {
                                    BukaSecondaryButton(
                                        "加载更多评论",
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    ) { vm.loadComments(offset = ui.comments.size) }
                                }
                            }
                        }
                    }
                }
                if (ui.commentsLoading) BukaLoadingAnimation(Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
                if (ui.loading && ui.detail != null) BukaLoadingAnimation(Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
                ui.downloadMessage?.let { msg ->
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 20.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BukaColors.DialogBg)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(msg, color = BukaColors.White, fontSize = BukaTextSizes.Info)
                    }
                }
            }
        }
    }
}

/** 作品信息卡片：封面 + 元信息 + 简介 + 操作按钮 */
@Composable
private fun DetailInfoBlock(
    detail: com.buka.reborn.domain.model.DetailPage,
    collected: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleFavorite: () -> Unit,
    onStartRead: () -> Unit,
) {
    val item = detail.item
    Column(
        Modifier
            .padding(start = 12.dp, end = 12.dp, top = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BukaColors.Card)
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
    ) {
        Row {
            BukaCover(item.cover, 84.dp, 112.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    color = BukaColors.ListTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "作者：${item.author.ifBlank { "佚名" }}",
                    color = BukaColors.Text,
                    fontSize = BukaTextSizes.Info,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "战斗力：${item.popular}",
                    color = BukaColors.Text,
                    fontSize = BukaTextSizes.Info,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "状态：${item.status.ifBlank { "连载中" }}",
                    color = BukaColors.Text,
                    fontSize = BukaTextSizes.Info,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            item.brief.ifBlank { "暂无作品简介" },
            color = BukaColors.ListTitle,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Text(
                if (expanded) "收起" else "展开",
                color = BukaColors.Text,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BukaSecondaryButton(
                text = if (collected) "已收藏" else "添加收藏",
                modifier = Modifier.weight(1f),
                onClick = onToggleFavorite,
            )
            BukaPrimaryButton(
                text = "开始阅读",
                modifier = Modifier.weight(1f),
                onClick = onStartRead,
            )
        }
    }
}
