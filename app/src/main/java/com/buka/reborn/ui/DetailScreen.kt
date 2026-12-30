package com.buka.reborn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.buka.reborn.R
import com.buka.reborn.domain.model.ChapterItem
import com.buka.reborn.domain.model.ChapterGroup
import com.buka.reborn.domain.model.CommentItem
import com.buka.reborn.domain.model.CommentSort
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.domain.model.DetailPage
import com.buka.reborn.domain.model.ShelfItem
import com.buka.reborn.ui.components.*
import com.buka.reborn.ui.theme.BukaColors
import com.buka.reborn.ui.theme.BukaTextSizes
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DetailRoute(
    onBack: () -> Unit,
    onOpenDetail: (ContentKind, String, String) -> Unit,
    onOpenReader: (ContentKind, String, String, String) -> Unit,
    onOpenDownloads: (ContentKind, String, String) -> Unit,
    onOpenLogin: () -> Unit,
    vm: DetailViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsState()
    val toastMessage = ui.downloadMessage ?: ui.commentMessage ?: ui.actionMessage
    var reverse by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 目录 / 1 相关评论
    val listState = rememberLazyListState()
    val collapsedVolumes = remember { mutableStateMapOf<String, Boolean>() }

    // 从阅读器返回时刷新阅读进度
    LifecycleResumeEffect(Unit) {
        vm.refreshProgress()
        onPauseOrDispose { }
    }

    LaunchedEffect(tab, ui.detail?.item?.uuid) {
        if (tab == 1 && ui.comments.isEmpty() && !ui.commentsLoading) vm.loadComments()
    }
    if (ui.downloadMessage != null) {
        LaunchedEffect(ui.downloadMessage) {
            kotlinx.coroutines.delay(2600)
            vm.clearDownloadMessage()
        }
    }
    if (ui.commentMessage != null) {
        LaunchedEffect(ui.commentMessage) {
            kotlinx.coroutines.delay(2600)
            vm.clearCommentMessage()
        }
    }
    if (ui.actionMessage != null) {
        LaunchedEffect(ui.actionMessage) {
            kotlinx.coroutines.delay(2200)
            vm.clearActionMessage()
        }
    }
    // 滚动到接近底部自动加载更多（漫画章节 / 评论）
    LaunchedEffect(listState, tab) {
        snapshotFlow<Pair<Int, Int>> {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (last, total) ->
                if (total > 1 && last >= total - 4) {
                    if (tab == 0) {
                        vm.loadMoreChapters()
                    } else {
                        vm.loadMoreComments()
                    }
                }
            }
    }

    BukaBackground {
        Column(Modifier.fillMaxSize().imePadding()) {
            BukaTopBar(
                title = ui.detail?.item?.title?.takeIf { it.isNotBlank() }
                    ?: ui.title.ifBlank { "作品详情" },
                onBack = onBack,
                actions = {
                    // 漫画（拷贝漫画）顶栏右侧保留「下载」入口；轻小说（哔咔）无此概念，不显示
                    if (ui.kind == ContentKind.COMIC) {
                        Row(
                            Modifier
                                .fillMaxHeight()
                                .clickable { onOpenDownloads(ui.kind, ui.pathWord, ui.title) }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Download,
                                contentDescription = null,
                                tint = BukaColors.Emphasize,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                "下载",
                                color = BukaColors.Emphasize,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val detail = ui.detail
                if (ui.loading && detail == null) {
                    BukaLoadingAnimation(Modifier.align(Alignment.Center))
                } else if (ui.error != null && detail == null) {
                    BukaEmptyState(
                        title = "加载失败",
                        subtitle = ui.error.orEmpty(),
                        modifier = Modifier.align(Alignment.Center),
                        action = {
                            BukaPrimaryButton("重试", Modifier.width(132.dp)) { vm.load() }
                        },
                    )
                } else if (detail != null) {
                    val firstChapterUuid = ui.chapters.firstOrNull()?.uuid
                        ?: detail.groups.firstOrNull()?.let { g -> ui.volumeChapters[g.pathWord]?.firstOrNull()?.uuid }
                    val readTargetUuid = ui.readChapterUuid.takeIf { u ->
                        u.isNotBlank() && (ui.lazyNovelVolumes || ui.chapters.isEmpty() || ui.chapters.any { it.uuid == u })
                    } ?: firstChapterUuid
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        // ===== 头部：漫画复刻拷贝漫画，轻小说复刻哔咔 =====
                        item(key = "header") {
                            if (ui.kind == ContentKind.NOVEL) {
                                NovelHeader(detail)
                            } else {
                                ComicHeader(detail)
                            }
                        }
                        // ===== 简介（题材标签 + 展开 / 收起） =====
                        item(key = "brief") {
                            BukaCard(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(top = 10.dp),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                    if (detail.themes.isNotEmpty()) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(bottom = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            detail.themes.forEach { tag ->
                                                Text(
                                                    tag,
                                                    color = BukaColors.Emphasize,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(BukaColors.EmphasizeSoft)
                                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                    }
                                    ExpandableBrief(detail.item.brief.ifBlank { "暂无作品简介" })
                                }
                            }
                        }
                        // ===== 操作按钮：收藏 + 开始 / 继续阅读 =====
                        item(key = "actions") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                BukaSecondaryButton(
                                    text = if (ui.collected) "已收藏" else "收藏",
                                    modifier = Modifier.weight(1f),
                                    selected = ui.collected,
                                    icon = if (ui.collected) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    onClick = { vm.toggleFavorite() },
                                )
                                BukaPrimaryButton(
                                    text = if (ui.readChapterName.isNotBlank()) "继续阅读" else "开始阅读",
                                    modifier = Modifier.weight(1.8f),
                                    icon = if (ui.kind == ContentKind.NOVEL) Icons.Rounded.MenuBook else Icons.Rounded.PlayArrow,
                                    onClick = {
                                        if (readTargetUuid != null) {
                                            onOpenReader(ui.kind, ui.pathWord, readTargetUuid, detail.item.title)
                                        }
                                    },
                                )
                            }
                        }
                        // ===== 相关推荐（拷贝漫画详情 suggestion） =====
                        if (detail.suggestions.isNotEmpty()) {
                            item(key = "suggestions") {
                                Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp)) {
                                    BukaSectionHeader(
                                        title = "相关推荐",
                                        subtitle = "喜欢这部的人也看了",
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(detail.suggestions, key = { it.pathWord }) { s ->
                                            SuggestionCard(s) {
                                                onOpenDetail(s.kind, s.pathWord, s.title)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        // ===== 目录 / 相关评论 =====
                        item(key = "tabs") {
                            DetailTabs(
                                tab = tab,
                                commentLabel = if (ui.kind == ContentKind.NOVEL) "书评" else "相关评论",
                                onSelect = { tab = it },
                            )
                        }
                        if (tab == 0) {
                            when (ui.kind) {
                                ContentKind.COMIC -> comicChapterItems(
                                    detail = detail,
                                    chapters = ui.chapters,
                                    total = ui.chapterTotal,
                                    reverse = reverse,
                                    readUuid = ui.readChapterUuid,
                                    groupPath = ui.groupPath,
                                    loadingMore = ui.loadingMoreChapters,
                                    endReached = ui.chaptersEndReached,
                                    onSelectGroup = { g -> reverse = false; vm.load(groupPath = g) },
                                    onToggleReverse = { reverse = !reverse },
                                    onOpen = { ch ->
                                        onOpenReader(ui.kind, ui.pathWord, ch.uuid, detail.item.title)
                                    },
                                    onDownload = { ch -> vm.downloadChapter(ch) },
                                )
                                ContentKind.NOVEL -> novelChapterItems(
                                    chapters = ui.chapters,
                                    groups = detail.groups,
                                    volumeChapters = ui.volumeChapters,
                                    volumeLoading = ui.volumeLoading,
                                    lazyVolumes = ui.lazyNovelVolumes,
                                    reverse = reverse,
                                    readUuid = ui.readChapterUuid,
                                    collapsed = collapsedVolumes,
                                    onToggleVolume = { key ->
                                        val effectiveCollapsed = collapsedVolumes[key]
                                            ?: (ui.lazyNovelVolumes && !ui.volumeChapters.containsKey(key))
                                        collapsedVolumes[key] = !effectiveCollapsed
                                    },
                                    onLoadVolume = { key -> vm.loadNovelVolume(key) },
                                    onToggleReverse = { reverse = !reverse },
                                    onOpen = { ch ->
                                        onOpenReader(ui.kind, ui.pathWord, ch.uuid, detail.item.title)
                                    },
                                )
                            }
                        } else {
                            commentsItems(
                                comments = ui.comments,
                                loading = ui.commentsLoading,
                                loadingMore = ui.commentsLoadingMore,
                                endReached = ui.commentsEndReached,
                                sort = ui.commentSort,
                                likedIds = ui.likedCommentIds,
                                canReply = ui.kind == ContentKind.COMIC,
                                onSort = { vm.setCommentSort(it) },
                                onLike = { vm.toggleLikeComment(it) },
                                onReply = { vm.startReply(it) },
                            )
                        }
                    }
                }
                if (ui.commentsLoading && tab == 1 && ui.comments.isEmpty()) {
                    BukaLoadingAnimation(Modifier.align(Alignment.Center))
                }
                if (ui.loading && detail != null) {
                    BukaLoadingAnimation(Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
                }
                toastMessage?.let { msg ->
                    BukaToast(
                        message = msg,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 20.dp),
                    )
                }
            }
            // 相关评论底部输入栏（仅拷贝漫画来源支持发评论）
            if (tab == 1 && ui.kind == ContentKind.COMIC && ui.detail != null) {
                CommentComposer(
                    text = ui.commentInput,
                    posting = ui.postingComment,
                    loggedIn = ui.loggedIn,
                    replyingTo = ui.replyingTo,
                    onTextChange = { vm.setCommentInput(it) },
                    onSend = { vm.sendComment() },
                    onNeedLogin = onOpenLogin,
                    onCancelReply = { vm.cancelReply() },
                )
            }
        }
    }
}

/** 相关评论 · 底部评论输入栏 */
@Composable
private fun CommentComposer(
    text: String,
    posting: Boolean,
    loggedIn: Boolean,
    replyingTo: CommentItem?,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onNeedLogin: () -> Unit,
    onCancelReply: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(BukaColors.Card)) {
        HorizontalDivider(color = BukaColors.Divider, thickness = 0.5.dp)
        if (replyingTo != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(BukaColors.CardAlt)
                    .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Reply,
                    contentDescription = null,
                    tint = BukaColors.Emphasize,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    "回复 @${replyingTo.author.ifBlank { "匿名用户" }}",
                    color = BukaColors.Emphasize,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onCancelReply),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "取消回复",
                        tint = BukaColors.Text,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicTextField(
                value = text,
                onValueChange = { onTextChange(it) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp, max = 112.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(BukaColors.CardAlt)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                textStyle = TextStyle(color = BukaColors.ListTitle, fontSize = 13.sp, lineHeight = 19.sp),
                maxLines = 4,
                decorationBox = { inner ->
                    Box {
                        if (text.isEmpty()) {
                            Text(
                                when {
                                    !loggedIn -> "登录后发表评论"
                                    replyingTo != null -> "回复 @${replyingTo.author.ifBlank { "匿名用户" }}…"
                                    else -> "发一条友善的评论…"
                                },
                                color = BukaColors.Text,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            val trimmed = text.trim()
            val canSend = trimmed.length in 3..200 && !posting
            val active = canSend || (!loggedIn && !posting)
            Box(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (active) BukaColors.Emphasize else BukaColors.CardAlt)
                    .clickable(enabled = !posting) {
                        when {
                            !loggedIn -> onNeedLogin()
                            trimmed.isNotEmpty() -> onSend()
                        }
                    }
                    .height(40.dp)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when {
                        posting -> "发送中…"
                        !loggedIn -> "登录"
                        else -> "发送"
                    },
                    color = if (active) BukaColors.White else BukaColors.Text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// =====================================================================
// 头部：漫画（拷贝漫画风）/ 轻小说（哔咔风）
// =====================================================================

@Composable
private fun ComicHeader(detail: DetailPage) {
    val item = detail.item
    Box(
        Modifier
            .fillMaxWidth()
            .height(252.dp)
            .background(Color(0xFF2B2320)),
    ) {
        // 背景：封面铺底 + 暗色渐变，底部渐隐到页面底色
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(item.cover.ifBlank { null })
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xCC181818),
                        0.55f to Color(0x99181818),
                        1f to BukaColors.Bg,
                    ),
                ),
        )
        Row(
            Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            // 封面卡片
            Box(
                Modifier
                    .size(110.dp, 146.dp)
                    .shadow(8.dp, RoundedCornerShape(12.dp), ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
                    .clip(RoundedCornerShape(12.dp))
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
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    color = BukaColors.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 26.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "作者：${item.author.ifBlank { "佚名" }}",
                    color = Color(0xD9FFFFFF),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeroTag(item.status.ifBlank { "连载中" })
                    val popular = popularText(item.popular)
                    if (popular.isNotBlank()) HeroTag("人气 $popular")
                }
                if (item.lastChapter.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "最新：${item.lastChapter}",
                        color = Color(0xCCFFFFFF),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun NovelHeader(detail: DetailPage) {
    val item = detail.item
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(120.dp, 160.dp)
                .shadow(10.dp, RoundedCornerShape(12.dp), ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
                .clip(RoundedCornerShape(12.dp))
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
        Spacer(Modifier.height(14.dp))
        Text(
            item.title,
            color = BukaColors.ListTitle,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 26.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "作者：${item.author.ifBlank { "佚名" }}",
            color = BukaColors.Text,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InfoTag(item.status.ifBlank { "连载中" })
            val date = if (item.updatedAt > 0) dateText(item.updatedAt) else ""
            if (date.isNotBlank()) InfoTag("更新于 $date")
        }
        if (item.lastChapter.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                "最新：${item.lastChapter}",
                color = BukaColors.Text,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HeroTag(text: String) {
    Text(
        text,
        color = BukaColors.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x33FFFFFF))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun InfoTag(text: String) {
    Text(
        text,
        color = BukaColors.Emphasize,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(BukaColors.EmphasizeSoft)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** 简介：默认 3 行，溢出才显示「展开 / 收起」 */
@Composable
private fun ExpandableBrief(text: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflow by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(
            text,
            color = BukaColors.ListTitle,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result -> if (!expanded) overflow = result.hasVisualOverflow },
            modifier = Modifier.fillMaxWidth(),
        )
        if (overflow || expanded) {
            Box(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (expanded) "收起" else "展开",
                        color = BukaColors.Emphasize,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = BukaColors.Emphasize,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/** 相关推荐横向卡片 */
@Composable
private fun SuggestionCard(item: ShelfItem, onClick: () -> Unit) {
    Column(
        Modifier
            .width(86.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier.shadow(
                3.dp,
                RoundedCornerShape(10.dp),
                ambientColor = BukaColors.Shadow,
                spotColor = BukaColors.Shadow,
            ),
        ) {
            BukaCover(item.cover.ifBlank { null }, 86.dp, 115.dp, radius = 10.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            item.title,
            color = BukaColors.ListTitle,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Spacer(Modifier.height(1.dp))
        Text(
            item.lastChapter.ifBlank { " " },
            color = BukaColors.Text,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Spacer(Modifier.height(4.dp))
    }
}

/** 目录 / 相关评论：分段胶囊 tab */
@Composable
private fun DetailTabs(
    tab: Int,
    commentLabel: String,
    onSelect: (Int) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 12.dp)
            .shadow(1.dp, RoundedCornerShape(14.dp), ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
            .clip(RoundedCornerShape(14.dp))
            .background(BukaColors.Card)
            .padding(4.dp),
    ) {
        listOf(0 to "目录", 1 to commentLabel).forEach { (id, label) ->
            val selected = tab == id
            Box(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) BukaColors.EmphasizeSoft else Color.Transparent)
                    .clickable { onSelect(id) },
                contentAlignment = Alignment.Center,
            ) {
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

// =====================================================================
// 漫画章节区（拷贝漫画风）：分组胶囊 + 两列章节卡片 + 滚动自动加载
// =====================================================================

private fun LazyListScope.comicChapterItems(
    detail: DetailPage,
    chapters: List<ChapterItem>,
    total: Int,
    reverse: Boolean,
    readUuid: String,
    groupPath: String,
    loadingMore: Boolean,
    endReached: Boolean,
    onSelectGroup: (String) -> Unit,
    onToggleReverse: () -> Unit,
    onOpen: (ChapterItem) -> Unit,
    onDownload: (ChapterItem) -> Unit,
) {
    item(key = "comic_toolbar") {
        val count = if (total > 0) total else chapters.size
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp)
                .padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "共 $count 话",
                color = BukaColors.ListTitle,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            SortToggle(reverse = reverse, onClick = onToggleReverse)
        }
    }
    if (detail.groups.size > 1) {
        item(key = "comic_groups") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                detail.groups.forEach { g ->
                    val selected = g.pathWord == groupPath
                    val shape = RoundedCornerShape(16.dp)
                    Text(
                        g.name.ifBlank { g.pathWord },
                        color = if (selected) BukaColors.White else BukaColors.ListTitle,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(shape)
                            .background(if (selected) BukaColors.Emphasize else BukaColors.Card)
                            .then(if (selected) Modifier else Modifier.border(1.dp, BukaColors.Outline, shape))
                            .clickable { if (!selected) onSelectGroup(g.pathWord) }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
    val ordered = if (reverse) chapters.reversed() else chapters
    ordered.chunked(2).forEachIndexed { rowIdx, pair ->
        item(key = "comic_row_$rowIdx") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { ch ->
                    ComicChapterCell(
                        modifier = Modifier.weight(1f),
                        ch = ch,
                        isRead = readUuid.isNotBlank() && ch.uuid == readUuid,
                        onClick = { onOpen(ch) },
                        onDownload = { onDownload(ch) },
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    if (chapters.isNotEmpty()) {
        item(key = "comic_footer") {
            Box(
                Modifier.fillMaxWidth().padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    loadingMore -> BukaLoadingAnimation()
                    endReached -> Text(
                        "已经到底啦",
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

/** 排序切换：显示当前排序方式，点击反转 */
@Composable
private fun SortToggle(reverse: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .clip(shape)
            .background(BukaColors.Card)
            .border(1.dp, BukaColors.Outline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (reverse) "倒序" else "正序",
            color = BukaColors.Emphasize,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(1.dp))
        Icon(
            if (reverse) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = BukaColors.Emphasize,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** 漫画章节卡片：两列网格单元，右侧下载按钮 */
@Composable
private fun ComicChapterCell(
    modifier: Modifier = Modifier,
    ch: ChapterItem,
    isRead: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
) {
    Row(
        modifier
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isRead) BukaColors.EmphasizeSoft else BukaColors.Card)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isRead) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(BukaColors.Emphasize),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            ch.name,
            color = if (isRead) BukaColors.Emphasize else BukaColors.ListTitle,
            fontSize = 13.sp,
            fontWeight = if (isRead) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .clickable(onClick = onDownload),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Download,
                contentDescription = "下载",
                tint = if (isRead) BukaColors.Emphasize.copy(alpha = 0.7f) else BukaColors.Text,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

// =====================================================================
// 轻小说章节区（哔咔风）：按卷分组、可折叠
// =====================================================================

private fun LazyListScope.novelChapterItems(
    chapters: List<ChapterItem>,
    groups: List<ChapterGroup>,
    volumeChapters: Map<String, List<ChapterItem>>,
    volumeLoading: Set<String>,
    lazyVolumes: Boolean,
    reverse: Boolean,
    readUuid: String,
    collapsed: Map<String, Boolean>,
    onToggleVolume: (String) -> Unit,
    onLoadVolume: (String) -> Unit,
    onToggleReverse: () -> Unit,
    onOpen: (ChapterItem) -> Unit,
) {
    item(key = "novel_toolbar") {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp)
                .padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (lazyVolumes) "共 ${groups.size} 卷" else "共 ${chapters.size} 章",
                color = BukaColors.ListTitle,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            SortToggle(reverse = reverse, onClick = onToggleReverse)
        }
    }
    if (groups.isEmpty()) {
        val ordered = if (reverse) chapters.reversed() else chapters
        ordered.forEach { ch ->
            item(key = "novel_${ch.uuid}") {
                NovelChapterRow(
                    ch = ch,
                    isRead = readUuid.isNotBlank() && ch.uuid == readUuid,
                    onClick = { onOpen(ch) },
                )
            }
        }
        return
    }
    val orderedGroups = if (reverse) groups.reversed() else groups
    orderedGroups.forEach { g ->
        val cached = volumeChapters[g.pathWord]
        val loaded = !lazyVolumes || cached != null
        val chs = (cached ?: chapters.filter { it.groupPathWord == g.pathWord })
            .let { if (reverse) it.reversed() else it }
        if (!lazyVolumes && chs.isEmpty()) return@forEach
        val isLoading = g.pathWord in volumeLoading
        val isCollapsed = collapsed[g.pathWord] ?: (lazyVolumes && !loaded)
        item(key = "volume_${g.pathWord}") {
            VolumeHeader(
                name = g.name.ifBlank { "正文" },
                count = chs.size,
                loaded = loaded,
                loading = isLoading,
                collapsed = isCollapsed,
                onToggle = {
                    if (lazyVolumes && !loaded) onLoadVolume(g.pathWord)
                    onToggleVolume(g.pathWord)
                },
            )
        }
        if (!isCollapsed) {
            when {
                isLoading && chs.isEmpty() -> item(key = "volume_loading_${g.pathWord}") {
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("正在加载本卷章节…", color = BukaColors.Text, fontSize = 12.sp)
                    }
                }
                lazyVolumes && loaded && chs.isEmpty() -> item(key = "volume_empty_${g.pathWord}") {
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("本卷暂无章节", color = BukaColors.Text, fontSize = 12.sp)
                    }
                }
                else -> chs.forEach { ch ->
                    item(key = "novel_${ch.uuid}") {
                        NovelChapterRow(
                            ch = ch,
                            isRead = readUuid.isNotBlank() && ch.uuid == readUuid,
                            onClick = { onOpen(ch) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VolumeHeader(
    name: String,
    count: Int,
    collapsed: Boolean,
    onToggle: () -> Unit,
    loaded: Boolean = true,
    loading: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 4.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(BukaColors.CardAlt)
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            color = BukaColors.ListTitle,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            when {
                loading -> "加载中…"
                !loaded -> "点击加载"
                else -> "$count 章"
            },
            color = BukaColors.Text,
            fontSize = 12.sp,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            if (collapsed) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
            contentDescription = if (collapsed) "展开" else "收起",
            tint = BukaColors.Text,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 轻小说章节行（哔咔风）：独立圆角白卡，无下载 */
@Composable
private fun NovelChapterRow(
    ch: ChapterItem,
    isRead: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(BukaColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isRead) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(BukaColors.Emphasize),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            ch.name,
            color = if (isRead) BukaColors.Emphasize else BukaColors.ListTitle,
            fontSize = 14.sp,
            fontWeight = if (isRead) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (isRead) {
            Spacer(Modifier.width(6.dp))
            Text(
                "看到这里",
                color = BukaColors.Emphasize,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(BukaColors.EmphasizeSoft)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

// =====================================================================
// 评论
// =====================================================================

private fun LazyListScope.commentsItems(
    comments: List<CommentItem>,
    loading: Boolean,
    loadingMore: Boolean,
    endReached: Boolean,
    sort: CommentSort,
    likedIds: Set<String>,
    canReply: Boolean,
    onSort: (CommentSort) -> Unit,
    onLike: (CommentItem) -> Unit,
    onReply: (CommentItem) -> Unit,
) {
    if (comments.isEmpty()) {
        if (!loading) {
            item(key = "comments_empty") {
                BukaEmptyState(
                    title = "暂无评论",
                    subtitle = "还没有人留言，来抢沙发吧",
                    icon = Icons.Rounded.ChatBubbleOutline,
                )
            }
        }
        return
    }
    item(key = "comments_sort_bar") {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "共 ${comments.size} 条评论",
                color = BukaColors.Text,
                fontSize = BukaTextSizes.Info,
                modifier = Modifier.weight(1f),
            )
            CommentSort.entries.forEachIndexed { idx, opt ->
                if (idx > 0) Spacer(Modifier.width(6.dp))
                val selected = opt == sort
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) BukaColors.EmphasizeSoft else BukaColors.Card)
                        .clickable { onSort(opt) }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        opt.label,
                        color = if (selected) BukaColors.Emphasize else BukaColors.Text,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
    val sorted = if (sort == CommentSort.HOT) {
        comments.sortedByDescending { c -> c.likes + if (c.stableId in likedIds) 1 else 0 }
    } else {
        comments
    }
    sorted.forEachIndexed { idx, c ->
        item(key = "comment_${c.stableId}_$idx") {
            Box(Modifier.padding(horizontal = 12.dp).padding(vertical = 4.dp)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .shadow(1.dp, RoundedCornerShape(14.dp), ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
                        .clip(RoundedCornerShape(14.dp))
                        .background(BukaColors.Card)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(Modifier.fillMaxWidth()) {
                        val name = c.author.ifBlank { "匿名用户" }
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(BukaColors.EmphasizeSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                name.take(1),
                                color = BukaColors.Emphasize,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    name,
                                    color = BukaColors.ListTitle,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(c.time, color = BukaColors.Text, fontSize = BukaTextSizes.Small)
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                c.content,
                                color = BukaColors.ListTitle.copy(alpha = 0.9f),
                                fontSize = 13.sp,
                                lineHeight = 21.sp,
                            )
                        }
                    }
                    ReplyLikeActions(
                        comment = c,
                        liked = c.stableId in likedIds,
                        canReply = canReply,
                        modifier = Modifier.padding(start = 42.dp, top = 6.dp),
                        onLike = { onLike(c) },
                        onReply = { onReply(c) },
                    )
                    if (c.replies.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(BukaColors.CardAlt)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            c.replies.forEach { r ->
                                ReplyCommentRow(
                                    reply = r,
                                    liked = r.stableId in likedIds,
                                    canReply = canReply,
                                    onLike = { onLike(r) },
                                    onReply = { onReply(r) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    item(key = "comments_footer") {
        Box(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loadingMore -> BukaLoadingAnimation()
                endReached -> Text(
                    "没有更多评论了",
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

/** 评论底部：点赞（本地交互）+ 回复 */
@Composable
private fun ReplyLikeActions(
    comment: CommentItem,
    liked: Boolean,
    canReply: Boolean,
    modifier: Modifier = Modifier,
    onLike: () -> Unit,
    onReply: () -> Unit,
) {
    val count = comment.likes + if (liked) 1 else 0
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onLike)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (liked) "取消点赞" else "点赞",
                tint = if (liked) BukaColors.Emphasize else BukaColors.TextLight,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                count.toString(),
                color = if (liked) BukaColors.Emphasize else BukaColors.Text,
                fontSize = BukaTextSizes.Small,
                fontWeight = if (liked) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
        if (canReply) {
            Spacer(Modifier.width(14.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onReply)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Reply,
                    contentDescription = "回复",
                    tint = BukaColors.TextLight,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("回复", color = BukaColors.Text, fontSize = BukaTextSizes.Small)
            }
        }
    }
}

/** 楼中楼回复条目 */
@Composable
private fun ReplyCommentRow(
    reply: CommentItem,
    liked: Boolean,
    canReply: Boolean,
    onLike: () -> Unit,
    onReply: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                reply.author.ifBlank { "匿名用户" },
                color = BukaColors.Emphasize,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (reply.replyTo.isNotBlank()) {
                Text(" 回复 @${reply.replyTo}", color = BukaColors.Text, fontSize = 11.sp, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            Text(reply.time, color = BukaColors.TextLight, fontSize = 10.sp, maxLines = 1)
        }
        Spacer(Modifier.height(3.dp))
        Text(
            reply.content,
            color = BukaColors.ListTitle.copy(alpha = 0.9f),
            fontSize = 12.sp,
            lineHeight = 19.sp,
        )
        ReplyLikeActions(
            comment = reply,
            liked = liked,
            canReply = canReply,
            modifier = Modifier.padding(top = 2.dp),
            onLike = onLike,
            onReply = onReply,
        )
    }
}

// =====================================================================
// 小工具
// =====================================================================

private fun popularText(n: Int): String = when {
    n <= 0 -> ""
    n >= 100_000_000 -> String.format(Locale.US, "%.1f亿", n / 100_000_000.0)
    n >= 10_000 -> String.format(Locale.US, "%.1f万", n / 10_000.0)
    else -> n.toString()
}

private fun dateText(millis: Long): String = runCatching {
    SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(millis))
}.getOrDefault("")
