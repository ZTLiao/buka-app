package com.buka.reborn.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buka.reborn.data.local.DownloadEntity
import com.buka.reborn.data.local.FavoriteEntity
import com.buka.reborn.data.local.HistoryEntity
import com.buka.reborn.data.local.ReaderSettings
import com.buka.reborn.data.local.SettingsStore
import com.buka.reborn.data.repository.BukaRepository
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.domain.model.ShelfItem
import com.buka.reborn.domain.model.ShelfSort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MainUiState(
    val initializing: Boolean = true,
    val tabLoading: Boolean = false,
    val error: String? = null,
    val recommend: List<ShelfItem> = emptyList(),
    val hot: List<ShelfItem> = emptyList(),
    val recent: List<ShelfItem> = emptyList(),
    val novels: List<ShelfItem> = emptyList(),
    val searchResults: List<ShelfItem> = emptyList(),
    val searchKind: ContentKind = ContentKind.COMIC,
    val query: String = "",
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
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repo: BukaRepository,
    private val settingsStore: SettingsStore,
) : ViewModel() {

    private val _ui = MutableStateFlow(MainUiState())
    val ui: StateFlow<MainUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            repo.favoritesFlow.combine(repo.historyFlow) { f, h -> f to h }
                .combine(repo.downloadsFlow) { (f, h), d -> Triple(f, h, d) }
                .combine(settingsStore.settings) { (f, h, d), s -> MainData(f, h, d, s, null, null, null) }
                .combine(settingsStore.username) { data, u -> data.copy(username = u) }
                .combine(settingsStore.avatar) { data, a -> data.copy(avatar = a) }
                .combine(settingsStore.shelfSort) { data, s -> data.copy(shelfSort = s) }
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

    fun loadSection(section: Int) = viewModelScope.launch {
        _ui.update { it.copy(tabLoading = true, error = null) }
        val result = runCatching {
            withContext(Dispatchers.IO) {
                when (section) {
                    0 -> repo.recommend()
                    1 -> repo.hot()
                    2 -> repo.novels()
                    else -> repo.recent()
                }
            }
        }
        result.onSuccess { list ->
            _ui.update { s ->
                when (section) {
                    0 -> s.copy(recommend = list)
                    1 -> s.copy(hot = list)
                    2 -> s.copy(novels = list)
                    else -> s.copy(recent = list)
                }
            }
        }.onFailure { e ->
            android.util.Log.e("BukaNet", "loadSection($section) failed", e)
            _ui.update { it.copy(error = e.message ?: "网络异常") }
        }
        _ui.update { it.copy(tabLoading = false) }
    }

    fun search(kind: ContentKind, query: String) = viewModelScope.launch {
        _ui.update { it.copy(searchKind = kind, query = query, tabLoading = true, error = null) }
        runCatching { withContext(Dispatchers.IO) { repo.search(kind, query) } }
            .onSuccess { list -> _ui.update { it.copy(searchResults = list) } }
            .onFailure { e -> _ui.update { it.copy(error = e.message ?: "搜索失败") } }
        _ui.update { it.copy(tabLoading = false) }
    }

    fun setSearchKind(kind: ContentKind) {
        val query = _ui.value.query
        if (query.isNotBlank()) search(kind, query)
        else _ui.update { it.copy(searchKind = kind) }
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

    private data class MainData(
        val favorites: List<FavoriteEntity>,
        val history: List<HistoryEntity>,
        val downloads: List<DownloadEntity>,
        val settings: ReaderSettings,
        val username: String?,
        val avatar: String?,
        val shelfSort: String?,
    )

    private companion object {
        const val SHELF_CHECK_INTERVAL_MS = 3 * 60 * 1000L
    }
}
