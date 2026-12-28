package com.buka.reborn.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.buka.reborn.R
import com.buka.reborn.data.local.FavoriteEntity
import com.buka.reborn.data.local.HistoryEntity
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.domain.model.ShelfItem
import com.buka.reborn.domain.model.ShelfSort
import com.buka.reborn.ui.components.*
import com.buka.reborn.ui.theme.BukaColors
import com.buka.reborn.ui.theme.BukaTextSizes

@Composable
fun MainRoute(
    onOpenDetail: (ContentKind, String, String) -> Unit,
    onOpenReader: (ContentKind, String, String, String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenAccount: () -> Unit,
    vm: MainViewModel = hiltViewModel(),
) {
    var splash by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1100)
        splash = false
    }
    if (splash) {
        BukaSplash()
        return
    }

    val ui by vm.ui.collectAsState()
    var bottomTab by rememberSaveable { mutableStateOf(BukaTab.RECOM) }

    BukaBackground {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (bottomTab) {
                    BukaTab.RECOM -> RecomTab(ui, vm, onOpenDetail)
                    BukaTab.FAVOR -> FavorTab(ui, vm, onOpenDetail, onOpenReader, onOpenLogin, onOpenAccount)
                    BukaTab.SEARCH -> SearchTab(ui, vm, onOpenDetail)
                    BukaTab.MORE -> MoreTab(ui, onOpenSettings, onOpenDownloads, onOpenLogin, onOpenAccount)
                }
                if (ui.error != null) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 64.dp, start = 20.dp, end = 20.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BukaColors.DialogBg)
                            .clickable { vm.clearError() }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            ui.error.orEmpty(),
                            color = BukaColors.White,
                            fontSize = BukaTextSizes.Info,
                            maxLines = 2,
                        )
                    }
                }
            }
            BukaBottomBar(bottomTab) { bottomTab = it }
        }
    }
}

/** 品牌启动页：浅灰径向底 + 血轮眼 logo + “剪切漫画” */
@Composable
private fun BukaSplash() {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(listOf(Color(0xFFF6F6F6), Color(0xFFE2E2E2))),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.brand_logo),
                contentDescription = "剪切漫画",
                modifier = Modifier.height(86.dp),
            )
            Spacer(Modifier.width(2.dp))
            Column {
                Text(
                    "剪切漫画",
                    color = Color(0xFF1A1A1A),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    "最受欢迎的漫画应用",
                    color = Color(0xFF8A8A8A),
                    fontSize = 10.sp,
                    letterSpacing = 2.6.sp,
                )
            }
        }
    }
}

/** 首页：顶部分类 + 三列封面网格 */
@Composable
private fun RecomTab(
    ui: MainUiState,
    vm: MainViewModel,
    onOpenDetail: (ContentKind, String, String) -> Unit,
) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf("精彩推荐", "热门连载", "轻小说", "最近更新")
    val headers = listOf("精彩推荐" to "编辑精选", "热门连载" to "人气榜", "轻小说" to "文字之下", "最近更新" to "每日追更")
    val data = listOf(ui.recommend, ui.hot, ui.novels, ui.recent)[section]
    val isNovel = section == 2
    LaunchedEffect(section) { if (data.isEmpty()) vm.loadSection(section) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(BukaColors.Card)) {
            Row(Modifier.fillMaxWidth().height(46.dp)) {
                titles.forEachIndexed { idx, title ->
                    val selected = idx == section
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { section = idx },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            title,
                            color = if (selected) BukaColors.ListTitle else BukaColors.Text,
                            fontSize = if (selected) 15.sp else 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                        )
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 4.dp)
                                .width(20.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (selected) BukaColors.Emphasize else Color.Transparent),
                        )
                    }
                }
            }
            HorizontalDivider(color = BukaColors.Divider)
        }
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(span = { GridItemSpan(3) }) {
                    BukaSectionHeader(headers[section].first, headers[section].second)
                }
                itemsIndexed(data) { _, item ->
                    ShelfCard(item) {
                        onOpenDetail(
                            if (isNovel) ContentKind.NOVEL else ContentKind.COMIC,
                            item.pathWord,
                            item.title,
                        )
                    }
                }
            }
            if (ui.tabLoading && data.isEmpty()) {
                BukaLoadingAnimation(Modifier.align(Alignment.Center))
            }
            if (!ui.tabLoading && data.isEmpty() && ui.error == null) {
                BukaEmptyState("暂无内容", "换个分类看看，或稍后再试", Modifier.align(Alignment.Center))
            }
        }
    }
}

