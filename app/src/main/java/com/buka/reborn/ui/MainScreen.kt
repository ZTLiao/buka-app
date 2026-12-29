package com.buka.reborn.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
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
import com.buka.reborn.domain.model.SearchOrder
import com.buka.reborn.domain.model.SearchStatus
import com.buka.reborn.domain.model.ShelfItem
import com.buka.reborn.domain.model.ShelfSort
import com.buka.reborn.domain.model.ThemeItem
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
    onOpenRank: () -> Unit,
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
                    BukaTab.RECOM -> RecomTab(ui, vm, onOpenDetail, onOpenRank)
                    BukaTab.FAVOR -> FavorTab(ui, vm, onOpenDetail, onOpenReader, onOpenLogin, onOpenAccount)
                    BukaTab.SEARCH -> SearchTab(ui, vm, onOpenDetail)
                    BukaTab.MORE -> MoreTab(ui, onOpenSettings, onOpenDownloads, onOpenLogin, onOpenAccount)
                }
                if (ui.error != null) {
                    BukaToast(
                        message = ui.error.orEmpty(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp, start = 20.dp, end = 20.dp),
                        onClick = { vm.clearError() },
                    )
                }
            }
            BukaBottomBar(bottomTab) { bottomTab = it }
        }
    }
}

/** 品牌启动页：暖灰径向底 + 血轮眼 logo + “剪切漫画”，轻微淡入缩放 */
@Composable
private fun BukaSplash() {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(listOf(BukaColors.Card, BukaColors.CardAlt)),
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visibleState = state,
            enter = fadeIn(tween(420)) + scaleIn(tween(420), initialScale = 0.9f),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.brand_logo),
                    contentDescription = "剪切漫画",
                    modifier = Modifier.height(88.dp),
                )
                Spacer(Modifier.width(4.dp))
                Column {
                    Text(
                        "剪切漫画",
                        color = BukaColors.ListTitle,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "最受欢迎的漫画应用",
                        color = BukaColors.Text,
                        fontSize = 10.sp,
                        letterSpacing = 2.6.sp,
                    )
                }
            }
        }
    }
}

