package com.buka.reborn.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.buka.reborn.R
import com.buka.reborn.data.local.ReadMode
import com.buka.reborn.data.local.ReaderSettings
import com.buka.reborn.domain.model.ChapterItem
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.ui.components.*
import com.buka.reborn.ui.theme.BukaColors
import com.buka.reborn.ui.theme.BukaTextSizes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReaderRoute(
    onBack: () -> Unit,
    vm: ReaderViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsState()
    var menuVisible by remember { mutableStateOf(false) }
    var settingVisible by remember { mutableStateOf(false) }
    var showRegionTips by remember { mutableStateOf(false) }
    var chapterListVisible by remember { mutableStateOf(false) }
    val images = ui.manga?.images.orEmpty()
    val isNovel = ui.kind == ContentKind.NOVEL

    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    // 阅读时屏幕常亮
    DisposableEffect(Unit) {
        val old = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = old }
    }

    // 漫画：横向翻页（含末页“本话已完”卡片）
    val hasComic = !isNovel && images.isNotEmpty()
    val endCardCount = if (hasComic) 1 else 0
    val pager = key(ui.chapterUuid) { rememberPagerState(initialPage = 0, pageCount = { (images.size + endCardCount).coerceAtLeast(1) }) }
    val vertScroll = key(ui.chapterUuid) { rememberScrollState() }
    // 换章使用独立的列表状态，避免旧卷的底部偏移套用到新卷
    val novelList = key(ui.chapterUuid) { rememberLazyListState() }
    val paragraphs = ui.novel?.paragraphs.orEmpty()

    // 当前页码（漫画横向 = pager；漫画卷纸 = 滚动位置估算；轻小说 = 首段位置）
    val vertPage by remember(images) {
        derivedStateOf {
            if (images.isEmpty() || vertScroll.maxValue <= 0) 0
            else (vertScroll.value * images.size / vertScroll.maxValue).coerceIn(0, images.size - 1)
        }
    }
    val novelPage by remember(paragraphs, novelList) {
        derivedStateOf { (novelList.firstVisibleItemIndex - 1).coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0)) }
    }
    val pageCount = if (isNovel) paragraphs.size else images.size
    val pageIndex = when {
        isNovel -> novelPage
        ui.settings.readMode == ReadMode.VERT -> vertPage
        else -> pager.currentPage.coerceIn(0, (images.size - 1).coerceAtLeast(0))
    }

    // 恢复上次阅读位置（换章后重置）：轻小说换章先回到顶部，正文就绪后再按进度定位
    var restoredFor by remember { mutableStateOf("") }
    LaunchedEffect(ui.chapterUuid, ui.loading, ui.restorePage, images, paragraphs, ui.novel?.nextPageUrl) {
        if (ui.loading) {
            restoredFor = ""
            return@LaunchedEffect
        }
        if (restoredFor == ui.chapterUuid) return@LaunchedEffect
        val restore = ui.restorePage
        if (isNovel) {
            if (paragraphs.isEmpty()) {
                runCatching { novelList.scrollToItem(0) }
                return@LaunchedEffect
            }
            // 长章节还有后续页未加载、且上次读到的位置超出已加载范围时，等全部加载完再恢复
            val allLoaded = ui.novel?.nextPageUrl == null
            if (restore > 0 && restore >= paragraphs.size && !allLoaded) return@LaunchedEffect
            restoredFor = ui.chapterUuid
            val target = if (restore > 0) (restore + 1).coerceAtMost(paragraphs.size) else 0
            runCatching { novelList.scrollToItem(target) }
        } else if (images.isNotEmpty()) {
            restoredFor = ui.chapterUuid
            val target = restore.coerceIn(0, images.lastIndex)
            if (ui.settings.readMode == ReadMode.VERT) {
                if (target > 0) {
                    delay(350) // 等图片渲染出高度再按比例定位
                    runCatching { vertScroll.scrollTo((vertScroll.maxValue * target / images.size).coerceAtLeast(0)) }
                }
            } else if (target > 0) {
                pager.scrollToPage(target)
            }
        }
    }

    // 关闭菜单时一并收起设置面板
    LaunchedEffect(menuVisible, ui.chapterUuid) {
        if (!menuVisible || ui.loading) settingVisible = false
    }

    // 阅读进度保存（VM 内做了 400ms 防抖）
    LaunchedEffect(pageIndex, pageCount, ui.chapterUuid, ui.loading, restoredFor) {
        if (pageCount > 0 && !ui.loading && (!isNovel || restoredFor == ui.chapterUuid)) vm.saveProgress(pageIndex)
    }

    // 漫画横向翻页时预加载相邻页，翻页更顺
    LaunchedEffect(pager.currentPage, images) {
        if (isNovel || images.isEmpty()) return@LaunchedEffect
        val cur = pager.currentPage.coerceAtMost(images.lastIndex)
        listOf(cur + 1, cur - 1).forEach { i ->
            val url = images.getOrNull(i) ?: return@forEach
            runCatching {
                context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
            }
        }
    }

    fun nextPage() {
        if (isNovel) {
            scope.launch { runCatching { novelList.animateScrollBy(novelList.layoutInfo.viewportSize.height * 0.85f) } }
            return
        }
        if (ui.settings.readMode == ReadMode.VERT) {
            scope.launch { runCatching { vertScroll.animateScrollBy(vertScroll.maxValue / 8f + 1f) } }
        } else {
            scope.launch {
                runCatching {
                    if (pager.currentPage < pager.pageCount - 1) pager.animateScrollToPage(pager.currentPage + 1)
                    else if (pager.currentPage == images.lastIndex) pager.animateScrollToPage(pager.currentPage + 1)
                }
            }
        }
    }

    fun prevPage() {
        if (isNovel) {
            scope.launch { runCatching { novelList.animateScrollBy(-novelList.layoutInfo.viewportSize.height * 0.85f) } }
            return
        }
        if (ui.settings.readMode == ReadMode.VERT) {
            scope.launch { runCatching { vertScroll.animateScrollBy(-(vertScroll.maxValue / 8f + 1f)) } }
        } else {
            scope.launch {
                runCatching {
                    if (pager.currentPage > 0) pager.animateScrollToPage(pager.currentPage - 1)
                }
            }
        }
    }

    // 用 rememberUpdatedState 包一层，保证 pointerInput(Unit) 里始终调到最新一版回调（切章 / 改设置后仍正确）
    val onPagerTap = rememberUpdatedState<(Float, Float) -> Unit> { x, width ->
        when {
            x < width * 0.3f -> if (ui.settings.leftHandMode) nextPage() else prevPage()
            x > width * 0.7f -> if (ui.settings.leftHandMode) prevPage() else nextPage()
            else -> menuVisible = !menuVisible
        }
    }
    val onVertTap = rememberUpdatedState<(Float, Float) -> Unit> { y, height ->
        when {
            y > height * 0.72f -> nextPage()
            y < height * 0.28f -> prevPage()
            else -> menuVisible = !menuVisible
        }
    }

    // 上/下一章：优先用接口返回的 prev/next，离线本地章节回退到目录顺序
    val chapterIds = ui.chapters.map { it.uuid }
    val curIdx = chapterIds.indexOf(ui.chapterUuid)
    val prevChapterId: String? = (if (isNovel) ui.novel?.prevVolumeId else ui.manga?.prevUuid)
        ?.takeIf { it.isNotBlank() }
        ?: if (curIdx > 0) chapterIds[curIdx - 1] else null
    val nextChapterId: String? = (if (isNovel && ui.novel?.nextPageUrl != null) null else if (isNovel) ui.novel?.nextVolumeId else ui.manga?.nextUuid)
        ?.takeIf { it.isNotBlank() }
        ?: if ((!isNovel || ui.novel?.nextPageUrl == null) && curIdx >= 0 && curIdx < chapterIds.lastIndex) chapterIds[curIdx + 1] else null
    val onPrevChapter: () -> Unit = {
        prevChapterId?.let { menuVisible = false; vm.load(it, restoreProgress = false) }
        Unit
    }
    val onNextChapter: () -> Unit = {
        nextChapterId?.let { menuVisible = false; vm.load(it, restoreProgress = false) }
        Unit
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(if (isNovel) novelTheme(ui.settings.novelTheme).bg else Color.Black),
    ) {
        if (ui.loading) {
            BukaLoadingAnimation(Modifier.align(Alignment.Center))
        } else if (ui.error != null && images.isEmpty() && ui.novel == null) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(ui.error.orEmpty(), color = if (isNovel) novelTheme(ui.settings.novelTheme).text else BukaColors.White, fontSize = BukaTextSizes.Info)
                Spacer(Modifier.height(12.dp))
                Text(
                    "重试",
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(BukaColors.Emphasize)
                        .clickable { vm.load(ui.chapterUuid) }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        } else if (!isNovel) {
            if (ui.settings.readMode == ReadMode.VERT) {
                Box(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(vertScroll)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    onVertTap.value(offset.y, size.height.toFloat())
                                }
                            },
                    ) {
                        images.forEach { url ->
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(url)
                                    .placeholder(R.drawable.l1001)
                                    .error(R.drawable.cbg)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (images.isNotEmpty()) {
                            EndOfChapterCard(
                                ui = ui,
                                onPrev = onPrevChapter,
                                onNext = onNextChapter,
                                onBack = onBack,
                            )
                        }
                    }
                }
            } else {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { offset -> onPagerTap.value(offset.x, size.width.toFloat()) }
                        },
                ) { index ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (index < images.size) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(images[index])
                                    .placeholder(R.drawable.l1001)
                                    .error(R.drawable.cbg)
                                    .build(),
                                contentDescription = "第${index + 1}页",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            EndOfChapterCard(
                                ui = ui,
                                onPrev = onPrevChapter,
                                onNext = onNextChapter,
                                onBack = onBack,
                            )
                        }
                    }
                }
            }
        } else {
            NovelReaderContent(
                ui = ui,
                listState = novelList,
                onTapAt = { x, width -> onPagerTap.value(x, width) },
                onPrevVolume = onPrevChapter,
                onNextVolume = onNextChapter,
                onRetryPage = vm::retryPages,
                onReloadChapter = { vm.load(ui.chapterUuid) },
                prevEnabled = prevChapterId != null,
                nextEnabled = nextChapterId != null,
                onBack = onBack,
            )
        }

        // 页码浮标（关闭菜单时显示）
        if (!menuVisible && !ui.loading && pageCount > 0 && ui.settings.showInfoBar) {
            val novelFg = if (isNovel) novelTheme(ui.settings.novelTheme).text else Color.White
            Text(
                    if (isNovel && ui.novel?.nextPageUrl != null) "已载入 $pageCount 段" else "${pageIndex + 1} / $pageCount",
                color = novelFg.copy(alpha = 0.85f),
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isNovel) Color(0x14000000) else Color(0x88000000))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }

        // 亮度遮罩 + 原版蓝屏护眼
        if (ui.settings.brightness < 0.99f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = (1f - ui.settings.brightness) * 0.75f))
                    .clickable(enabled = false) {},
            )
        }
        if (ui.settings.blueScreen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x3388CCFF))
                    .clickable(enabled = false) {},
            )
        }

        if (showRegionTips) {
            Text(
                if (ui.settings.leftHandMode) "已设为 左手 操作模式：左侧点击下一页" else "已设为 右手 操作模式：右侧点击下一页",
                color = Color.White,
                fontSize = BukaTextSizes.Info,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCC222222))
                    .clickable { showRegionTips = false }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        if (menuVisible) {
            // 菜单覆盖了阅读器的手势层，正文区域需要单独接收点击以收起菜单。
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { menuVisible = false },
            )
            ReaderMenu(
                ui = ui,
                pageIndex = pageIndex,
                pageCount = pageCount,
                onBack = onBack,
                onToggleSetting = { settingVisible = !settingVisible },
                onShowRegionTips = { showRegionTips = true },
                onJumpPage = { idx ->
                    if (isNovel) {
                        scope.launch { runCatching { novelList.animateScrollToItem((idx + 1).coerceIn(0, paragraphs.size)) } }
                    } else if (ui.settings.readMode == ReadMode.VERT) {
                        scope.launch {
                            runCatching {
                                val target = if (images.size <= 1) 0
                                else (vertScroll.maxValue.toFloat() * idx / (images.size - 1)).toInt()
                                vertScroll.animateScrollTo(target.coerceIn(0, vertScroll.maxValue))
                            }
                        }
                    } else {
                        scope.launch {
                            runCatching { pager.scrollToPage(idx.coerceIn(0, (images.size - 1).coerceAtLeast(0))) }
                        }
                    }
                },
                onPrev = onPrevChapter,
                onNext = onNextChapter,
                prevEnabled = prevChapterId != null,
                nextEnabled = nextChapterId != null,
                onUpdate = vm::updateSettings,
                settingVisible = settingVisible,
                onOpenChapters = {
                    if (ui.chapters.isEmpty() && !ui.chaptersLoading) vm.loadChapterList()
                    chapterListVisible = true
                },
            )
        }
        // 阅读器目录抽屉：快速跳转章节
        if (chapterListVisible) {
            ChapterListSheet(
                chapters = ui.chapters,
                loading = ui.chaptersLoading,
                currentUuid = ui.chapterUuid,
                unit = if (isNovel) "卷" else "话",
                onSelect = { uuid ->
                    chapterListVisible = false
                    menuVisible = false
                    if (uuid != ui.chapterUuid) vm.load(uuid, restoreProgress = false)
                },
                onClose = { chapterListVisible = false },
            )
        }
    }
}