/** 收藏 / 历史 */
@Composable
private fun FavorTab(
    ui: MainUiState,
    vm: MainViewModel,
    onOpenDetail: (ContentKind, String, String) -> Unit,
    onOpenReader: (ContentKind, String, String, String) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    var favorMode by rememberSaveable { mutableStateOf(true) }
    val sort = ShelfSort.from(ui.shelfSort)
    val historyByKey = remember(ui.history) { ui.history.associateBy { it.key } }
    val sortedFavorites = remember(ui.favorites, historyByKey, sort) {
        sortFavorites(ui.favorites, historyByKey, sort)
    }
    // 进入收藏页时自动检查一次更新（内部有 3 分钟节流）
    LaunchedEffect(favorMode) { if (favorMode) vm.checkShelfUpdates() }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(BukaColors.Card)) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .clickable { if (ui.loggedIn) onOpenAccount() else onOpenLogin() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BukaAvatar(url = if (ui.loggedIn) ui.avatar else null, size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (ui.loggedIn) (ui.username ?: "已登录") else "点击登录",
                        color = BukaColors.ListTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(BukaColors.CardAlt)
                        .padding(3.dp),
                ) {
                    listOf(true to "收藏", false to "历史").forEach { (isFav, label) ->
                        val selected = favorMode == isFav
                        Text(
                            label,
                            color = if (selected) BukaColors.Emphasize else BukaColors.Text,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(15.dp))
                                .background(if (selected) BukaColors.Card else Color.Transparent)
                                .clickable { favorMode = isFav }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            if (favorMode) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShelfSort.entries.forEach { option ->
                        val selected = option == sort
                        Text(
                            option.label,
                            color = if (selected) BukaColors.Emphasize else BukaColors.Text,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) BukaColors.EmphasizeSoft else BukaColors.CardAlt)
                                .clickable { vm.setShelfSort(option) }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (ui.checkingUpdates) "检查中…" else "检查更新",
                        color = if (ui.checkingUpdates) BukaColors.Text else BukaColors.Emphasize,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !ui.checkingUpdates) { vm.checkShelfUpdates(force = true) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
            HorizontalDivider(color = BukaColors.Divider)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (favorMode) {
                items(sortedFavorites, key = { it.key }) { fav ->
                    val hist = historyByKey[fav.key]
                    val readName = hist?.chapterName.orEmpty()
                    val hasUpdate = favoriteHasUpdate(fav, hist)
                    val kindLabel = if (ContentKind.from(fav.kind) == ContentKind.NOVEL) "轻小说" else "漫画"
                    val latest = fav.lastChapter
                    // 第 1 行：阅读位置（历史看到哪里）；第 2 行：有更新时才显示最新章节
                    val readLine = when {
                        readName.isNotBlank() -> "看到 $readName"
                        latest.isNotBlank() -> "未读"
                        else -> "已收藏 · $kindLabel"
                    }
                    val updateLine = when {
                        latest.isBlank() -> ""
                        hasUpdate -> "更新至 $latest"
                        readName.isBlank() -> "更新至 $latest"
                        else -> ""
                    }
                    FavoriteRow(
                        title = fav.title,
                        cover = fav.cover,
                        readLine = readLine,
                        readHighlighted = readName.isNotBlank(),
                        updateLine = updateLine,
                        hasUpdate = hasUpdate,
                        onClick = { onOpenDetail(ContentKind.from(fav.kind), fav.pathWord, fav.title) },
                    )
                }
                if (ui.favorites.isEmpty()) {
                    item { BukaEmptyState("还没有收藏的作品", "在作品详情页点「收藏」就会出现在这里") }
                }
            } else {
                items(ui.history, key = { it.key }) { hist ->
                    val kindLabel = if (ContentKind.from(hist.kind) == ContentKind.NOVEL) "轻小说" else "漫画"
                    FavoriteRow(
                        title = hist.title,
                        cover = hist.cover,
                        readLine = "看到 ${hist.chapterName.ifBlank { "第1话" }}",
                        readHighlighted = true,
                        updateLine = kindLabel,
                        onClick = {
                            if (hist.chapterUuid.isNotBlank()) {
                                onOpenReader(ContentKind.from(hist.kind), hist.pathWord, hist.chapterUuid, hist.title)
                            } else {
                                onOpenDetail(ContentKind.from(hist.kind), hist.pathWord, hist.title)
                            }
                        },
                    )
                }
                if (ui.history.isEmpty()) {
                    item { BukaEmptyState("暂无阅读历史", "最近看过的作品会记录在这里") }
                }
            }
        }
        ui.updateMessage?.let { msg ->
            Box(
                Modifier
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BukaColors.DialogBg)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(msg, color = BukaColors.White, fontSize = BukaTextSizes.Info)
            }
        }
    }
}