/** 首页：顶部分类 + 三列封面网格 + 骨架屏 + 回到顶部 */
@Composable
private fun RecomTab(
    ui: MainUiState,
    vm: MainViewModel,
    onOpenDetail: (ContentKind, String, String) -> Unit,
    onOpenRank: () -> Unit,
) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    // 最近更新：全部分类是否展开
    var themesExpanded by rememberSaveable { mutableStateOf(false) }
    // 顶部 4 个 section：精彩推荐 / 热门连载 / 轻小说 / 最近更新（已移除多余的「榜单」tab）
    val titles = listOf("精彩推荐", "热门连载", "轻小说", "最近更新")
    val headers = listOf(
        "精彩推荐" to "编辑精选",
        "热门连载" to "人气榜",
        "轻小说" to "文字之下",
        "最近更新" to "每日追更",
    )
    // section → 对应数据源（与 MainViewModel 内部编号一致：0 推荐 / 1 热门连载 / 2 轻小说 / 3 最近更新）
    val data: List<ShelfItem> = when (section) {
        0 -> ui.recommend
        1 -> ui.hot
        2 -> ui.novels
        else -> ui.recent
    }
    val isNovel = section == 2
    // 每个 section 独立保存滚动位置，切换回来不串位
    val gridStates = remember { mutableStateMapOf<Int, LazyGridState>() }
    val gridState = gridStates.getOrPut(section) { LazyGridState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(section) {
        if (data.isEmpty()) vm.loadSection(section)
        // 进入「最近更新」时懒加载题材列表，供题材筛选使用
        if (section == 3) vm.ensureComicThemes()
    }
    // 切换题材后列表刷新，回到顶部
    LaunchedEffect(section, ui.recentTheme) {
        if (section == 3) gridState.scrollToItem(0)
    }
    // 滚动到底部附近自动加载下一页（读实时 layoutInfo，避免闭包捕获旧的 rows）
    LaunchedEffect(gridState, section) {
        snapshotFlow<Pair<Int, Int>> {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (last, total) ->
                if (total > 1 && last >= total - 4) vm.loadMoreSection(section)
            }
    }
    val showTop by remember { derivedStateOf { gridState.firstVisibleItemIndex > 12 } }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(BukaColors.Card)) {
            Row(Modifier.fillMaxWidth().height(48.dp)) {
                titles.forEachIndexed { idx, title ->
                    val selected = idx == section
                    val color by animateColorAsState(
                        targetValue = if (selected) BukaColors.ListTitle else BukaColors.Text,
                        label = "homeTabColor",
                    )
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (selected) 20.dp else 0.dp,
                        label = "homeTabIndicator",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable {
                                if (selected) {
                                    // 再次点击当前分类：回到顶部
                                    scope.launch { gridState.animateScrollToItem(0) }
                                } else {
                                    section = idx
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                title,
                                color = color,
                                fontSize = if (selected) 16.sp else 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier
                                    .width(indicatorWidth)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(BukaColors.Emphasize),
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = BukaColors.Divider, thickness = 0.5.dp)
        }
        Box(Modifier.fillMaxSize()) {
            val rows = data
            val sectionLoading = ui.sectionLoading[section] == true
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(span = { GridItemSpan(3) }) {
                    // 「热门连载」即人气榜，右侧可进入完整排行榜
                    val rankAction: (@Composable () -> Unit)? = if (section == 1) {
                        {
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(BukaColors.EmphasizeSoft)
                                    .clickable { onOpenRank() }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "完整榜单",
                                    color = BukaColors.Emphasize,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Icon(
                                    Icons.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = BukaColors.Emphasize,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    } else null
                    val sectionSubtitle = if (section == 3) {
                        ui.recentTheme
                            ?.let { pw -> ui.comicThemes.firstOrNull { it.pathWord == pw }?.name }
                            ?.let { "分类：$it" }
                            ?: "每日追更"
                    } else {
                        headers[section].second
                    }
                    BukaSectionHeader(headers[section].first, sectionSubtitle, action = rankAction)
                }
                // 「最近更新」多分类筛选面板（对齐拷贝漫画最近更新的全部题材分类）
                if (section == 3 && ui.comicThemes.isNotEmpty()) {
                    item(span = { GridItemSpan(3) }) {
                        RecentCategoryPanel(
                            themes = ui.comicThemes,
                            selected = ui.recentTheme,
                            expanded = themesExpanded,
                            onToggleExpand = { themesExpanded = !themesExpanded },
                            onSelect = { theme ->
                                themesExpanded = false
                                vm.setRecentTheme(theme)
                            },
                        )
                    }
                }
                if (sectionLoading && rows.isEmpty()) {
                    // 首次加载：三列骨架屏，避免大片空白
                    items(9) { HomeSkeletonCard() }
                }
                itemsIndexed(rows) { _, item ->
                    ShelfCard(item) {
                        onOpenDetail(
                            if (isNovel) ContentKind.NOVEL else ContentKind.COMIC,
                            item.pathWord,
                            item.title,
                        )
                    }
                }
                if (rows.isNotEmpty()) {
                    item(span = { GridItemSpan(3) }) {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                ui.sectionLoadingMore[section] == true -> BukaLoadingAnimation()
                                ui.sectionEndReached[section] == true -> Text(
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
            if (!sectionLoading && rows.isEmpty() && ui.error != null) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BukaEmptyState("加载失败", ui.error.orEmpty())
                    BukaSecondaryButton("重试", Modifier.width(128.dp)) { vm.loadSection(section, force = true) }
                }
            }
            if (!sectionLoading && rows.isEmpty() && ui.error == null) {
                BukaEmptyState(
                    title = "暂无内容",
                    subtitle = "换个分类看看，或稍后再试",
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            BukaScrollToTopButton(
                visible = showTop && rows.isNotEmpty(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 20.dp),
                onClick = { scope.launch { gridState.animateScrollToItem(0) } },
            )
        }
    }
}

/** 首页 / 搜索结果骨架卡片 */
@Composable
private fun HomeSkeletonCard() {
    Column(Modifier.fillMaxWidth()) {
        BukaSkeleton(
            modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f),
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(Modifier.height(9.dp))
        BukaSkeleton(
            modifier = Modifier.fillMaxWidth(0.85f).height(12.dp),
            shape = RoundedCornerShape(6.dp),
        )
        Spacer(Modifier.height(7.dp))
        BukaSkeleton(
            modifier = Modifier.fillMaxWidth(0.55f).height(10.dp),
            shape = RoundedCornerShape(5.dp),
        )
    }
}

/**
 * 最近更新 · 多分类筛选面板：
 * 展示拷贝漫画全部题材分类（/theme/comic/count，约 72 个）；默认 3 行预览，可展开全部分类。
 */
@Composable
private fun RecentCategoryPanel(
    themes: List<ThemeItem>,
    selected: String?,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val columns = 4
    val previewCount = columns * 3
    val all = remember(themes) { listOf(ThemeItem(name = "全部", pathWord = "")) + themes }
    val visible = remember(all, selected, expanded) {
        if (expanded) {
            all
        } else {
            val base = all.take(previewCount)
            val selectedItem = all.firstOrNull { it.pathWord == (selected ?: "") }
            if (selectedItem != null && selectedItem !in base) {
                base.take(previewCount - 1) + selectedItem
            } else {
                base
            }
        }
    }
    val currentName = themes.firstOrNull { it.pathWord == selected }?.name
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 4.dp)
            .shadow(1.dp, RoundedCornerShape(16.dp), ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
            .clip(RoundedCornerShape(16.dp))
            .background(BukaColors.Card)
            .padding(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "题材分类",
                color = BukaColors.ListTitle,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (selected == null) "全部 · ${themes.size} 个" else "当前：${currentName ?: "全部"}",
                color = if (selected == null) BukaColors.Text else BukaColors.Emphasize,
                fontSize = 11.sp,
                fontWeight = if (selected == null) FontWeight.Normal else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        visible.chunked(columns).forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { t ->
                    val isAll = t.pathWord.isEmpty()
                    val isSelected = if (isAll) selected == null else selected == t.pathWord
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) BukaColors.Emphasize else BukaColors.CardAlt,
                        label = "themeChipBg",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(bg)
                            .clickable { onSelect(if (isAll) null else t.pathWord) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            t.name,
                            color = if (isSelected) BukaColors.White else BukaColors.ListTitle,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (all.size > previewCount) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleExpand)
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (expanded) "收起分类" else "展开全部分类（${themes.size}）",
                    color = BukaColors.Emphasize,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.width(2.dp))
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
    var filter by rememberSaveable { mutableStateOf(ShelfFilter.ALL) }
    var manageMode by rememberSaveable { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf(emptySet<String>()) }
    var groupFilter by rememberSaveable { mutableStateOf(GROUP_ALL) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var groupDialogTarget by remember { mutableStateOf("") }
    var groupDialogInput by remember { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    var groupMenu by remember { mutableStateOf(false) }
    val sort = ShelfSort.from(ui.shelfSort)
    val historyByKey = remember(ui.history) { ui.history.associateBy { it.key } }
    val sortedFavorites = remember(ui.favorites, historyByKey, sort) {
        sortFavorites(ui.favorites, historyByKey, sort)
    }
    // 每个收藏的已读 / 未读 / 有更新状态
    val stateByKey = remember(sortedFavorites, historyByKey) {
        sortedFavorites.associate { it.key to shelfReadState(it, historyByKey[it.key]) }
    }
    val filterCounts = remember(stateByKey) {
        mapOf(
            ShelfFilter.ALL to stateByKey.size,
            ShelfFilter.UNREAD to stateByKey.values.count { it == ShelfReadState.UNREAD },
            ShelfFilter.READ to stateByKey.values.count { it == ShelfReadState.READ },
            ShelfFilter.UPDATED to stateByKey.values.count { it == ShelfReadState.UPDATED },
        )
    }
    val shownFavorites = remember(sortedFavorites, stateByKey, filter) {
        if (filter == ShelfFilter.ALL) {
            sortedFavorites
        } else {
            sortedFavorites.filter { fav ->
                val st = stateByKey[fav.key] ?: ShelfReadState.UNREAD
                when (filter) {
                    ShelfFilter.UNREAD -> st == ShelfReadState.UNREAD
                    ShelfFilter.READ -> st == ShelfReadState.READ
                    ShelfFilter.UPDATED -> st == ShelfReadState.UPDATED
                    else -> true
                }
            }
        }
    }
    // 书架分组：自定义分组 + 收藏里出现但尚未登记的分组
    val groupNames = remember(ui.shelfGroups, ui.favorites) {
        (ui.shelfGroups + ui.favorites.map { it.groupName }.filter { it.isNotBlank() }).distinct()
    }
    val groupedFavorites = remember(shownFavorites, groupFilter) {
        when (groupFilter) {
            GROUP_ALL -> shownFavorites
            "" -> shownFavorites.filter { it.groupName.isBlank() }
            else -> shownFavorites.filter { it.groupName == groupFilter }
        }
    }
    // 进入收藏页时自动检查一次更新（内部有 3 分钟节流）
    LaunchedEffect(favorMode) {
        if (favorMode) vm.checkShelfUpdates()
    }
    val currentKeys = if (favorMode) groupedFavorites.map { it.key }.toSet() else ui.history.map { it.key }.toSet()
    val activeSelected = selectedKeys.intersect(currentKeys)

    Column(Modifier.fillMaxSize()) {
        // ===== 顶部：极简留白头部（纯色底，无彩色渐变与花哨胶囊） =====
        Column(
            Modifier
                .fillMaxWidth()
                .background(BukaColors.Bg)
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { if (ui.loggedIn) onOpenAccount() else onOpenLogin() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BukaAvatar(url = if (ui.loggedIn) ui.avatar else null, size = 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (ui.loggedIn) (ui.username?.takeIf { it.isNotBlank() } ?: "已登录") else "点击登录",
                            color = BukaColors.ListTitle,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            when {
                                favorMode && ui.loggedIn -> "${ui.favorites.size} 部收藏 · 云端已同步"
                                favorMode -> "登录账号同步收藏与追更"
                                else -> "${ui.history.size} 条阅读记录"
                            },
                            color = BukaColors.Text,
                            fontSize = BukaTextSizes.Info,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // 收藏 / 历史：轻量分段
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(BukaColors.CardAlt)
                        .padding(2.dp),
                ) {
                    listOf(true to "收藏", false to "历史").forEach { (isFav, label) ->
                        val selected = favorMode == isFav
                        Text(
                            label,
                            color = if (selected) BukaColors.ListTitle else BukaColors.Text,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) BukaColors.Card else Color.Transparent)
                                .clickable {
                                    if (favorMode != isFav) {
                                        favorMode = isFav
                                        manageMode = false
                                        selectedKeys = emptySet()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            if (favorMode) {
                Spacer(Modifier.height(12.dp))
                // 状态标签页：选中品牌色 + 底部短下划线
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ShelfFilter.entries.forEach { opt ->
                        val count = filterCounts[opt] ?: 0
                        val selected = filter == opt
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    filter = opt
                                    selectedKeys = emptySet()
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    opt.label,
                                    color = if (selected) BukaColors.Emphasize else BukaColors.ListTitle,
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    count.toString(),
                                    color = when {
                                        selected -> BukaColors.Emphasize.copy(alpha = 0.75f)
                                        opt == ShelfFilter.UPDATED && count > 0 -> BukaColors.Emphasize
                                        else -> BukaColors.TextLight
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                    maxLines = 1,
                                )
                            }
                            Spacer(Modifier.height(5.dp))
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
                Spacer(Modifier.height(8.dp))
                // 轻量工具栏：排序下拉 + 分组下拉 + 两个图标按钮
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { sortMenu = true }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.SwapVert,
                                contentDescription = null,
                                tint = BukaColors.Text,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                sort.label,
                                color = BukaColors.ListTitle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.width(1.dp))
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = BukaColors.Text,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenu,
                            onDismissRequest = { sortMenu = false },
                            containerColor = BukaColors.Card,
                        ) {
                            ShelfSort.entries.forEach { option ->
                                val selected = option == sort
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            option.label,
                                            color = if (selected) BukaColors.Emphasize else BukaColors.ListTitle,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    },
                                    trailingIcon = {
                                        if (selected) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = BukaColors.Emphasize,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    },
                                    onClick = {
                                        vm.setShelfSort(option)
                                        sortMenu = false
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Box {
                        val currentGroup = when (groupFilter) {
                            GROUP_ALL -> "全部分组"
                            "" -> "未分组"
                            else -> groupFilter
                        }
                        val groupActive = groupFilter != GROUP_ALL
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { groupMenu = true }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = if (groupActive) BukaColors.Emphasize else BukaColors.Text,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                currentGroup,
                                color = if (groupActive) BukaColors.Emphasize else BukaColors.ListTitle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                            Spacer(Modifier.width(1.dp))
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = if (groupActive) BukaColors.Emphasize else BukaColors.Text,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = groupMenu,
                            onDismissRequest = { groupMenu = false },
                            containerColor = BukaColors.Card,
                        ) {
                            ShelfGroupMenuItem("全部分组", groupFilter == GROUP_ALL) {
                                groupFilter = GROUP_ALL
                                selectedKeys = emptySet()
                                groupMenu = false
                            }
                            ShelfGroupMenuItem("未分组", groupFilter == "") {
                                groupFilter = ""
                                selectedKeys = emptySet()
                                groupMenu = false
                            }
                            groupNames.forEach { name ->
                                ShelfGroupMenuItem(name, groupFilter == name) {
                                    groupFilter = name
                                    selectedKeys = emptySet()
                                    groupMenu = false
                                }
                            }
                            HorizontalDivider(color = BukaColors.Divider, thickness = 0.5.dp)
                            DropdownMenuItem(
                                text = {
                                    Text("新建分组…", color = BukaColors.Text, fontSize = 13.sp)
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = BukaColors.TextLight,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                onClick = {
                                    groupMenu = false
                                    groupDialogTarget = ""
                                    groupDialogInput = ""
                                    showGroupDialog = true
                                },
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    ShelfIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = if (ui.checkingUpdates) "正在检查更新" else "检查更新",
                        enabled = !ui.checkingUpdates,
                        active = false,
                        onClick = { vm.checkShelfUpdates(force = true) },
                    )
                    Spacer(Modifier.width(6.dp))
                    ShelfIconButton(
                        icon = if (manageMode) Icons.Rounded.Check else Icons.Rounded.Checklist,
                        contentDescription = if (manageMode) "完成管理" else "管理书架",
                        active = manageMode,
                        onClick = {
                            manageMode = !manageMode
                            selectedKeys = emptySet()
                        },
                    )
                }
            } else {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "最近阅读",
                        color = BukaColors.ListTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    ShelfIconButton(
                        icon = if (manageMode) Icons.Rounded.Check else Icons.Rounded.Checklist,
                        contentDescription = if (manageMode) "完成管理" else "管理历史",
                        active = manageMode,
                        onClick = {
                            manageMode = !manageMode
                            selectedKeys = emptySet()
                        },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (favorMode) {
                    items(groupedFavorites, key = { it.key }) { fav ->
                        val hist = historyByKey[fav.key]
                        val state = stateByKey[fav.key] ?: ShelfReadState.UNREAD
                        val readName = hist?.chapterName?.trim().orEmpty()
                        val latest = fav.lastChapter.trim()
                        val readLine = when (state) {
                            ShelfReadState.UNREAD -> "未开始阅读"
                            else -> "看到 ${readName.ifBlank { "第一章" }}"
                        }
                        val updateLine = when (state) {
                            ShelfReadState.UPDATED -> if (latest.isNotBlank()) "更新至 $latest" else ""
                            ShelfReadState.UNREAD -> if (latest.isNotBlank()) "最新 $latest" else ""
                            ShelfReadState.READ -> ""
                        }
                        FavoriteRow(
                            title = fav.title,
                            cover = fav.cover,
                            state = state,
                            readLine = readLine,
                            updateLine = updateLine,
                            groupLabel = fav.groupName.takeIf { it.isNotBlank() },
                            manageMode = manageMode,
                            selected = fav.key in activeSelected,
                            onContinue = hist?.chapterUuid?.takeIf { it.isNotBlank() }?.let { uuid ->
                                {
                                    onOpenReader(ContentKind.from(fav.kind), fav.pathWord, uuid, fav.title)
                                }
                            },
                            onClick = {
                                if (manageMode) {
                                    selectedKeys = if (fav.key in selectedKeys) selectedKeys - fav.key else selectedKeys + fav.key
                                } else {
                                    onOpenDetail(ContentKind.from(fav.kind), fav.pathWord, fav.title)
                                }
                            },
                        )
                    }
                    if (groupedFavorites.isEmpty()) {
                        item {
                            when {
                                groupFilter != GROUP_ALL && shownFavorites.isEmpty() -> BukaEmptyState(
                                    title = "该分组暂无作品",
                                    subtitle = "在管理模式下勾选作品，点击「移动」即可批量移入分组",
                                    icon = Icons.Rounded.AutoStories,
                                )
                                groupFilter != GROUP_ALL && shownFavorites.isNotEmpty() -> BukaEmptyState(
                                    title = "该分组暂无符合条件的作品",
                                    subtitle = "切换状态筛选或分组看看",
                                    icon = Icons.Rounded.AutoStories,
                                )
                                else -> when (filter) {
                                ShelfFilter.ALL -> BukaEmptyState(
                                    title = "还没有收藏的作品",
                                    subtitle = "在作品详情页点「收藏」就会出现在这里",
                                    icon = Icons.Rounded.AutoStories,
                                )
                                ShelfFilter.UNREAD -> BukaEmptyState(
                                    title = "没有未读作品",
                                    subtitle = "收藏的作品都开始阅读啦",
                                    icon = Icons.Rounded.CheckCircle,
                                )
                                ShelfFilter.READ -> BukaEmptyState(
                                    title = "没有已读作品",
                                    subtitle = "追到最新章节的作品会出现在这里",
                                    icon = Icons.Rounded.CheckCircle,
                                )
                                ShelfFilter.UPDATED -> BukaEmptyState(
                                    title = "暂无可追更的作品",
                                    subtitle = "已读作品有最新章节时会出现在这里",
                                    icon = Icons.Rounded.Update,
                                )
                                }
                            }
                        }
                    }
                } else {
                    items(ui.history, key = { it.key }) { hist ->
                        val kindLabel = if (ContentKind.from(hist.kind) == ContentKind.NOVEL) "轻小说" else "漫画"
                        FavoriteRow(
                            title = hist.title,
                            cover = hist.cover,
                            state = null,
                            readLine = if (hist.chapterName.isBlank()) "上次看过" else "看到 ${hist.chapterName}",
                            updateLine = "$kindLabel · ${historyTimeText(hist.updatedAt)}",
                            manageMode = manageMode,
                            selected = hist.key in activeSelected,
                            onClick = {
                                if (manageMode) {
                                    selectedKeys = if (hist.key in selectedKeys) selectedKeys - hist.key else selectedKeys + hist.key
                                } else if (hist.chapterUuid.isNotBlank()) {
                                    onOpenReader(ContentKind.from(hist.kind), hist.pathWord, hist.chapterUuid, hist.title)
                                } else {
                                    onOpenDetail(ContentKind.from(hist.kind), hist.pathWord, hist.title)
                                }
                            },
                        )
                    }
                    if (ui.history.isEmpty()) {
                        item {
                            BukaEmptyState(
                                title = "暂无阅读历史",
                                subtitle = "最近看过的作品会记录在这里",
                                icon = Icons.Rounded.History,
                            )
                        }
                    }
                }
            }
            ui.updateMessage?.let { msg ->
                BukaToast(
                    message = msg,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
                )
            }
        }
        if (manageMode) {
            ShelfManageBar(
                total = currentKeys.size,
                selectedCount = activeSelected.size,
                allSelected = currentKeys.isNotEmpty() && activeSelected.size == currentKeys.size,
                onToggleAll = {
                    selectedKeys = if (activeSelected.size == currentKeys.size) emptySet() else currentKeys
                },
                onMove = {
                    if (favorMode) {
                        groupDialogTarget = ""
                        groupDialogInput = ""
                        showGroupDialog = true
                    }
                },
                onDelete = {
                    val keys = activeSelected
                    manageMode = false
                    selectedKeys = emptySet()
                    if (favorMode) vm.removeFavorites(keys) else vm.removeHistory(keys)
                },
            )
        }
    }
    if (showGroupDialog) {
        val movingKeys = if (favorMode) activeSelected else emptySet()
        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            containerColor = BukaColors.Card,
            title = {
                Text(
                    if (movingKeys.isEmpty()) "新建分组" else "移动分组（已选 ${movingKeys.size} 部）",
                    color = BukaColors.ListTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    if (movingKeys.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SearchFilterChip("未分组", groupDialogTarget == "") {
                                groupDialogTarget = ""
                                groupDialogInput = ""
                            }
                            groupNames.forEach { name ->
                                SearchFilterChip(name, groupDialogTarget == name && groupDialogInput.isBlank()) {
                                    groupDialogTarget = name
                                    groupDialogInput = ""
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("或新建分组", color = BukaColors.Text, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BukaColors.CardAlt)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = groupDialogInput,
                            onValueChange = { if (it.length <= 12) groupDialogInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = BukaColors.ListTitle, fontSize = 14.sp),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (groupDialogInput.isEmpty()) {
                                    Text("输入分组名（最多 12 字）", color = BukaColors.Text, fontSize = 13.sp)
                                }
                                inner()
                            },
                        )
                    }
                }
            },
            confirmButton = {
                val newName = groupDialogInput.trim()
                // 选择「未分组」时可移出分组（目标为空串），有勾选项即允许确认
                val canConfirm = newName.isNotEmpty() || movingKeys.isNotEmpty()
                TextButton(
                    enabled = canConfirm,
                    onClick = {
                        if (newName.isNotEmpty()) vm.addShelfGroup(newName)
                        if (movingKeys.isNotEmpty()) {
                            vm.moveFavorites(movingKeys, newName.ifEmpty { groupDialogTarget })
                        }
                        showGroupDialog = false
                        if (movingKeys.isNotEmpty()) {
                            selectedKeys = emptySet()
                            manageMode = false
                        }
                    },
                ) {
                    Text(
                        if (movingKeys.isEmpty()) "创建" else "确认移动",
                        color = if (canConfirm) BukaColors.Emphasize else BukaColors.Text,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDialog = false }) {
                    Text("取消", color = BukaColors.Text)
                }
            },
        )
    }
}

private const val GROUP_ALL = "__all__"

/** 书架工具栏圆形图标按钮（检查更新 / 管理） */
@Composable
private fun ShelfIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (active) BukaColors.Emphasize else BukaColors.CardAlt)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> BukaColors.TextLight
                active -> BukaColors.White
                else -> BukaColors.ListTitle
            },
            modifier = Modifier.size(17.dp),
        )
    }
}

/** 分组下拉菜单项 */
@Composable
private fun ShelfGroupMenuItem(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                label,
                color = if (selected) BukaColors.Emphasize else BukaColors.ListTitle,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        },
        leadingIcon = {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = BukaColors.Emphasize,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Spacer(Modifier.size(16.dp))
            }
        },
        onClick = onClick,
    )
}

/** 书架筛选标签页：全部 / 未读 / 已读 / 有更新 */
private enum class ShelfFilter(val label: String) {
    ALL("全部"),
    UNREAD("未读"),
    READ("已读"),
    UPDATED("有更新"),
}

/** 收藏的阅读状态 */
private enum class ShelfReadState(val label: String) {
    UNREAD("未读"),
    READ("已读"),
    UPDATED("有更新"),
}

/** 计算一部收藏的已读 / 未读 / 有更新状态 */
private fun shelfReadState(fav: FavoriteEntity, hist: HistoryEntity?): ShelfReadState {
    val hasReadChapter = hist != null && (hist.chapterUuid.isNotBlank() || hist.chapterName.isNotBlank())
    if (!hasReadChapter) return ShelfReadState.UNREAD
    val latestUuid = fav.lastChapterUuid.trim()
    val latestName = fav.lastChapter.trim()
    if (latestUuid.isEmpty() && latestName.isEmpty()) return ShelfReadState.READ
    val readUuid = hist!!.chapterUuid.trim()
    val readName = hist.chapterName.trim()
    val same = when {
        // 拷贝漫画轻小说最新章节粒度为卷（latestUuid=卷 id，readUuid=卷 id:条目序号），读到该卷任意章节即视为已读
        latestUuid.isNotEmpty() && readUuid.isNotEmpty() ->
            latestUuid == readUuid || readUuid.startsWith("$latestUuid:")
        latestName.isNotEmpty() && readName.isNotEmpty() -> latestName == readName
        else -> false
    }
    return if (same) ShelfReadState.READ else ShelfReadState.UPDATED
}

/** 书架批量管理操作条 */
@Composable
private fun ShelfManageBar(
    total: Int,
    selectedCount: Int,
    allSelected: Boolean,
    onToggleAll: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(8.dp, ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
            .background(BukaColors.Card),
    ) {
        HorizontalDivider(color = BukaColors.Divider, thickness = 0.5.dp)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = total > 0, onClick = onToggleAll)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (allSelected) BukaColors.Emphasize else BukaColors.CardAlt)
                        .then(if (allSelected) Modifier else Modifier.border(1.dp, BukaColors.Outline, CircleShape)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (allSelected) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            tint = BukaColors.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    if (allSelected) "取消全选" else "全选",
                    color = BukaColors.ListTitle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                "已选 $selectedCount / $total",
                color = BukaColors.Text,
                fontSize = BukaTextSizes.Info,
                modifier = Modifier.weight(1f),
            )
            Row(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selectedCount > 0) BukaColors.EmphasizeSoft else BukaColors.CardAlt)
                    .clickable(enabled = selectedCount > 0, onClick = onMove)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = if (selectedCount > 0) BukaColors.Emphasize else BukaColors.Text,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "移动",
                    color = if (selectedCount > 0) BukaColors.Emphasize else BukaColors.Text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selectedCount > 0) BukaColors.Emphasize else BukaColors.CardAlt)
                    .clickable(enabled = selectedCount > 0, onClick = onDelete)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = if (selectedCount > 0) BukaColors.White else BukaColors.Text,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (selectedCount > 0) "删除（$selectedCount）" else "删除",
                    color = if (selectedCount > 0) BukaColors.White else BukaColors.Text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

private fun historyTimeText(ts: Long): String {
    if (ts <= 0) return "未知时间"
    val diff = System.currentTimeMillis() - ts
    return when {
        diff < 60_000 -> "刚刚"
        diff < 3_600_000 -> "${diff / 60_000} 分钟前"
        diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
        diff < 2 * 86_400_000 -> "昨天"
        else -> java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(ts))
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

@Composable
private fun FavoriteRow(
    title: String,
    cover: String,
    state: ShelfReadState?,
    readLine: String,
    updateLine: String = "",
    groupLabel: String? = null,
    manageMode: Boolean = false,
    selected: Boolean = false,
    onContinue: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val selectedBg = manageMode && selected
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selectedBg) BukaColors.EmphasizeSoft else BukaColors.Card)
            .border(
                width = if (selectedBg) 1.dp else 0.5.dp,
                color = if (selectedBg) BukaColors.Emphasize.copy(alpha = 0.45f) else BukaColors.Outline.copy(alpha = 0.65f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.clip(RoundedCornerShape(10.dp))) {
            BukaCover(cover, 62.dp, 84.dp, radius = 10.dp)
            // 有更新：封面左上角简洁 NEW 角标
            if (state == ShelfReadState.UPDATED) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .clip(RoundedCornerShape(topStart = 10.dp, bottomEnd = 8.dp))
                        .background(BukaColors.Emphasize)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(
                        "NEW",
                        color = BukaColors.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp,
                    )
                }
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
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    readLine,
                    color = BukaColors.Text,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!groupLabel.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = BukaColors.TextLight,
                        modifier = Modifier.size(10.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        groupLabel,
                        color = BukaColors.Text,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (updateLine.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state == ShelfReadState.UPDATED) {
                        Box(
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(BukaColors.Emphasize),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        updateLine,
                        color = if (state == ShelfReadState.UPDATED) BukaColors.Emphasize else BukaColors.Text,
                        fontSize = 11.sp,
                        fontWeight = if (state == ShelfReadState.UPDATED) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (manageMode) {
            SelectDot(selected)
        } else if (onContinue != null) {
            // 读过的作品：柔和圆形播放键直接续读
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(BukaColors.EmphasizeSoft)
                    .clickable(onClick = onContinue),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "续读",
                    tint = BukaColors.Emphasize,
                    modifier = Modifier.size(19.dp),
                )
            }
        } else {
            Icon(
                Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = BukaColors.TextLight,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SelectDot(selected: Boolean) {
    Box(
        Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) BukaColors.Emphasize else BukaColors.CardAlt)
            .then(if (selected) Modifier else Modifier.border(1.dp, BukaColors.Outline, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = BukaColors.White,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/** 搜索：白色搜索头 + 热门搜索 / 三列结果网格 */
@Composable
private fun SearchTab(
    ui: MainUiState,
    vm: MainViewModel,
    onOpenDetail: (ContentKind, String, String) -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    var filterExpanded by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val filterActive = ui.searchTheme != null ||
        ui.searchStatus != SearchStatus.ALL ||
        ui.searchOrder != SearchOrder.DEFAULT
    val activeFilterCount = (if (ui.searchTheme != null) 1 else 0) +
        (if (ui.searchStatus != SearchStatus.ALL) 1 else 0) +
        (if (ui.searchOrder != SearchOrder.DEFAULT) 1 else 0)
    LaunchedEffect(Unit) { vm.ensureComicThemes() }
    val doSearch = {
        keyboard?.hide()
        focus.clearFocus()
        vm.search(ui.searchKind, input)
    }
    val runKeyword: (String) -> Unit = { kw ->
        input = kw
        keyboard?.hide()
        focus.clearFocus()
        vm.search(ui.searchKind, kw)
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(BukaColors.Card)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(BukaColors.CardAlt)
                        .padding(start = 12.dp, end = 6.dp),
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
                            onValueChange = {
                                input = it
                                vm.loadSuggestions(it)
                            },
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
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable { input = ""; vm.clearSearch() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "清空",
                                tint = BukaColors.Text,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(BukaColors.Emphasize)
                        .clickable { doSearch() }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("搜索", color = BukaColors.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = if (filterExpanded) 4.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f),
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
                                .background(if (selected) BukaColors.EmphasizeSoft else BukaColors.CardAlt)
                                .clickable { vm.setSearchKind(kind) }
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
                Row(
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (filterActive || filterExpanded) BukaColors.EmphasizeSoft else BukaColors.CardAlt,
                        )
                        .clickable { filterExpanded = !filterExpanded }
                        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (activeFilterCount > 0) "筛选 $activeFilterCount" else "筛选",
                        color = if (filterActive || filterExpanded) BukaColors.Emphasize else BukaColors.Text,
                        fontSize = 13.sp,
                        fontWeight = if (filterActive || filterExpanded) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        if (filterExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "筛选",
                        tint = if (filterActive || filterExpanded) BukaColors.Emphasize else BukaColors.Text,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (filterExpanded) {
                SearchFilterPanel(ui, vm)
            }
            HorizontalDivider(color = BukaColors.Divider, thickness = 0.5.dp)
        }
        Box(Modifier.fillMaxSize()) {
            val showSuggestions = input.isNotBlank() && input.trim() != ui.query.trim()
            if (showSuggestions) {
                // 搜索联想：输入时展示候选关键词
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "搜索联想",
                                color = BukaColors.Text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            if (ui.searchSuggesting) {
                                Text("联想中…", color = BukaColors.TextLight, fontSize = 11.sp)
                            }
                        }
                    }
                    items(ui.searchSuggestions, key = { it }) { sug ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { runKeyword(sug) }
                                .padding(horizontal = 10.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = BukaColors.TextLight,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                sug,
                                color = BukaColors.ListTitle,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = BukaColors.TextLight,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (ui.searchSuggestions.isEmpty()) {
                        item {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 30.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (ui.searchSuggesting) "正在联想…" else "输入完成后点击「搜索」",
                                    color = BukaColors.Text,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            } else if (ui.query.isBlank() && !filterActive) {
                // 搜索历史 + 热门搜索
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (ui.searchHistory.isNotEmpty()) {
                        item(span = { GridItemSpan(4) }) {
                            BukaSectionHeader(
                                title = "搜索历史",
                                subtitle = "${ui.searchHistory.size} 条",
                                action = {
                                    Row(
                                        Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { vm.clearSearchHistory() }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = BukaColors.Text,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text("清空", color = BukaColors.Text, fontSize = 12.sp)
                                    }
                                },
                            )
                        }
                        items(ui.searchHistory) { kw ->
                            SearchKeywordChip(kw) { runKeyword(kw) }
                        }
                    }
                    item(span = { GridItemSpan(4) }) {
                        BukaSectionHeader("热门搜索", "大家都在搜")
                    }
                    items(listOf("热血", "恋爱", "奇幻", "悬疑", "校园", "轻小说", "完结", "连载")) { kw ->
                        SearchKeywordChip(kw) { runKeyword(kw) }
                    }
                }
            } else {
                val searchGridState = rememberLazyGridState()
                val scope = rememberCoroutineScope()
                LaunchedEffect(searchGridState, ui.query, ui.searchKind, ui.searchTheme, ui.searchStatus, ui.searchOrder) {
                    snapshotFlow<Pair<Int, Int>> {
                        val info = searchGridState.layoutInfo
                        (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
                    }
                        .distinctUntilChanged()
                        .collect { (last, total) ->
                            if (ui.searchResults.isNotEmpty() && last >= total - 3) vm.loadMoreSearch()
                        }
                }
                LaunchedEffect(ui.query, ui.searchKind, ui.searchTheme, ui.searchStatus, ui.searchOrder) {
                    searchGridState.scrollToItem(0)
                }
                LazyVerticalGrid(
                    state = searchGridState,
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(span = { GridItemSpan(3) }) {
                        BukaSectionHeader(
                            "搜索结果",
                            if (ui.query.isBlank()) {
                                "筛选结果 · ${if (ui.searchKind == ContentKind.NOVEL) "轻小说" else "漫画"}"
                            } else {
                                "「${ui.query}」· ${if (ui.searchKind == ContentKind.NOVEL) "轻小说" else "漫画"}"
                            },
                        )
                    }
                    if (ui.tabLoading && ui.searchResults.isEmpty()) {
                        items(9) { HomeSkeletonCard() }
                    } else {
                        items(ui.searchResults) { item ->
                            ShelfCard(item) {
                                onOpenDetail(ui.searchKind, item.pathWord, item.title)
                            }
                        }
                    }
                    if (ui.searchResults.isNotEmpty()) {
                        item(span = { GridItemSpan(3) }) {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    ui.searchLoadingMore -> BukaLoadingAnimation()
                                    ui.searchEndReached -> Text(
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
                if (!ui.tabLoading && ui.searchResults.isEmpty() && ui.error == null && ui.searchCaptcha == null) {
                    BukaEmptyState(
                        title = if (ui.query.isBlank()) "没有符合筛选条件的作品" else "没有找到「${ui.query}」",
                        subtitle = if (ui.query.isBlank()) {
                            "调整题材 / 状态 / 排序，或重置筛选再试试"
                        } else {
                            "换个关键词，或调整筛选条件 / 切换漫画与轻小说再试试"
                        },
                        modifier = Modifier.align(Alignment.Center),
                        icon = Icons.Rounded.SearchOff,
                    )
                }
                val showTop by remember { derivedStateOf { searchGridState.firstVisibleItemIndex > 9 } }
                BukaScrollToTopButton(
                    visible = showTop && ui.searchResults.isNotEmpty(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 20.dp),
                    onClick = { scope.launch { searchGridState.animateScrollToItem(0) } },
                )
            }
        }
        ui.searchCaptcha?.let { captcha ->
            SearchCaptchaDialog(
                state = captcha,
                onRefresh = { vm.refreshSearchCaptcha() },
                onSubmit = { vm.submitSearchCaptcha(it) },
                onDismiss = { vm.dismissSearchCaptcha() },
            )
        }
    }
}

/** 轻小说搜索验证码弹窗：点击图片刷新，输入 4 位验证码后提交 */
@Composable
private fun SearchCaptchaDialog(
    state: SearchCaptchaState,
    onRefresh: () -> Unit,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var code by rememberSaveable(state.challenge) { mutableStateOf("") }
    val bitmap = remember(state.image) {
        runCatching {
            android.graphics.BitmapFactory.decodeByteArray(state.image, 0, state.image.size)?.asImageBitmap()
        }.getOrNull()
    }
    val valid = code.trim().length == 4
    AlertDialog(
        onDismissRequest = { if (!state.submitting) onDismiss() },
        containerColor = BukaColors.Card,
        title = {
            Text(
                "搜索验证",
                color = BukaColors.ListTitle,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "轻小说站点需要图片验证，验证通过后 30 分钟内免验证",
                    color = BukaColors.Text,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(BukaColors.CardAlt)
                            .clickable(enabled = !state.submitting, onClick = onRefresh)
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = "验证码图片，点击刷新",
                                modifier = Modifier.width(122.dp).height(44.dp),
                            )
                        } else {
                            Text(
                                "点击刷新",
                                color = BukaColors.Text,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(BukaColors.CardAlt)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = code,
                            onValueChange = { if (it.length <= 4) code = it },
                            singleLine = true,
                            enabled = !state.submitting,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { if (valid) onSubmit(code) }),
                            textStyle = TextStyle(
                                color = BukaColors.ListTitle,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.CenterVertically),
                            decorationBox = { inner ->
                                if (code.isEmpty()) {
                                    Text("4 位验证码", color = BukaColors.Text, fontSize = 13.sp)
                                }
                                inner()
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    state.error ?: "点击图片可刷新验证码",
                    color = if (state.error != null) BukaColors.Emphasize else BukaColors.TextLight,
                    fontSize = 12.sp,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !state.submitting && valid,
                onClick = { onSubmit(code) },
            ) {
                Text(
                    if (state.submitting) "验证中…" else "验证并搜索",
                    color = if (state.submitting || !valid) BukaColors.TextLight else BukaColors.Emphasize,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !state.submitting, onClick = onDismiss) {
                Text("取消", color = BukaColors.Text, fontSize = 14.sp)
            }
        },
    )
}

/** 搜索筛选面板：排序 / 状态 / 题材（轻小说仅排序） */
@Composable
private fun SearchFilterPanel(ui: MainUiState, vm: MainViewModel) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(BukaColors.Card)
            .padding(bottom = 8.dp),
    ) {
        val orders = if (ui.searchKind == ContentKind.NOVEL) {
            listOf(SearchOrder.DEFAULT, SearchOrder.POPULAR)
        } else {
            SearchOrder.entries.toList()
        }
        FilterRow("排序") {
            orders.forEach { opt ->
                SearchFilterChip(opt.label, ui.searchOrder == opt) { vm.setSearchOrder(opt) }
            }
        }
        if (ui.searchKind == ContentKind.COMIC) {
            FilterRow("状态") {
                SearchStatus.entries.forEach { st ->
                    SearchFilterChip(st.label, ui.searchStatus == st) { vm.setSearchStatus(st) }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "题材",
                    color = BukaColors.Text,
                    fontSize = 12.sp,
                    modifier = Modifier.width(38.dp).padding(start = 14.dp),
                )
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SearchFilterChip("全部", ui.searchTheme == null) { vm.setSearchTheme(null) }
                    ui.comicThemes.forEach { t ->
                        SearchFilterChip(t.name, ui.searchTheme == t.pathWord) { vm.setSearchTheme(t.pathWord) }
                    }
                }
            }
        }
        val hasFilter = ui.searchTheme != null ||
            ui.searchStatus != SearchStatus.ALL ||
            ui.searchOrder != SearchOrder.DEFAULT
        if (hasFilter) {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    "重置筛选",
                    color = BukaColors.Text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(BukaColors.CardAlt)
                        .clickable { vm.resetSearchFilters() }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun FilterRow(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = BukaColors.Text,
            fontSize = 12.sp,
            modifier = Modifier.width(38.dp).padding(start = 14.dp),
        )
        Row(
            Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun SearchFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) BukaColors.Emphasize else BukaColors.Text,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) BukaColors.EmphasizeSoft else BukaColors.CardAlt)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

/** 搜索页关键词胶囊（搜索历史 / 热门搜索共用） */
@Composable
private fun SearchKeywordChip(keyword: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(BukaColors.Card)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            keyword,
            color = BukaColors.ListTitle,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

/** 更多：个人资料卡 + 分组圆角卡片 + 品牌页脚 */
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
                Row(
                    Modifier
                        .fillMaxWidth()
                        .shadow(1.dp, RoundedCornerShape(18.dp), ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(BukaColors.Card, BukaColors.EmphasizeSoft),
                            ),
                        )
                        .clickable {
                            if (ui.loggedIn) onOpenAccount() else onOpenLogin()
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BukaAvatar(url = if (ui.loggedIn) ui.avatar else null, size = 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (ui.loggedIn) (ui.username?.takeIf { it.isNotBlank() } ?: "已登录") else "未登录",
                            color = BukaColors.ListTitle,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            if (ui.loggedIn) "书架已同步 · 点击查看个人中心" else "登录后同步收藏与阅读历史",
                            color = BukaColors.Text,
                            fontSize = BukaTextSizes.Info,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        Icons.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = BukaColors.TextLight,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            item {
                Column {
                    Text(
                        "通用",
                        color = BukaColors.Text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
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
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )
                    MoreGroup(
                        listOf(
                            MoreRow(
                                if (ui.loggedIn) "个人中心 · ${ui.username ?: "已登录"}" else "个人中心",
                                R.drawable.user_m,
                            ) { if (ui.loggedIn) onOpenAccount() else onOpenLogin() },
                            MoreRow("下载管理", R.drawable.download_m, badge = ui.downloads.size.takeIf { it > 0 }?.toString()) {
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
            .padding(top = 16.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.brand_logo),
            contentDescription = "剪切漫画",
            modifier = Modifier.height(48.dp),
        )
        Spacer(Modifier.height(8.dp))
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
    val icon: Int? = null,
    val vector: ImageVector? = null,
    val badge: String? = null,
    val onClick: () -> Unit,
)

@Composable
private fun MoreGroup(rows: List<MoreRow>) {
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(16.dp), ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
            .clip(RoundedCornerShape(16.dp))
            .background(BukaColors.Card),
    ) {
        rows.forEachIndexed { idx, row ->
            Box(Modifier.fillMaxWidth().height(54.dp).clickable(onClick = row.onClick)) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when {
                        row.icon != null -> Image(
                            painter = painterResource(row.icon),
                            contentDescription = null,
                            colorFilter = if (BukaColors.isDark) {
                                androidx.compose.ui.graphics.ColorFilter.tint(BukaColors.Emphasize)
                            } else {
                                null
                            },
                            modifier = Modifier.size(22.dp),
                        )
                        row.vector != null -> Icon(
                            imageVector = row.vector,
                            contentDescription = null,
                            tint = BukaColors.Emphasize,
                            modifier = Modifier.size(22.dp),
                        )
                    }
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
                        tint = BukaColors.TextLight,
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