/** 阅读器目录抽屉：深色全屏列表，当前章节高亮并自动定位 */
@Composable
private fun ChapterListSheet(
    chapters: List<ChapterItem>,
    loading: Boolean,
    currentUuid: String,
    unit: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit,
) {
    val listState = rememberLazyListState()
    val currentIndex = remember(chapters, currentUuid) { chapters.indexOfFirst { it.uuid == currentUuid } }
    LaunchedEffect(chapters) {
        if (currentIndex > 2) runCatching { listState.scrollToItem(currentIndex - 2) }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF2151518))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "目录" + if (chapters.isNotEmpty()) " · 共 ${chapters.size} $unit" else "",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "收起",
                    color = Color(0xD9FFFFFF),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x26FFFFFF))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            when {
                loading && chapters.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BukaLoadingAnimation()
                }
                chapters.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("暂无章节目录", color = Color(0x99FFFFFF), fontSize = 13.sp)
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                ) {
                    items(chapters, key = { it.uuid }) { ch ->
                        val cur = ch.uuid == currentUuid
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (cur) BukaColors.Emphasize else Color(0x14FFFFFF))
                                .clickable { onSelect(ch.uuid) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                ch.name.ifBlank { "未命名章节" },
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = if (cur) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (cur) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "当前",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x33FFFFFF))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 轻小说阅读配色：0 浅灰 / 1 米黄 / 2 夜间 */
private data class NovelTheme(val bg: Color, val text: Color, val sub: Color)