/** 书架排序：默认更新时间（作品更新时间，未知时回退到收藏时间） */
private fun sortFavorites(
    favorites: List<FavoriteEntity>,
    history: Map<String, HistoryEntity>,
    sort: ShelfSort,
): List<FavoriteEntity> {
    fun updateKey(f: FavoriteEntity) = if (f.updateAt > 0) f.updateAt else f.addedAt
    return when (sort) {
        ShelfSort.UPDATED -> favorites.sortedWith(
            compareByDescending<FavoriteEntity> { updateKey(it) }
                .thenByDescending { it.addedAt }
                .thenBy { it.title },
        )
        ShelfSort.READ -> favorites.sortedWith(
            compareByDescending<FavoriteEntity> { history[it.key]?.updatedAt ?: 0L }
                .thenByDescending { updateKey(it) }
                .thenBy { it.title },
        )
        ShelfSort.NAME -> {
            val collator = java.text.Collator.getInstance(java.util.Locale.CHINA)
            favorites.sortedWith { a, b -> collator.compare(a.title, b.title) }
        }
    }
}

/** 是否有新章节：优先比较最新章节 uuid，否则比较章节名 */
private fun favoriteHasUpdate(fav: FavoriteEntity, hist: HistoryEntity?): Boolean {
    if (hist == null) return false
    val latestUuid = fav.lastChapterUuid.trim()
    val readUuid = hist.chapterUuid.trim()
    if (latestUuid.isNotEmpty() && readUuid.isNotEmpty()) return latestUuid != readUuid
    val latest = fav.lastChapter.trim()
    val read = hist.chapterName.trim()
    return latest.isNotEmpty() && read.isNotEmpty() && latest != read
}

