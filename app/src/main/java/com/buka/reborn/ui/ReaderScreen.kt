package com.buka.reborn.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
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
    val pager = rememberPagerState(initialPage = 0, pageCount = { (images.size + endCardCount).coerceAtLeast(1) })
    val vertScroll = rememberScrollState()
    val novelList = rememberLazyListState()
    val paragraphs = ui.novel?.paragraphs.orEmpty()

    // 当前页码（漫画横向 = pager；漫画卷纸 = 滚动位置估算；轻小说 = 首段位置）
    val vertPage by remember(images) {
        derivedStateOf {
            if (images.isEmpty() || vertScroll.maxValue <= 0) 0
            else (vertScroll.value * images.size / vertScroll.maxValue).coerceIn(0, images.size - 1)
        }
    }
    val novelPage by remember(paragraphs) {
        derivedStateOf { (novelList.firstVisibleItemIndex - 1).coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0)) }
    }
    val pageCount = if (isNovel) paragraphs.size else images.size
    val pageIndex = when {
        isNovel -> novelPage
        ui.settings.readMode == ReadMode.VERT -> vertPage
        else -> pager.currentPage.coerceIn(0, (images.size - 1).coerceAtLeast(0))
    }

    // 恢复上次阅读位置（换章后重置）
    var restoredFor by remember { mutableStateOf("") }
    LaunchedEffect(ui.chapterUuid, ui.restorePage, images, paragraphs) {
        if (restoredFor == ui.chapterUuid) return@LaunchedEffect
        val restore = ui.restorePage
        if (isNovel) {
            if (paragraphs.isNotEmpty()) {
                restoredFor = ui.chapterUuid
                if (restore > 0) novelList.scrollToItem((restore + 1).coerceAtMost(paragraphs.size))
            }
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
    LaunchedEffect(menuVisible) { if (!menuVisible) settingVisible = false }

    // 阅读进度保存（VM 内做了 400ms 防抖）
    LaunchedEffect(pageIndex, pageCount, ui.chapterUuid) {
        if (pageCount > 0 && !ui.loading) vm.saveProgress(pageIndex)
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
            scope.launch { runCatching { novelList.animateScrollToItem((novelList.firstVisibleItemIndex + 12).coerceAtMost(paragraphs.size)) } }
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
            scope.launch { runCatching { novelList.animateScrollToItem((novelList.firstVisibleItemIndex - 12).coerceAtLeast(0)) } }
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

    val onPrevChapter = {
        val prev = if (isNovel) ui.novel?.prevVolumeId else ui.manga?.prevUuid
        if (!prev.isNullOrBlank()) vm.load(prev)
    }
    val onNextChapter = {
        val next = if (isNovel) ui.novel?.nextVolumeId else ui.manga?.nextUuid
        if (!next.isNullOrBlank()) vm.load(next)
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
                Text(ui.error.orEmpty(), color = BukaColors.White, fontSize = BukaTextSizes.Info)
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
                onBack = onBack,
            )
        }

        // 页码浮标（关闭菜单时显示）
        if (!menuVisible && !ui.loading && pageCount > 0 && ui.settings.showInfoBar) {
            val novelFg = if (isNovel) novelTheme(ui.settings.novelTheme).text else Color.White
            Text(
                "${pageIndex + 1} / $pageCount",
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
                onUpdate = vm::updateSettings,
                settingVisible = settingVisible,
            )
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
    val prev = if (isNovel) ui.novel?.prevVolumeId else ui.manga?.prevUuid
    val next = if (isNovel) ui.novel?.nextVolumeId else ui.manga?.nextUuid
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
    Text(
        text,
        color = if (!enabled) fg.copy(alpha = 0.35f) else if (primary) Color.White else fg,
        fontSize = 14.sp,
        fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                when {
                    !enabled -> Color(0x22FFFFFF)
                    primary -> BukaColors.Emphasize
                    else -> Color(0x33FFFFFF)
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 9.dp),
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
        itemsIndexed(paragraphs) { _, para ->
            val text = if (para.startsWith("　") || para.startsWith("\u3000")) para else "\u3000\u3000$para"
            Text(
                text,
                color = theme.text,
                fontSize = s.fontSize.sp,
                lineHeight = s.lineHeight.sp,
                modifier = Modifier.padding(bottom = s.paragraphSpacing.dp),
            )
        }
        if (novel != null && paragraphs.isEmpty()) {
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
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(url)
                            .placeholder(R.drawable.l1001)
                            .error(R.drawable.cbg)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("— 本卷已完 —", color = theme.sub, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        EndCardButton("上一卷", enabled = !novel.prevVolumeId.isNullOrBlank(), fg = theme.text, onClick = onPrevVolume)
                        EndCardButton(
                            "下一卷",
                            enabled = !novel.nextVolumeId.isNullOrBlank(),
                            fg = theme.text,
                            primary = true,
                            onClick = onNextVolume,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    EndCardButton("返回", enabled = true, fg = theme.text, onClick = onBack)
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
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
    settingVisible: Boolean,
) {
    val isNovel = ui.kind == ContentKind.NOVEL
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xE61A1A1A))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.icon_rm_back),
                    contentDescription = "返回",
                    modifier = Modifier.clickable(onClick = onBack).size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    ui.manga?.chapterTitle?.ifBlank { ui.novel?.title }?.ifBlank { ui.title }.orEmpty(),
                    color = Color.White,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "操作提醒",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onShowRegionTips)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Spacer(Modifier.width(2.dp))
                Image(
                    painter = painterResource(R.drawable.icon_rm_setting),
                    contentDescription = "阅读设置",
                    modifier = Modifier.clickable(onClick = onToggleSetting).size(28.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xE61A1A1A))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                if (pageCount > 1 && ui.settings.showInfoBar) {
                    Text(
                        "${pageIndex + 1} / $pageCount",
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.End),
                    )
                    Slider(
                        value = (pageIndex + 1).coerceAtMost(pageCount).toFloat(),
                        onValueChange = { onJumpPage(it.toInt().coerceAtLeast(1) - 1) },
                        valueRange = 1f..pageCount.toFloat(),
                        steps = 0,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = BukaColors.Emphasize,
                            inactiveTrackColor = Color(0x44FFFFFF),
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth().height(24.dp),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "上一${if (isNovel) "卷" else "话"}",
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onPrev)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "下一${if (isNovel) "卷" else "话"}",
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onNext)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Image(
                        painter = painterResource(R.drawable.icon_rm_brightness),
                        contentDescription = "亮度",
                        modifier = Modifier
                            .clickable { onToggleSetting() }
                            .padding(6.dp)
                            .size(24.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Image(
                        painter = painterResource(R.drawable.icon_rm_rotate),
                        contentDescription = "翻页模式",
                        modifier = Modifier
                            .clickable {
                                onUpdate { s ->
                                    s.copy(readMode = if (s.readMode == ReadMode.VERT) ReadMode.HORZ else ReadMode.VERT)
                                }
                            }
                            .padding(6.dp)
                            .size(24.dp),
                    )
                }
            }
        }
        if (settingVisible) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(Color(0xF21A1A1A))
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("阅读设置", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "收起",
                        color = BukaColors.Text,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleSetting)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (!isNovel) {
                    Text("翻页方式", color = Color.White, fontSize = BukaTextSizes.ItemTitle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                        listOf(
                            ReadMode.HORZ to "左右翻页",
                            ReadMode.VERT to "卷纸模式",
                        ).forEach { (mode, label) ->
                            val active = ui.settings.readMode == mode || (mode == ReadMode.HORZ && ui.settings.readMode == ReadMode.PAGE)
                            Chip(label, active) { onUpdate { it.copy(readMode = mode, vertFlow = false) } }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    val isLeft = ui.settings.leftHandMode
                    if (isNovel) {
                        Chip("左手模式", isLeft) { onUpdate { s -> s.copy(leftHandMode = true) } }
                        Chip("右手模式", !isLeft) { onUpdate { s -> s.copy(leftHandMode = false) } }
                    } else {
                        Chip("左手模式", isLeft) { onUpdate { s -> s.copy(leftHandMode = true) } }
                        Chip("右手模式", !isLeft) { onUpdate { s -> s.copy(leftHandMode = false) } }
                    }
                    Chip("蓝屏", ui.settings.blueScreen) { onUpdate { s -> s.copy(blueScreen = !s.blueScreen) } }
                    Chip("显示页码", ui.settings.showInfoBar) { onUpdate { s -> s.copy(showInfoBar = !s.showInfoBar) } }
                }
                val sliderColors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = BukaColors.Emphasize,
                    inactiveTrackColor = Color(0x44FFFFFF),
                )
                Text("亮度 ${(ui.settings.brightness * 100).toInt()}%", color = Color.White, fontSize = BukaTextSizes.Info)
                Slider(
                    value = ui.settings.brightness,
                    onValueChange = { v -> onUpdate { it.copy(brightness = v) } },
                    valueRange = 0.2f..1f,
                    colors = sliderColors,
                )
                if (isNovel) {
                    Text("阅读背景", color = Color.White, fontSize = BukaTextSizes.ItemTitle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                        listOf(
                            0 to ("浅灰" to Color(0xFFE8E8E8)),
                            1 to ("米黄" to Color(0xFFF4EBD8)),
                            2 to ("夜间" to Color(0xFF1B1B1D)),
                        ).forEach { (id, pair) ->
                            val (label, color) = pair
                            val active = ui.settings.novelTheme == id
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) BukaColors.Emphasize else Color(0x33FFFFFF))
                                    .clickable { onUpdate { it.copy(novelTheme = id) } }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(12.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(color),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(label, color = if (active) Color.White else BukaColors.Text, fontSize = BukaTextSizes.Info)
                            }
                        }
                    }
                    Text("字号 ${ui.settings.fontSize}sp", color = Color.White, fontSize = BukaTextSizes.Info)
                    Slider(
                        value = ui.settings.fontSize.toFloat(),
                        onValueChange = { v ->
                            onUpdate { it.copy(fontSize = v.toInt(), lineHeight = (v * 1.55f).toInt()) }
                        },
                        valueRange = 12f..30f,
                        colors = sliderColors,
                    )
                    Text("行距 ${ui.settings.lineHeight}sp", color = Color.White, fontSize = BukaTextSizes.Info)
                    Slider(
                        value = ui.settings.lineHeight.toFloat(),
                        onValueChange = { v -> onUpdate { it.copy(lineHeight = v.toInt()) } },
                        valueRange = 18f..56f,
                        colors = sliderColors,
                    )
                    Text("段距 ${ui.settings.paragraphSpacing}dp", color = Color.White, fontSize = BukaTextSizes.Info)
                    Slider(
                        value = ui.settings.paragraphSpacing.toFloat(),
                        onValueChange = { v -> onUpdate { it.copy(paragraphSpacing = v.toInt()) } },
                        valueRange = 0f..24f,
                        colors = sliderColors,
                    )
                    Text("页边距 ${ui.settings.margin}dp", color = Color.White, fontSize = BukaTextSizes.Info)
                    Slider(
                        value = ui.settings.margin.toFloat(),
                        onValueChange = { v -> onUpdate { it.copy(margin = v.toInt()) } },
                        valueRange = 12f..40f,
                        colors = sliderColors,
                    )
                }
            }
        }
    }
}

@Composable
private fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (active) Color.White else BukaColors.Text,
        fontSize = BukaTextSizes.Info,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) BukaColors.Emphasize else Color(0x33FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}