private fun novelTheme(id: Int): NovelTheme = when (id) {
    1 -> NovelTheme(Color(0xFFF4EBD8), Color(0xFF453A2A), Color(0xFF9A8C74))
    2 -> NovelTheme(Color(0xFF1B1B1D), Color(0xFFBDBDC2), Color(0xFF7C7C82))
    else -> NovelTheme(Color(0xFFE8E8E8), Color(0xFF333333), Color(0xFF8B8B8B))
}

/** 章节结束卡片：上一话 / 下一话 / 返回 */
@Composable
private fun EndOfChapterCard(
    ui: ReaderUiState,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
) {
    val isNovel = ui.kind == ContentKind.NOVEL
    val theme = novelTheme(ui.settings.novelTheme)
    val fg = if (isNovel) theme.text else Color.White
    val sub = if (isNovel) theme.sub else Color(0xFF9A9A9A)
    val ids = ui.chapters.map { it.uuid }
    val idx = ids.indexOf(ui.chapterUuid)
    val prev = (if (isNovel) ui.novel?.prevVolumeId else ui.manga?.prevUuid)?.takeIf { it.isNotBlank() }
        ?: if (idx > 0) ids[idx - 1] else null
    val next = (if (isNovel) ui.novel?.nextVolumeId else ui.manga?.nextUuid)?.takeIf { it.isNotBlank() }
        ?: if (idx >= 0 && idx < ids.lastIndex) ids[idx + 1] else null
    val unit = if (isNovel) "卷" else "话"

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("— 本$unit 已完 —", color = sub, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EndCardButton("上一$unit", enabled = !prev.isNullOrBlank(), fg = fg, onClick = onPrev)
            EndCardButton(
                "下一$unit",
                enabled = !next.isNullOrBlank(),
                fg = fg,
                primary = true,
                onClick = onNext,
            )
        }
        Spacer(Modifier.height(12.dp))
        EndCardButton("返回", enabled = true, fg = fg, onClick = onBack)
    }
}