@Composable
private fun FavoriteRow(
    title: String,
    cover: String,
    readLine: String,
    readHighlighted: Boolean = false,
    updateLine: String = "",
    hasUpdate: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BukaColors.Card)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            BukaCover(cover, 52.dp, 70.dp)
            // 有更新：封面右上角一颗小红点（白环托底，不抢文字）
            if (hasUpdate) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(BukaColors.Card)
                        .padding(1.5.dp)
                        .clip(CircleShape)
                        .background(BukaColors.Emphasize),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = BukaColors.ListTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                readLine,
                color = if (readHighlighted) BukaColors.ListTitle.copy(alpha = 0.82f) else BukaColors.Text,
                fontSize = BukaTextSizes.Info,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (updateLine.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    updateLine,
                    color = if (hasUpdate) BukaColors.Emphasize else BukaColors.Text,
                    fontSize = BukaTextSizes.Small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = BukaColors.Text,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** 搜索：圆角胶囊输入框 + 分类筛选 + 三列结果网格 */
@Composable
private fun SearchTab(
    ui: MainUiState,
    vm: MainViewModel,
    onOpenDetail: (ContentKind, String, String) -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val doSearch = {
        keyboard?.hide()
        focus.clearFocus()
        vm.search(ui.searchKind, input)
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            Text(
                "搜索",
                color = BukaColors.ListTitle,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(21.dp))
                    .background(BukaColors.CardAlt)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = BukaColors.Text,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f)) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = BukaColors.ListTitle,
                            fontSize = 14.sp,
                        ),
                        modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.CenterVertically),
                        decorationBox = { inner ->
                            if (input.isEmpty()) {
                                Text("输入漫画或轻小说名称", color = BukaColors.Text, fontSize = 14.sp)
                            }
                            inner()
                        },
                    )
                }
                if (input.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = BukaColors.Text,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { input = ""; vm.search(ui.searchKind, "") },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(21.dp))
                    .background(BukaColors.Emphasize)
                    .clickable { doSearch() }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("搜索", color = BukaColors.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(ContentKind.COMIC to "漫画", ContentKind.NOVEL to "轻小说").forEach { (kind, label) ->
                val selected = ui.searchKind == kind
                Text(
                    label,
                    color = if (selected) BukaColors.Emphasize else BukaColors.Text,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) BukaColors.EmphasizeSoft else BukaColors.Card)
                        .clickable { vm.setSearchKind(kind) }
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (ui.query.isBlank()) {
                    item(span = { GridItemSpan(3) }) {
                        BukaSectionHeader("热门搜索", "漫画 · 轻小说")
                    }
                    items(listOf("热血", "恋爱", "奇幻", "悬疑", "校园", "轻小说", "完结", "连载")) { kw ->
                        Text(
                            kw,
                            color = BukaColors.ListTitle,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(BukaColors.Card)
                                .clickable { input = kw; vm.search(ui.searchKind, kw) }
                                .padding(vertical = 10.dp),
                        )
                    }
                } else {
                    items(ui.searchResults) { item ->
                        ShelfCard(item) {
                            onOpenDetail(ui.searchKind, item.pathWord, item.title)
                        }
                    }
                }
            }
            if (ui.tabLoading) BukaLoadingAnimation(Modifier.align(Alignment.Center))
        }
    }
}

/** 更多：分组圆角卡片 */
@Composable
private fun MoreTab(
    ui: MainUiState,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BukaTopBar("更多")
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    Text(
                        "通用",
                        color = BukaColors.Text,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                    )
                    MoreGroup(
                        listOf(
                            MoreRow("软件设置", R.drawable.setting_m) { onOpenSettings() },
                        ),
                    )
                }
            }
            item {
                Column {
                    Text(
                        "我的",
                        color = BukaColors.Text,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                    )
                    MoreGroup(
                        listOf(
                            MoreRow(
                                if (ui.loggedIn) "个人中心 · ${ui.username ?: "已登录"}" else "个人中心",
                                R.drawable.user_m,
                            ) { if (ui.loggedIn) onOpenAccount() else onOpenLogin() },
                            MoreRow("下载管理", R.drawable.download_m, ui.downloads.size.takeIf { it > 0 }?.toString()) {
                                onOpenDownloads()
                            },
                            MoreRow("本地漫画", R.drawable.checkdl_m) { onOpenDownloads() },
                        ),
                    )
                }
            }
            item { BrandFooter() }
        }
    }
}

/** 更多页底部品牌区 */
@Composable
private fun BrandFooter() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.brand_logo),
            contentDescription = "剪切漫画",
            modifier = Modifier.height(50.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "剪切漫画 v${com.buka.reborn.BuildConfig.VERSION_NAME}",
            color = BukaColors.ListTitle,
            fontSize = BukaTextSizes.Info,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(2.dp))
        Text("仅漫画与轻小说", color = BukaColors.Text, fontSize = BukaTextSizes.Small)
    }
}

private data class MoreRow(
    val label: String,
    val icon: Int,
    val badge: String? = null,
    val onClick: () -> Unit,
)

@Composable
private fun MoreGroup(rows: List<MoreRow>) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BukaColors.Card),
    ) {
        rows.forEachIndexed { idx, row ->
            Box(Modifier.fillMaxWidth().height(52.dp).clickable(onClick = row.onClick)) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(row.icon),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        row.label,
                        color = BukaColors.ListTitle,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (row.badge != null) {
                        Text(
                            row.badge,
                            color = BukaColors.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(BukaColors.Emphasize)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        Icons.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = BukaColors.Text,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (idx != rows.lastIndex) {
                    HorizontalDivider(
                        color = BukaColors.Divider,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(start = 52.dp),
                    )
                }
            }
        }
    }
}
