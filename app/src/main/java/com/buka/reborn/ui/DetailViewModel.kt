package com.buka.reborn.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buka.reborn.data.repository.BukaRepository
import com.buka.reborn.domain.model.ChapterItem
import com.buka.reborn.domain.model.CommentItem
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.domain.model.DetailPage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class DetailUiState(
    val kind: ContentKind = ContentKind.COMIC,
    val pathWord: String = "",
    val title: String = "",
    val detail: DetailPage? = null,
    val chapters: List<ChapterItem> = emptyList(),
    val groupPath: String = "default",
    val loading: Boolean = true,
    val error: String? = null,
    val collected: Boolean = false,
    val comments: List<CommentItem> = emptyList(),
    val commentsLoading: Boolean = false,
    val downloadMessage: String? = null,
)

@HiltViewModel
class DetailViewModel @Inject constructor(
    private val repo: BukaRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _ui = MutableStateFlow(
        DetailUiState(
            kind = ContentKind.from(savedStateHandle["kind"] ?: "comic"),
            pathWord = savedStateHandle["pathWord"] ?: "",
            title = savedStateHandle["title"] ?: "",
        ),
    )
    val ui = _ui.asStateFlow()

    init { load() }

    fun load(groupPath: String? = null, offset: Int = 0) = viewModelScope.launch {
        val kind = _ui.value.kind
        val path = _ui.value.pathWord
        _ui.update { it.copy(loading = true, error = null) }
        runCatching {
            withContext(Dispatchers.IO) {
                if (offset == 0 && groupPath == null) {
                    val detail = repo.detail(kind, path)
                    val collected = repo.isFavorite(kind, path)
                    // 已收藏的作品顺手刷新最新章节 / 更新时间，供书架排序与“有更新”标记
                    if (collected) runCatching { repo.saveLocalFavorite(detail.item) }
                    _ui.update {
                        it.copy(
                            detail = detail,
                            chapters = detail.chapters,
                            groupPath = detail.groups.firstOrNull()?.pathWord ?: "default",
                            collected = collected,
                        )
                    }
                } else {
                    val g = groupPath ?: _ui.value.groupPath
                    val more = repo.chapters(kind, path, g, offset)
                    _ui.update { it.copy(groupPath = g, chapters = it.chapters + more) }
                }
            }
        }.onFailure { e -> _ui.update { it.copy(error = e.message ?: "加载失败") } }
        _ui.update { it.copy(loading = false) }
    }

    fun toggleFavorite() = viewModelScope.launch {
        val state = _ui.value
        val item = state.detail?.item ?: return@launch
        val next = !state.collected
        repo.setFavorite(item, next)
        _ui.update { it.copy(collected = next) }
    }

    fun loadComments(offset: Int = 0) = viewModelScope.launch {
        val state = _ui.value
        val uuid = state.detail?.item?.uuid.orEmpty()
        if (uuid.isBlank()) return@launch
        _ui.update { it.copy(commentsLoading = true) }
        val rows = runCatching { withContext(Dispatchers.IO) { repo.comments(state.kind, uuid, offset) } }
            .getOrDefault(emptyList())
        _ui.update {
            it.copy(
                comments = if (offset == 0) rows else it.comments + rows,
                commentsLoading = false,
            )
        }
    }

    fun downloadChapter(ch: ChapterItem) = viewModelScope.launch {
        val state = _ui.value
        _ui.update { it.copy(downloadMessage = "开始下载 ${ch.name}") }
        withContext(Dispatchers.IO) {
            repo.downloadChapter(
                title = state.detail?.item?.title ?: state.title,
                pathWord = state.pathWord,
                chapterUuid = ch.uuid,
                chapterName = ch.name,
            )
        }.onSuccess {
            _ui.update { s -> s.copy(downloadMessage = "已下载 ${ch.name}") }
        }.onFailure { e ->
            _ui.update { s -> s.copy(downloadMessage = "下载失败：${e.message ?: "网络异常"}") }
        }
    }

    fun clearDownloadMessage() = _ui.update { it.copy(downloadMessage = null) }
}