@Composable
private fun EndCardButton(
    text: String,
    enabled: Boolean,
    fg: Color,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Text(
        text,
        color = if (!enabled) fg.copy(alpha = 0.35f) else if (primary) Color.White else fg,
        fontSize = 14.sp,
        fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(shape)
            .background(
                when {
                    !enabled -> Color(0x14FFFFFF)
                    primary -> BukaColors.Emphasize
                    else -> Color(0x26FFFFFF)
                },
            )
            .then(if (!enabled || primary) Modifier else Modifier.border(1.dp, Color(0x33FFFFFF), shape))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
    )
}

/** 轻小说正文：按主题配色 + 首行缩进 + 阅读进度恢复 */
@Composable
private fun NovelReaderContent(
    ui: ReaderUiState,
    listState: LazyListState,
    onTapAt: (Float, Float) -> Unit,
    onPrevVolume: () -> Unit,
    onNextVolume: () -> Unit,
    onRetryPage: () -> Unit,
    onReloadChapter: () -> Unit,
    prevEnabled: Boolean,
    nextEnabled: Boolean,
    onBack: () -> Unit,
) {
    val novel = ui.novel
    val s = ui.settings
    val theme = novelTheme(s.novelTheme)
    val paragraphs = novel?.paragraphs.orEmpty()
    val tap by rememberUpdatedState(onTapAt)

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(theme.bg)
            .pointerInput(Unit) {
                detectTapGestures { offset -> tap(offset.x, size.width.toFloat()) }
            },
        contentPadding = PaddingValues(
            start = s.margin.dp,
            end = s.margin.dp,
            top = s.margin.dp + 16.dp,
            bottom = 32.dp,
        ),
    ) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    novel?.title?.ifBlank { ui.title }.orEmpty(),
                    color = theme.text,
                    fontSize = (s.fontSize + 4).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    ui.title,
                    color = theme.sub,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .width(32.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(BukaColors.Emphasize),
                )
                Spacer(Modifier.height(18.dp))
            }
        }
        itemsIndexed(paragraphs) { index, para ->
            val text = if (para.startsWith("　") || para.startsWith("\u3000")) para else "\u3000\u3000$para"
            Text(
                text,
                color = theme.text,
                fontSize = s.fontSize.sp,
                lineHeight = s.lineHeight.sp,
                modifier = Modifier.padding(bottom = s.paragraphSpacing.dp),
            )
            if (index in novel?.truncatedAfter.orEmpty()) {
                Text(
                    if (novel?.nextPageUrl != null || index < paragraphs.lastIndex) {
                        "书源此处截断了正文，以下内容可能不连续"
                    } else {
                        "书源此处截断了正文，可尝试重新获取本卷"
                    },
                    color = theme.sub,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
        val loadingMore = novel?.nextPageUrl != null
        if (novel != null && !loadingMore && paragraphs.isEmpty() && novel.imageUrls.isEmpty()) {
            item {
                Text(
                    "本卷暂无正文内容",
                    color = theme.sub,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                )
            }
        }
        if (novel != null) {
            item {
                novel.imageUrls.forEach { url ->
                    AsyncImage(
                        model = novelImageRequest(LocalContext.current, url),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (ui.pageError != null) {
                        Text(ui.pageError, color = theme.sub, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        EndCardButton("重试加载", enabled = true, fg = theme.text, primary = true, onClick = onRetryPage)
                    } else if (loadingMore) {
                        // 长章节后续页加载中：先显示进度提示，加载完成后再展示本卷结束卡片
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            BukaLoadingAnimation(Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("正在加载下一页…", color = theme.sub, fontSize = 12.sp)
                        }
                    } else {
                        if (novel.contentTruncated) {
                            Text(
                                "书源返回的正文有截断，部分内容可能缺失",
                                color = theme.sub,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(12.dp))
                            EndCardButton("重新获取本卷", enabled = true, fg = theme.text, onClick = onReloadChapter)
                            Spacer(Modifier.height(12.dp))
                        }
                        Text(if (novel.contentTruncated) "— 已到书源末尾 —" else "— 本卷已完 —", color = theme.sub, fontSize = 12.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            EndCardButton("上一卷", enabled = prevEnabled, fg = theme.text, onClick = onPrevVolume)
                            EndCardButton(
                                "下一卷",
                                enabled = nextEnabled,
                                fg = theme.text,
                                primary = true,
                                onClick = onNextVolume,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        EndCardButton("返回", enabled = true, fg = theme.text, onClick = onBack)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/** 阅读器菜单：深色半透明顶部栏 + 底部进度/操作栏 + 设置面板 */
@Composable
private fun ReaderMenu(
    ui: ReaderUiState,
    pageIndex: Int,
    pageCount: Int,
    onBack: () -> Unit,
    onToggleSetting: () -> Unit,
    onShowRegionTips: () -> Unit,
    onJumpPage: (Int) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    prevEnabled: Boolean,
    nextEnabled: Boolean,
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
    settingVisible: Boolean,
    onOpenChapters: () -> Unit,
) {
    val isNovel = ui.kind == ContentKind.NOVEL
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xE8151518))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.icon_rm_back),
                        contentDescription = "返回",
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    ui.manga?.chapterTitle?.ifBlank { ui.novel?.title }?.ifBlank { ui.title }.orEmpty(),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "目录",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x26FFFFFF))
                        .clickable(onClick = onOpenChapters)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "操作提醒",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x26FFFFFF))
                        .clickable(onClick = onShowRegionTips)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleSetting),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.icon_rm_setting),
                        contentDescription = "阅读设置",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xE8151518))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                if (pageCount > 1 && ui.settings.showInfoBar) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "阅读进度",
                            color = Color(0xB3FFFFFF),
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${pageIndex + 1} / $pageCount",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Slider(
                        value = (pageIndex + 1).coerceAtMost(pageCount).toFloat(),
                        onValueChange = { onJumpPage(it.toInt().coerceAtLeast(1) - 1) },
                        valueRange = 1f..pageCount.toFloat(),
                        steps = 0,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = BukaColors.Emphasize,
                            inactiveTrackColor = Color(0x3DFFFFFF),
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth().height(28.dp),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "上一${if (isNovel) "卷" else "话"}",
                        color = Color.White.copy(alpha = if (prevEnabled) 1f else 0.35f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(if (prevEnabled) 0x26FFFFFF else 0x12FFFFFF))
                            .clickable(enabled = prevEnabled, onClick = onPrev)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "下一${if (isNovel) "卷" else "话"}",
                        color = Color.White.copy(alpha = if (nextEnabled) 1f else 0.35f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(if (nextEnabled) 0x26FFFFFF else 0x12FFFFFF))
                            .clickable(enabled = nextEnabled, onClick = onNext)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0x26FFFFFF))
                            .clickable { onToggleSetting() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.icon_rm_brightness),
                            contentDescription = "亮度",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0x26FFFFFF))
                            .clickable {
                                onUpdate { s ->
                                    s.copy(readMode = if (s.readMode == ReadMode.VERT) ReadMode.HORZ else ReadMode.VERT)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.icon_rm_rotate),
                            contentDescription = "翻页模式",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        if (settingVisible) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(Color(0xF51C1C20))
                    .verticalScroll(rememberScrollState())
                    .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 26.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x4DFFFFFF)),
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("阅读设置", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "收起",
                        color = Color(0xD9FFFFFF),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x26FFFFFF))
                            .clickable(onClick = onToggleSetting)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (!isNovel) {
                    Text("翻页方式", color = Color(0xB3FFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)) {
                        listOf(
                            ReadMode.HORZ to "左右翻页",
                            ReadMode.VERT to "卷纸模式",
                        ).forEach { (mode, label) ->
                            val active = ui.settings.readMode == mode || (mode == ReadMode.HORZ && ui.settings.readMode == ReadMode.PAGE)
                            Chip(label, active) { onUpdate { it.copy(readMode = mode, vertFlow = false) } }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val isLeft = ui.settings.leftHandMode
                    Chip("左手模式", isLeft) { onUpdate { s -> s.copy(leftHandMode = true) } }
                    Chip("右手模式", !isLeft) { onUpdate { s -> s.copy(leftHandMode = false) } }
                    Chip("蓝屏", ui.settings.blueScreen) { onUpdate { s -> s.copy(blueScreen = !s.blueScreen) } }
                    Chip("显示页码", ui.settings.showInfoBar) { onUpdate { s -> s.copy(showInfoBar = !s.showInfoBar) } }
                }
                Spacer(Modifier.height(8.dp))
                ReaderSlider(
                    label = "亮度",
                    valueText = "${(ui.settings.brightness * 100).toInt()}%",
                    value = ui.settings.brightness,
                    range = 0.2f..1f,
                ) { v -> onUpdate { it.copy(brightness = v) } }
                if (isNovel) {
                    Spacer(Modifier.height(4.dp))
                    Text("阅读背景", color = Color(0xB3FFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)) {
                        listOf(
                            0 to ("浅灰" to Color(0xFFE8E8E8)),
                            1 to ("米黄" to Color(0xFFF4EBD8)),
                            2 to ("夜间" to Color(0xFF1B1B1D)),
                        ).forEach { (id, pair) ->
                            val (label, color) = pair
                            val active = ui.settings.novelTheme == id
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) BukaColors.Emphasize else Color(0x26FFFFFF))
                                    .clickable { onUpdate { it.copy(novelTheme = id) } }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(12.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(color),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    label,
                                    color = Color.White,
                                    fontSize = BukaTextSizes.Info,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                    ReaderSlider(
                        label = "字号",
                        valueText = "${ui.settings.fontSize}sp",
                        value = ui.settings.fontSize.toFloat(),
                        range = 12f..30f,
                    ) { v ->
                        onUpdate { it.copy(fontSize = v.toInt(), lineHeight = (v * 1.55f).toInt()) }
                    }
                    ReaderSlider(
                        label = "行距",
                        valueText = "${ui.settings.lineHeight}sp",
                        value = ui.settings.lineHeight.toFloat(),
                        range = 18f..56f,
                    ) { v -> onUpdate { it.copy(lineHeight = v.toInt()) } }
                    ReaderSlider(
                        label = "段距",
                        valueText = "${ui.settings.paragraphSpacing}dp",
                        value = ui.settings.paragraphSpacing.toFloat(),
                        range = 0f..24f,
                    ) { v -> onUpdate { it.copy(paragraphSpacing = v.toInt()) } }
                    ReaderSlider(
                        label = "页边距",
                        valueText = "${ui.settings.margin}dp",
                        value = ui.settings.margin.toFloat(),
                        range = 12f..40f,
                    ) { v -> onUpdate { it.copy(margin = v.toInt()) } }
                }
            }
        }
    }
}

/** 阅读设置面板里的深色滑杆行：左侧名称 + 右侧数值 */
@Composable
private fun ReaderSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color(0xB3FFFFFF), fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(valueText, color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = BukaColors.Emphasize,
                inactiveTrackColor = Color(0x3DFFFFFF),
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().height(30.dp),
        )
    }
}

/** 哔哩轻小说插图图床要求 Referer，否则 Cloudflare 返回 403 */
private fun novelImageRequest(context: android.content.Context, url: String): ImageRequest =
    ImageRequest.Builder(context)
        .data(url)
        .apply {
            if (url.contains("bilinovel.net") || url.contains("readpai.com")) {
                addHeader("Referer", "https://www.bilinovel.net/")
                addHeader("User-Agent", "Chrome (Android)")
            }
        }
        .placeholder(R.drawable.l1001)
        .error(R.drawable.cbg)
        .build()

@Composable
private fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (active) Color.White else Color(0xD9FFFFFF),
        fontSize = BukaTextSizes.Info,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) BukaColors.Emphasize else Color(0x26FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}
