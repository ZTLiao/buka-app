package com.buka.reborn.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buka.reborn.data.local.DownloadEntity
import com.buka.reborn.data.local.FavoriteEntity
import com.buka.reborn.data.local.HistoryEntity
import com.buka.reborn.data.local.ReaderSettings
import com.buka.reborn.data.local.SettingsStore
import com.buka.reborn.data.remote.bili.BiliSearchCaptchaRequired
import com.buka.reborn.data.repository.BukaRepository
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.domain.model.SearchOrder
import com.buka.reborn.domain.model.SearchStatus
import com.buka.reborn.domain.model.ShelfItem
import com.buka.reborn.domain.model.ShelfSort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 轻小说搜索验证码弹窗状态 */
data class SearchCaptchaState(
    val challenge: String,
    val image: ByteArray,
    val submitting: Boolean = false,
    val error: String? = null,
)

data class MainUiState(
    val initializing: Boolean = true,
    val tabLoading: Boolean = false,
    val error: String? = null,
    val recommend: List<ShelfItem> = emptyList(),
    val hot: List<ShelfItem> = emptyList(),
    val recent: List<ShelfItem> = emptyList(),
    val recentTheme: String? = null,
    val comicThemes: List<com.buka.reborn.domain.model.ThemeItem> = emptyList(),
    val novels: List<ShelfItem> = emptyList(),
    val searchResults: List<ShelfItem> = emptyList(),
    val searchKind: ContentKind = ContentKind.COMIC,
    val query: String = "",
    /** 搜索历史（最新在前） */
    val searchHistory: List<String> = emptyList(),
    val favorites: List<FavoriteEntity> = emptyList(),
    val history: List<HistoryEntity> = emptyList(),
    val downloads: List<DownloadEntity> = emptyList(),
    val username: String? = null,
    val avatar: String? = null,
    val loggedIn: Boolean = false,
    val settings: ReaderSettings = ReaderSettings(),
    val host: String = "",
    val shelfSort: String = "updated",
    val checkingUpdates: Boolean = false,
    val updateMessage: String? = null,
    /** 首页各 section 是否正在首次加载 / 刷新 */
    val sectionLoading: Map<Int, Boolean> = emptyMap(),
    /** 首页各 section 是否已加载到底 */
    val sectionEndReached: Map<Int, Boolean> = emptyMap(),
    /** 首页各 section 是否正在加载下一页 */
    val sectionLoadingMore: Map<Int, Boolean> = emptyMap(),
    /** 搜索是否正在加载下一页 */
    val searchLoadingMore: Boolean = false,
    /** 搜索是否已加载到底 */
    val searchEndReached: Boolean = false,
    /** 搜索筛选：题材 path_word（null=全部） */
    val searchTheme: String? = null,
    val searchStatus: SearchStatus = SearchStatus.ALL,
    val searchOrder: SearchOrder = SearchOrder.DEFAULT,
    /** 已消费的服务端原始分页游标 */
    val searchRawOffset: Int = 0,
    /** 搜索联想候选 */
    val searchSuggestions: List<String> = emptyList(),
    val searchSuggesting: Boolean = false,
    /** 轻小说搜索命中站点图片验证码时的弹窗状态 */
    val searchCaptcha: SearchCaptchaState? = null,
    /** 全局主题：system / light / dark */
    val themeMode: String = "system",
    /** 书架自定义分组 */
    val shelfGroups: List<String> = emptyList(),
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repo: BukaRepository,
    private val settingsStore: SettingsStore,
) : ViewModel() {

    private val _ui = MutableStateFlow(MainUiState())
    val ui: StateFlow<MainUiState> = _ui.asStateFlow()

    init {
        // 清理上次进程中断遗留的「下载中」任务状态
        viewModelScope.launch { runCatching { repo.resetStaleDownloads() } }
        viewModelScope.launch {
            repo.favoritesFlow.combine(repo.historyFlow) { f, h -> f to h }
                .combine(repo.downloadsFlow) { (f, h), d -> Triple(f, h, d) }
                .combine(settingsStore.settings) { (f, h, d), s -> MainData(f, h, d, s, null, null, null, emptyList()) }
                .combine(settingsStore.username) { data, u -> data.copy(username = u) }
                .combine(settingsStore.avatar) { data, a -> data.copy(avatar = a) }
                .combine(settingsStore.shelfSort) { data, s -> data.copy(shelfSort = s) }
                .combine(settingsStore.searchHistory) { data, h -> data.copy(searchHistory = h) }
                .combine(settingsStore.themeMode) { data, m -> data.copy(themeMode = m) }
                .combine(settingsStore.shelfGroups) { data, g -> data.copy(shelfGroups = g) }
                .catch { e -> android.util.Log.e("BukaNet", "main state flow failed", e) }
                .collect { data ->
                    _ui.update {
                        it.copy(
                            favorites = data.favorites,
                            history = data.history,
                            downloads = data.downloads,
                            settings = data.settings,
                            username = data.username,
                            avatar = data.avatar,
                            shelfSort = data.shelfSort ?: "updated",
                            searchHistory = data.searchHistory,
                            themeMode = data.themeMode,
                            shelfGroups = data.shelfGroups,
                        )
                    }
                }
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repo.initialize()
                val loggedIn = repo.isLoggedIn()
                _ui.update { it.copy(initializing = false, loggedIn = loggedIn, host = repo.currentHost) }
                loadSection(0)
                if (loggedIn) {
                    runCatching { repo.syncRemoteShelf() }
                    // 补齐会员头像（老会话本地没有头像时也能显示）
                    runCatching { repo.refreshProfile() }
                }
            }.onFailure { e ->
                android.util.Log.e("BukaNet", "initialization failed", e)
                _ui.update { it.copy(initializing = false) }
            }
        }
    }

    /** 切换书架排序：写入偏好，重启后保持 */
    fun setShelfSort(sort: ShelfSort) = viewModelScope.launch {
        runCatching { settingsStore.saveShelfSort(sort.value) }
    }

    private var lastShelfCheckAt = 0L
    private var shelfChecking = false

    /**
     * 检查书架更新：已登录时拉线上收藏（带最新话 / 更新时间），
     * 本地收藏里缺最新话信息的再逐部补拉详情（每次最多 6 部）。
     */
    fun checkShelfUpdates(force: Boolean = false) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        if (shelfChecking) return@launch
        if (!force && now - lastShelfCheckAt < SHELF_CHECK_INTERVAL_MS) return@launch
        shelfChecking = true
        lastShelfCheckAt = now
        _ui.update { it.copy(checkingUpdates = true) }
        val result = runCatching {
            withContext(Dispatchers.IO) {
                if (repo.loggedIn()) runCatching { repo.syncRemoteShelf() }
                repo.refreshFavoriteMeta(6)
            }
        }
        _ui.update {
            it.copy(
                checkingUpdates = false,
                updateMessage = if (result.isSuccess) "书架已检查更新" else "检查更新失败，请稍后重试",
            )
        }
        shelfChecking = false
        delay(2200)
        _ui.update { it.copy(updateMessage = null) }
    }

    fun clearUpdateMessage() = _ui.update { it.copy(updateMessage = null) }

    fun loadRecommend() = loadSection(0)

    /** 切换最近更新的题材筛选（null=全部）；同时懒加载题材列表 */
    fun setRecentTheme(theme: String?) {
        if (_ui.value.recentTheme == theme) return
        _ui.update {
            it.copy(
                recentTheme = theme,
                recent = emptyList(),
                sectionEndReached = it.sectionEndReached - 3,
            )
        }
        loadSection(3, force = true)
    }

    private var themesLoaded = false
    /** 懒加载全部漫画题材分类（供最近更新多分类筛选使用） */
    fun ensureComicThemes() = viewModelScope.launch {
        if (themesLoaded) return@launch
        val result = runCatching { withContext(Dispatchers.IO) { repo.comicThemes() } }
        val list = result.getOrDefault(emptyList())
        if (list.isNotEmpty()) {
            themesLoaded = true
            _ui.update { it.copy(comicThemes = list) }
        }
    }

    /**
     * 拉取某 section 指定 offset 的数据（首页 section：0 精彩推荐 / 1 热门连载 / 2 轻小说 / 3 最近更新）。
     * offset 为 UI 已加载条数（页式），这里换算成各源实际的请求偏移量：
     *  - CopyManga（推荐 / 热门连载 / 最近更新）：offset 与条数一致，直接透传
     *  - bilinovel（轻小说）：每页固定 30 条，offset/30 即页码
     */
    private suspend fun fetchSection(section: Int, offset: Int): List<ShelfItem> = when (section) {
        0 -> repo.recommend(offset = offset)
        1 -> repo.hot(offset = offset)
        2 -> repo.novels(offset = offset)
        else -> repo.recent(offset = offset, theme = _ui.value.recentTheme)
    }

    /** 某 section 当前已加载条数 */
    private fun sectionCount(section: Int): Int = when (section) {
        0 -> _ui.value.recommend.size
        1 -> _ui.value.hot.size
        2 -> _ui.value.novels.size
        else -> _ui.value.recent.size
    }

    /** 某 section 单页条数（用于判断是否到底） */
    private fun sectionPageSize(section: Int): Int = if (section == 2) 30 else 21

    /** 把拉到的列表追加 / 替换到对应 section 槽位（追加时按 pathWord 去重，避免分页重叠重复） */
    private fun applySectionList(section: Int, list: List<ShelfItem>, append: Boolean) {
        _ui.update { s ->
            val base = when (section) {
                0 -> s.recommend
                1 -> s.hot
                2 -> s.novels
                else -> s.recent
            }
            val merged = if (append) {
                (base + list).distinctBy { "${it.kind.value}:${it.pathWord}" }
            } else {
                list
            }
            val endReached = list.size < sectionPageSize(section)
            val endMap = s.sectionEndReached.toMutableMap().apply { put(section, endReached) }
            when (section) {
                0 -> s.copy(recommend = merged, sectionEndReached = endMap)
                1 -> s.copy(hot = merged, sectionEndReached = endMap)
                2 -> s.copy(novels = merged, sectionEndReached = endMap)
                else -> s.copy(recent = merged, sectionEndReached = endMap)
            }
        }
    }

    /** 每个 section 的请求序号：切换题材 / 重新加载时丢弃更早的在途结果 */
    private val sectionSeq = mutableMapOf<Int, Int>()

    fun loadSection(section: Int, force: Boolean = false) = viewModelScope.launch {
        if (!force && _ui.value.sectionLoading[section] == true) return@launch
        val seq = (sectionSeq[section] ?: 0) + 1
        sectionSeq[section] = seq
        _ui.update {
            it.copy(
                sectionLoading = it.sectionLoading + (section to true),
                sectionLoadingMore = it.sectionLoadingMore + (section to false),
                error = null,
            )
        }
        val result = runCatching {
            withContext(Dispatchers.IO) { fetchSection(section, offset = 0) }
        }
        if (sectionSeq[section] != seq) return@launch
        result.onSuccess { list ->
            applySectionList(section, list, append = false)
        }.onFailure { e ->
            android.util.Log.e("BukaNet", "loadSection($section) failed", e)
            _ui.update { it.copy(error = e.message ?: "网络异常") }
        }
        _ui.update { it.copy(sectionLoading = it.sectionLoading + (section to false)) }
    }

    /** 首页 section 滚动到底时加载下一页 */
    fun loadMoreSection(section: Int) = viewModelScope.launch {
        val s = _ui.value
        if (s.sectionLoading[section] == true || s.sectionLoadingMore[section] == true || s.sectionEndReached[section] == true) return@launch
        val offset = sectionCount(section)
        if (offset <= 0) return@launch
        val seq = sectionSeq[section] ?: 0
        _ui.update { it.copy(sectionLoadingMore = it.sectionLoadingMore + (section to true)) }
        val result = runCatching {
            withContext(Dispatchers.IO) { fetchSection(section, offset = offset) }
        }
        if (sectionSeq[section] != seq) return@launch
        result.onSuccess { list ->
            applySectionList(section, list, append = true)
        }.onFailure { e ->
            android.util.Log.e("BukaNet", "loadMoreSection($section) failed", e)
        }
        _ui.update { it.copy(sectionLoadingMore = it.sectionLoadingMore + (section to false)) }
    }

    private var searchJob: Job? = null
    private var suggestJob: Job? = null
    private var searchSeq = 0

    private data class SearchFetch(
        val items: List<ShelfItem>,
        val rawOffset: Int,
        val end: Boolean,
    )

    /**
     * 拉取一页（或筛选后的多页）搜索/筛选结果。
     *  - 关键词搜索 + 本地筛选时，若过滤后条目过少会继续翻页补齐，避免首屏空白
     *  - 空关键词 + 题材/状态/排序走服务端分类接口，一次只取一页
     */
    private suspend fun fetchSearchPages(
        kind: ContentKind,
        query: String,
        startOffset: Int,
        state: MainUiState,
        maxPages: Int,
    ): SearchFetch {
        val theme = state.searchTheme.takeIf { kind == ContentKind.COMIC && !it.isNullOrBlank() }
        val themeName = theme?.let { pw -> state.comicThemes.firstOrNull { it.pathWord == pw }?.name }
        val finished = state.searchStatus.finished.takeIf { kind == ContentKind.COMIC }
        val ordering = state.searchOrder.ordering
        val localFilter = theme != null || finished != null
        var offset = startOffset
        val out = mutableListOf<ShelfItem>()
        var end = false
        var pages = 0
        while (pages < maxPages) {
            val page = repo.search(
                kind = kind,
                query = query,
                offset = offset,
                theme = theme,
                finished = finished,
                ordering = ordering,
                themeName = themeName,
            )
            out += page.items
            offset += page.rawCount
            pages++
            val pageSize = if (kind == ContentKind.NOVEL) NOVEL_PAGE_SIZE else SEARCH_PAGE_SIZE
            if (page.rawCount < pageSize) {
                end = true
                break
            }
            // 关键词搜索未加本地筛选：一次只取一页；加了筛选则按需补页
            if (query.isBlank() || !localFilter) break
            if (out.size >= 12) break
        }
        return SearchFetch(out.distinctBy { "${it.kind.value}:${it.pathWord}" }, offset, end)
    }

    private fun reSort(items: List<ShelfItem>, s: MainUiState): List<ShelfItem> {
        if (s.query.isBlank()) return items
        return when (s.searchOrder) {
            SearchOrder.DEFAULT -> items
            SearchOrder.POPULAR -> items.sortedWith(
                compareByDescending<ShelfItem> { it.popular }.thenByDescending { it.updatedAt },
            )
            SearchOrder.UPDATED, SearchOrder.NEWEST -> items.sortedByDescending { it.updatedAt }
        }
    }

    fun search(kind: ContentKind, query: String) {
        val q = query.trim()
        if (q.isNotBlank()) viewModelScope.launch { runCatching { settingsStore.addSearchHistory(q) } }
        val seq = ++searchSeq
        searchJob?.cancel()
        suggestJob?.cancel()
        _ui.update {
            it.copy(
                searchKind = kind,
                query = q,
                tabLoading = true,
                error = null,
                searchEndReached = false,
                searchLoadingMore = false,
                searchResults = emptyList(),
                searchRawOffset = 0,
                searchSuggestions = emptyList(),
                searchSuggesting = false,
            )
        }
        searchJob = viewModelScope.launch {
            val state = _ui.value
            val result = runCatching {
                withContext(Dispatchers.IO) { fetchSearchPages(kind, q, 0, state, maxPages = 3) }
            }
            if (seq != searchSeq) return@launch
            result.onSuccess { page ->
                _ui.update { st ->
                    st.copy(
                        searchResults = reSort(page.items, st),
                        searchRawOffset = page.rawOffset,
                        searchEndReached = page.end,
                        tabLoading = false,
                    )
                }
            }.onFailure { e ->
                if (e is BiliSearchCaptchaRequired) {
                    _ui.update { st ->
                        st.copy(
                            tabLoading = false,
                            searchResults = if (e.partialItems.isNotEmpty()) reSort(e.partialItems, st) else st.searchResults,
                            // 验证弹窗期间不继续触发加载更多，避免关闭弹窗后再次命中验证
                            searchEndReached = true,
                            searchCaptcha = SearchCaptchaState(e.challenge, e.image),
                        )
                    }
                } else {
                    android.util.Log.e("BukaNet", "search failed", e)
                    _ui.update { it.copy(tabLoading = false, error = e.message ?: "搜索失败") }
                }
            }
        }
    }

    /** 提交轻小说搜索验证码：通过后直接展示该次搜索结果，失败则刷新验证码图片 */
    fun submitSearchCaptcha(code: String) = viewModelScope.launch {
        val s = _ui.value
        val captcha = s.searchCaptcha ?: return@launch
        if (captcha.submitting) return@launch
        val input = code.trim()
        if (input.length != 4) {
            _ui.update { it.copy(searchCaptcha = captcha.copy(error = "请输入 4 位验证码")) }
            return@launch
        }
        val seq = searchSeq
        _ui.update { it.copy(searchCaptcha = captcha.copy(submitting = true, error = null)) }
        val result = runCatching {
            withContext(Dispatchers.IO) { repo.verifyNovelSearchCaptcha(s.query, captcha.challenge, input) }
        }
        if (seq != searchSeq) return@launch
        result.onSuccess {
            // 验证通过后重新执行双源合并搜索（此时哔哩轻小说已写入免验证 Cookie）
            _ui.update { it.copy(searchCaptcha = null) }
            search(ContentKind.NOVEL, s.query)
        }.onFailure { e ->
            if (e is BiliSearchCaptchaRequired) {
                _ui.update {
                    it.copy(
                        searchCaptcha = SearchCaptchaState(
                            challenge = e.challenge,
                            image = e.image,
                            error = "验证码错误或已过期，请重新输入",
                        ),
                    )
                }
            } else {
                android.util.Log.e("BukaNet", "verify search captcha failed", e)
                _ui.update {
                    it.copy(
                        searchCaptcha = captcha.copy(
                            submitting = false,
                            error = e.message ?: "验证失败，请重试",
                        ),
                    )
                }
            }
        }
    }

    /** 关闭轻小说搜索验证码弹窗 */
    fun dismissSearchCaptcha() = _ui.update { it.copy(searchCaptcha = null) }

    /** 刷新验证码图片（点图片触发） */
    fun refreshSearchCaptcha() = viewModelScope.launch {
        val s = _ui.value
        val captcha = s.searchCaptcha ?: return@launch
        if (captcha.submitting) return@launch
        val seq = searchSeq
        _ui.update { it.copy(searchCaptcha = captcha.copy(submitting = true, error = null)) }
        val result = runCatching {
            withContext(Dispatchers.IO) { repo.refreshNovelSearchCaptcha(s.query) }
        }
        if (seq != searchSeq) return@launch
        result.onSuccess { next ->
            if (next != null) {
                _ui.update { it.copy(searchCaptcha = SearchCaptchaState(next.challenge, next.image)) }
            } else {
                // 验证已免验证：直接重新搜索
                _ui.update { it.copy(searchCaptcha = null) }
                search(ContentKind.NOVEL, s.query)
            }
        }.onFailure { e ->
            _ui.update {
                it.copy(searchCaptcha = captcha.copy(submitting = false, error = e.message ?: "刷新失败，请重试"))
            }
        }
    }

    /** 搜索结果滚动到底加载下一页 */
    fun loadMoreSearch() = viewModelScope.launch {
        val s = _ui.value
        if (s.tabLoading || s.searchLoadingMore || s.searchEndReached) return@launch
        val seq = searchSeq
        _ui.update { it.copy(searchLoadingMore = true) }
        val result = runCatching {
            withContext(Dispatchers.IO) { fetchSearchPages(s.searchKind, s.query, s.searchRawOffset, s, maxPages = 3) }
        }
        if (seq != searchSeq) return@launch
        result.onSuccess { page ->
            _ui.update { st ->
                val merged = (st.searchResults + page.items).distinctBy { "${it.kind.value}:${it.pathWord}" }
                st.copy(
                    searchResults = reSort(merged, st),
                    searchRawOffset = page.rawOffset,
                    searchEndReached = page.end,
                    searchLoadingMore = false,
                )
            }
        }.onFailure { e ->
            if (e is BiliSearchCaptchaRequired) {
                _ui.update {
                    it.copy(
                        searchLoadingMore = false,
                        searchEndReached = true,
                        searchCaptcha = SearchCaptchaState(e.challenge, e.image),
                    )
                }
            } else {
                android.util.Log.e("BukaNet", "loadMoreSearch failed", e)
                _ui.update { it.copy(searchLoadingMore = false) }
            }
        }
    }

    /** 清空搜索词（保留筛选条件，若有筛选则展示筛选结果） */
    fun clearSearch() {
        searchSeq++
        searchJob?.cancel()
        clearSuggestions()
        _ui.update { it.copy(query = "", searchResults = emptyList(), searchRawOffset = 0, searchEndReached = false, tabLoading = false) }
    }

    private fun rerunSearchIfNeeded() {
        val s = _ui.value
        val active = s.searchTheme != null || s.searchStatus != SearchStatus.ALL || s.searchOrder != SearchOrder.DEFAULT
        if (s.query.isNotBlank() || active) search(s.searchKind, s.query)
        else _ui.update { it.copy(searchResults = emptyList(), searchRawOffset = 0, searchEndReached = false, tabLoading = false) }
    }

    fun setSearchTheme(theme: String?) {
        if (_ui.value.searchTheme == theme) return
        _ui.update { it.copy(searchTheme = theme) }
        rerunSearchIfNeeded()
    }

    fun setSearchStatus(status: SearchStatus) {
        if (_ui.value.searchStatus == status) return
        _ui.update { it.copy(searchStatus = status) }
        rerunSearchIfNeeded()
    }

    fun setSearchOrder(order: SearchOrder) {
        if (_ui.value.searchOrder == order) return
        _ui.update { it.copy(searchOrder = order) }
        rerunSearchIfNeeded()
    }

    /** 一次重置全部搜索筛选，只触发一次查询 */
    fun resetSearchFilters() {
        val s = _ui.value
        if (s.searchTheme == null && s.searchStatus == SearchStatus.ALL && s.searchOrder == SearchOrder.DEFAULT) return
        _ui.update {
            it.copy(
                searchTheme = null,
                searchStatus = SearchStatus.ALL,
                searchOrder = SearchOrder.DEFAULT,
            )
        }
        rerunSearchIfNeeded()
    }

    /** 输入联想：本地历史/热门/书架命中即时展示，再防抖拉取远端候选 */
    fun loadSuggestions(raw: String) {
        val q = raw.trim()
        suggestJob?.cancel()
        if (q.isBlank()) {
            _ui.update { it.copy(searchSuggestions = emptyList(), searchSuggesting = false) }
            return
        }
        val s = _ui.value
        val local = (s.searchHistory + HOT_KEYWORDS + s.favorites.map { it.title } + s.comicThemes.map { it.name })
            .filter { it.isNotBlank() && it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true) }
            .distinct()
            .take(6)
        _ui.update { it.copy(searchSuggestions = local, searchSuggesting = true) }
        val kind = s.searchKind
        suggestJob = viewModelScope.launch {
            delay(350)
            val remote = runCatching { withContext(Dispatchers.IO) { repo.suggestions(kind, q) } }
                .getOrDefault(emptyList())
            val merged = (local + remote)
                .filter { it.isNotBlank() && !it.equals(q, ignoreCase = true) }
                .distinct()
                .take(10)
            _ui.update {
                if (it.searchKind == kind) {
                    it.copy(searchSuggestions = merged, searchSuggesting = false)
                } else {
                    it
                }
            }
        }
    }

    fun clearSuggestions() {
        suggestJob?.cancel()
        _ui.update { it.copy(searchSuggestions = emptyList(), searchSuggesting = false) }
    }

    fun setSearchKind(kind: ContentKind) {
        val s = _ui.value
        if (s.searchKind == kind) return
        _ui.update { it.copy(searchKind = kind) }
        val active = s.query.isNotBlank() || (kind == ContentKind.COMIC &&
            (s.searchTheme != null || s.searchStatus != SearchStatus.ALL || s.searchOrder != SearchOrder.DEFAULT))
        if (active) search(kind, s.query)
        else _ui.update { it.copy(searchResults = emptyList(), searchRawOffset = 0, searchEndReached = false, tabLoading = false) }
    }

    fun clearSearchHistory() = viewModelScope.launch {
        runCatching { settingsStore.clearSearchHistory() }
    }

    // ---------- 全局主题 / 书架分组 / 资料修改 / 云端同步 ----------

    fun setThemeMode(mode: String) = viewModelScope.launch {
        runCatching { settingsStore.saveThemeMode(mode) }
    }

    fun addShelfGroup(name: String) = viewModelScope.launch {
        val n = name.trim()
        if (n.isNotEmpty()) runCatching { settingsStore.addShelfGroup(n) }
    }

    fun moveFavorites(keys: Set<String>, group: String) = viewModelScope.launch {
        if (keys.isEmpty()) return@launch
        withContext(Dispatchers.IO) { runCatching { repo.moveFavorites(keys, group) } }
        val label = group.trim()
        showShelfMessage(
            if (label.isEmpty()) "已移出分组（${keys.size} 部）" else "已移动 ${keys.size} 部到「$label」",
        )
    }

    fun updateNickname(nickname: String, onDone: (Result<Unit>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { repo.updateNickname(nickname) }
        withContext(Dispatchers.Main) { onDone(result) }
    }

    fun updateAvatar(bytes: ByteArray, onDone: (Result<String>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { repo.updateAvatar(bytes) }
        withContext(Dispatchers.Main) { onDone(result) }
    }

    /** 同步线上收藏 + 阅读进度 + 会员资料 */
    fun syncCloud(onDone: (Boolean) -> Unit = {}) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { repo.syncCloud() }
        showShelfMessage(if (result.isSuccess) "云端书架与阅读进度同步完成" else "同步失败：${result.exceptionOrNull()?.message ?: "网络异常"}")
        withContext(Dispatchers.Main) { onDone(result.isSuccess) }
    }

    fun login(username: String, password: String, onResult: (Result<*>) -> Unit) =
        viewModelScope.launch(Dispatchers.IO) {
            val result = repo.login(username, password)
            _ui.update { it.copy(loggedIn = result.isSuccess) }
            if (result.isSuccess) {
                runCatching { repo.syncRemoteShelf() }
                _ui.update { it.copy(avatar = repo.currentAvatar()) }
            }
            withContext(Dispatchers.Main) { onResult(result) }
        }

    fun register(username: String, password: String, onResult: (Result<*>) -> Unit) =
        viewModelScope.launch(Dispatchers.IO) {
            val result = repo.register(username, password)
            _ui.update { it.copy(loggedIn = result.isSuccess) }
            if (result.isSuccess) _ui.update { it.copy(avatar = repo.currentAvatar()) }
            withContext(Dispatchers.Main) { onResult(result) }
        }

    fun logout() = viewModelScope.launch(Dispatchers.IO) {
        repo.logout()
        _ui.update { it.copy(loggedIn = false, username = null, avatar = null) }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) = viewModelScope.launch {
        settingsStore.update(transform)
    }

    fun clearError() = _ui.update { it.copy(error = null) }

    fun deleteDownload(chapterUuid: String) = viewModelScope.launch {
        repo.deleteDownload(chapterUuid)
    }

    fun syncRemoteFavorites(kind: ContentKind) = viewModelScope.launch(Dispatchers.IO) {
        val remote = repo.remoteFavorites(kind)
        remote.forEach { repo.saveLocalFavorite(it) }
    }

    /** 删除收藏（本地 + 已登录时同步取消远端收藏） */
    fun removeFavorites(keys: Set<String>) = viewModelScope.launch {
        if (keys.isEmpty()) return@launch
        val targets = _ui.value.favorites.filter { it.key in keys }
        withContext(Dispatchers.IO) {
            targets.forEach { fav -> runCatching { repo.setFavorite(fav.toShelfItem(), collect = false) } }
        }
        showShelfMessage("已删除 ${targets.size} 部收藏")
    }

    /** 删除历史记录 */
    fun removeHistory(keys: Set<String>) = viewModelScope.launch {
        if (keys.isEmpty()) return@launch
        withContext(Dispatchers.IO) { keys.forEach { runCatching { repo.deleteHistory(it) } } }
        showShelfMessage("已清除 ${keys.size} 条阅读历史")
    }

    private fun showShelfMessage(msg: String) = viewModelScope.launch {
        _ui.update { it.copy(updateMessage = msg) }
        delay(2200)
        _ui.update { it.copy(updateMessage = null) }
    }

    private data class MainData(
        val favorites: List<FavoriteEntity>,
        val history: List<HistoryEntity>,
        val downloads: List<DownloadEntity>,
        val settings: ReaderSettings,
        val username: String?,
        val avatar: String?,
        val shelfSort: String?,
        val searchHistory: List<String> = emptyList(),
        val themeMode: String = "system",
        val shelfGroups: List<String> = emptyList(),
    )

    private companion object {
        const val SHELF_CHECK_INTERVAL_MS = 3 * 60 * 1000L
        const val SEARCH_PAGE_SIZE = 20
        const val NOVEL_PAGE_SIZE = 30
        val HOT_KEYWORDS = listOf("热血", "恋爱", "奇幻", "悬疑", "校园", "轻小说", "完结", "连载")
    }
}

private fun FavoriteEntity.toShelfItem(): ShelfItem = ShelfItem(
    kind = ContentKind.from(kind),
    pathWord = pathWord,
    uuid = uuid,
    title = title,
    cover = cover,
    author = author,
    lastChapter = lastChapter,
    lastChapterUuid = lastChapterUuid,
    updatedAt = updateAt,
)
