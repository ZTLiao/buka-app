package com.buka.reborn.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buka.reborn.data.local.ReaderSettings
import com.buka.reborn.data.local.SettingsStore
import com.buka.reborn.data.repository.BukaRepository
import com.buka.reborn.domain.model.ChapterItem
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.domain.model.MangaReaderPage
import com.buka.reborn.domain.model.NovelTextPage
import com.buka.reborn.domain.model.ShelfItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class ReaderUiState(
    val kind: ContentKind = ContentKind.COMIC,
    val pathWord: String = "",
    val chapterUuid: String = "",
    val title: String = "",
    val manga: MangaReaderPage? = null,
    val novel: NovelTextPage? = null,
    val settings: ReaderSettings = ReaderSettings(),
    val loading: Boolean = true,
    val error: String? = null,
    /** 上次阅读位置（页码 / 段落序号），加载完成后填充，供界面恢复位置 */
    val restorePage: Int = 0,
    /** 全部章节（供阅读器目录抽屉跳转） */
    val chapters: List<ChapterItem> = emptyList(),
    val chaptersLoading: Boolean = false,
)

@HiltViewModel
class ReaderViewModel @Inject constructor(
    private val repo: BukaRepository,
    private val settingsStore: SettingsStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _ui = MutableStateFlow(
        ReaderUiState(
            kind = ContentKind.from(savedStateHandle["kind"] ?: "comic"),
            pathWord = savedStateHandle["pathWord"] ?: "",
            chapterUuid = savedStateHandle["chapterUuid"] ?: "",
            title = savedStateHandle["title"] ?: "",
        ),
    )
    val ui = _ui.asStateFlow()

    private var saveJob: Job? = null

    init {
        viewModelScope.launch {
            settingsStore.settings
                .catch { e -> android.util.Log.e("BukaNet", "reader settings flow failed", e) }
                .collect { s -> _ui.update { it.copy(settings = s) } }
        }
        load(_ui.value.chapterUuid)
        loadChapterList()
    }

    /** 加载章节目录（目录抽屉用，失败静默，不影响正文阅读）；拷贝漫画轻小说按当前卷加载 */
    fun loadChapterList(force: Boolean = false) = viewModelScope.launch {
        val state = _ui.value
        if (state.pathWord.isBlank() || state.chaptersLoading) return@launch
        if (!force && state.chapters.isNotEmpty()) return@launch
        _ui.update { it.copy(chaptersLoading = true) }
        val list = runCatching {
            withContext(Dispatchers.IO) { repo.novelCatalog(state.kind, state.pathWord, state.chapterUuid) }
        }.getOrDefault(emptyList())
        _ui.update { it.copy(chapters = list, chaptersLoading = false) }
    }

    fun load(uuid: String) = viewModelScope.launch {
        if (uuid.isBlank()) {
            _ui.update { it.copy(loading = false, error = "章节不存在") }
            return@launch
        }
        val state = _ui.value
        _ui.update { it.copy(chapterUuid = uuid, loading = true, error = null, manga = null, novel = null, restorePage = 0) }
        runCatching {
            withContext(Dispatchers.IO) {
                val progress = runCatching { repo.readingProgress(state.kind, state.pathWord) }.getOrNull()
                val sameChapter = progress?.chapterUuid == uuid
                if (state.kind == ContentKind.COMIC) {
                    // 已下载完成的章节优先走本地图片，无网络也能离线阅读
                    val local = runCatching { repo.localChapter(state.pathWord, uuid) }.getOrNull()
                    val page = if (local != null) {
                        MangaReaderPage(images = local.images, chapterTitle = local.chapterName)
                    } else {
                        repo.chapterContent(state.pathWord, uuid)
                    }
                    val restore = if (sameChapter) (progress?.page ?: 0).coerceAtLeast(0) else 0
                    _ui.update { it.copy(manga = page, restorePage = restore) }
                    repo.recordHistory(
                        ShelfItem(ContentKind.COMIC, state.pathWord, title = state.title),
                        uuid,
                        page.chapterTitle,
                        restore,
                    )
                } else {
                    val page = repo.novelVolume(state.pathWord, uuid)
                    val restore = if (sameChapter) (progress?.page ?: 0).coerceAtLeast(0) else 0
                    _ui.update { it.copy(novel = page, restorePage = restore) }
                    repo.recordHistory(
                        ShelfItem(ContentKind.NOVEL, state.pathWord, title = state.title),
                        uuid,
                        page.title,
                        restore,
                    )
                }
            }
        }.onFailure { e -> _ui.update { it.copy(error = e.message ?: "加载章节失败") } }
        _ui.update { it.copy(loading = false) }
        // 拷贝漫画轻小说跨卷切换时，目录跟随当前卷刷新
        val cur = _ui.value
        if (cur.kind == ContentKind.NOVEL && cur.chapters.none { it.uuid == uuid }) {
            loadChapterList(force = true)
        }
    }

    /** 记录阅读进度（页码 / 段落序号），400ms 防抖，不刷新历史排序时间 */
    fun saveProgress(page: Int) {
        val state = _ui.value
        val uuid = state.chapterUuid
        if (uuid.isBlank()) return
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(400)
            runCatching {
                withContext(Dispatchers.IO) {
                    val chapterName = state.manga?.chapterTitle?.ifBlank { null }
                        ?: state.novel?.title
                        ?: state.title
                    repo.recordHistoryPage(
                        ShelfItem(state.kind, state.pathWord, title = state.title),
                        uuid,
                        chapterName,
                        page.coerceAtLeast(0),
                    )
                }
            }
        }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) = viewModelScope.launch {
        runCatching { settingsStore.update(transform) }
    }
}
