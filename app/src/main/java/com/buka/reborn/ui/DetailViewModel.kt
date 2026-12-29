package com.buka.reborn.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buka.reborn.data.local.SettingsStore
import com.buka.reborn.data.repository.BukaRepository
import com.buka.reborn.domain.model.ChapterItem
import com.buka.reborn.domain.model.CommentItem
import com.buka.reborn.domain.model.CommentSort
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.domain.model.DetailPage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    /** 当前分组的章节总数（来自分组信息，0 表示未知） */
    val chapterTotal: Int = 0,
    /** 正在首次加载 / 切换分组 */
    val loading: Boolean = true,
    val loadingMoreChapters: Boolean = false,
    val chaptersEndReached: Boolean = false,
    val error: String? = null,
    val collected: Boolean = false,
    val comments: List<CommentItem> = emptyList(),
    val commentsLoading: Boolean = false,
    val commentsLoadingMore: Boolean = false,
    val commentsEndReached: Boolean = false,
    /** 评论输入框内容 */
    val commentInput: String = "",
    /** 正在发表评论 */
    val postingComment: Boolean = false,
    /** 发表评论结果提示 */
    val commentMessage: String? = null,
    /** 当前是否已登录 */
    val loggedIn: Boolean = false,
    /** 评论排序：热度 / 最新 */
    val commentSort: CommentSort = CommentSort.LATEST,
    /** 正在回复的评论（为空 = 发表新评论） */
    val replyingTo: CommentItem? = null,
    /** 本地已点赞评论 id 集合 */
    val likedCommentIds: Set<String> = emptySet(),
    val downloadMessage: String? = null,
    /** 收藏等轻操作的结果提示 */
    val actionMessage: String? = null,
    /** 上次读到的章节 uuid（本地历史），为空表示未读过 */
    val readChapterUuid: String = "",
    /** 上次读到的章节名 */
    val readChapterName: String = "",
    /** 拷贝漫画轻小说：按卷懒加载的章节（key=卷 id）；哔哩轻小说使用 chapters */
    val volumeChapters: Map<String, List<ChapterItem>> = emptyMap(),
    val volumeLoading: Set<String> = emptySet(),
    /** 是否按卷懒加载章节（拷贝漫画轻小说） */
    val lazyNovelVolumes: Boolean = false,
)

@HiltViewModel
class DetailViewModel @Inject constructor(
    private val repo: BukaRepository,
    private val settingsStore: SettingsStore,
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

    init {
        load()
        viewModelScope.launch {
            repo.loggedInFlow.collect { logged -> _ui.update { it.copy(loggedIn = logged) } }
        }
        viewModelScope.launch {
            settingsStore.likedComments.collect { ids -> _ui.update { it.copy(likedCommentIds = ids) } }
        }
    }

    /**
     * 加载详情：
     *  - groupPath == null：首次加载（详情 + 首组章节）
     *  - groupPath != null：切换分组（清空旧章节，重新拉该组第一页）
     */
    fun load(groupPath: String? = null) = viewModelScope.launch {
        val kind = _ui.value.kind
        val path = _ui.value.pathWord
        if (groupPath != null) {
            loadGroup(kind, path, groupPath)
            return@launch
        }
        _ui.update {
            it.copy(
                loading = true,
                error = null,
                volumeChapters = emptyMap(),
                volumeLoading = emptySet(),
                lazyNovelVolumes = false,
            )
        }
        val result = runCatching {
            withContext(Dispatchers.IO) {
                val detail = repo.detail(kind, path)
                val collected = repo.isFavorite(kind, path)
                // 已收藏的作品顺手刷新最新章节 / 更新时间，供书架排序与“有更新”标记
                if (collected) runCatching { repo.saveLocalFavorite(detail.item) }
                detail to collected
            }
        }
        result.onSuccess { (detail, collected) ->
            val firstGroup = detail.groups.firstOrNull()?.pathWord ?: "default"
            val total = detail.groups.firstOrNull { it.pathWord == firstGroup }?.count ?: 0
            val end = isEndReached(kind, detail.chapters.size, total, loadedPageSize = detail.chapters.size)
            val lazyVolumes = kind == ContentKind.NOVEL && repo.isCopyNovel(path)
            _ui.update {
                it.copy(
                    detail = detail,
                    chapters = detail.chapters,
                    chapterTotal = total,
                    chaptersEndReached = end || kind == ContentKind.NOVEL,
                    groupPath = firstGroup,
                    collected = collected,
                    loading = false,
                    lazyNovelVolumes = lazyVolumes,
                )
            }
            // 拷贝漫画轻小说章节按卷懒加载：默认先拉第一卷
            if (lazyVolumes && firstGroup.isNotBlank()) loadNovelVolume(firstGroup)
            // 详情接口没带相关推荐时，异步补一份同类型热门推荐（不阻塞首屏）
            if (detail.suggestions.isEmpty()) {
                val related = runCatching {
                    withContext(Dispatchers.IO) { repo.related(kind, path) }
                }.getOrDefault(emptyList())
                if (related.isNotEmpty()) {
                    _ui.update { st ->
                        if (st.detail?.item?.pathWord == path) {
                            st.copy(detail = st.detail.copy(suggestions = related))
                        } else {
                            st
                        }
                    }
                }
            }
        }.onFailure { e ->
            _ui.update { it.copy(loading = false, error = e.message ?: "加载失败") }
        }
        refreshProgress()
    }

    /** 拷贝漫画轻小说：按需加载某卷章节（已加载或加载中则跳过） */
    fun loadNovelVolume(volumeId: String) = viewModelScope.launch {
        val s = _ui.value
        if (s.kind != ContentKind.NOVEL || volumeId.isBlank()) return@launch
        if (s.volumeChapters.containsKey(volumeId) || volumeId in s.volumeLoading) return@launch
        _ui.update { it.copy(volumeLoading = it.volumeLoading + volumeId) }
        val list = runCatching {
            withContext(Dispatchers.IO) { repo.chapters(ContentKind.NOVEL, s.pathWord, volumeId, 0) }
        }.getOrDefault(emptyList())
        _ui.update {
            it.copy(
                volumeChapters = it.volumeChapters + (volumeId to list),
                volumeLoading = it.volumeLoading - volumeId,
            )
        }
    }

    /** 切换章节分组：替换章节列表，不再把新组章节追加到旧列表后面 */
    private suspend fun loadGroup(kind: ContentKind, path: String, groupPath: String) {
        val detail = _ui.value.detail
        val total = detail?.groups?.firstOrNull { it.pathWord == groupPath }?.count ?: 0
        _ui.update {
            it.copy(
                loading = true,
                error = null,
                groupPath = groupPath,
                chapters = emptyList(),
                chapterTotal = total,
                chaptersEndReached = false,
                loadingMoreChapters = false,
            )
        }
        val result = runCatching {
            withContext(Dispatchers.IO) { repo.chapters(kind, path, groupPath, 0) }
        }
        result.onSuccess { list ->
            if (_ui.value.groupPath != groupPath) return@onSuccess
            val end = isEndReached(kind, list.size, total, loadedPageSize = list.size)
            _ui.update {
                it.copy(
                    chapters = list,
                    chaptersEndReached = end || kind == ContentKind.NOVEL,
                    loading = false,
                )
            }
        }.onFailure { e ->
            if (_ui.value.groupPath == groupPath) {
                _ui.update { it.copy(loading = false, error = e.message ?: "加载失败") }
            }
        }
    }

    /** 漫画章节滚动到底时自动加载下一页 */
    fun loadMoreChapters() = viewModelScope.launch {
        val s = _ui.value
        if (s.kind != ContentKind.COMIC) return@launch
        if (s.loading || s.loadingMoreChapters || s.chaptersEndReached || s.chapters.isEmpty()) return@launch
        val group = s.groupPath
        val offset = s.chapters.size
        _ui.update { it.copy(loadingMoreChapters = true) }
        val result = runCatching {
            withContext(Dispatchers.IO) { repo.chapters(s.kind, s.pathWord, group, offset) }
        }
        result.onSuccess { more ->
            _ui.update { st ->
                if (st.groupPath != group) return@update st
                val merged = st.chapters + more.filter { m -> st.chapters.none { it.uuid == m.uuid } }
                val end = more.isEmpty() ||
                    (st.chapterTotal > 0 && merged.size >= st.chapterTotal) ||
                    (st.chapterTotal == 0 && more.size < CHAPTER_PAGE_SIZE)
                st.copy(
                    chapters = merged,
                    loadingMoreChapters = false,
                    chaptersEndReached = end,
                )
            }
        }.onFailure { e ->
            android.util.Log.e("BukaNet", "loadMoreChapters failed", e)
            _ui.update { it.copy(loadingMoreChapters = false) }
        }
    }

    /** 是否还有下一页章节 */
    private fun isEndReached(kind: ContentKind, loaded: Int, total: Int, loadedPageSize: Int): Boolean {
        if (kind != ContentKind.COMIC) return true
        if (loaded == 0) return true
        if (total > 0) return loaded >= total
        return loadedPageSize < CHAPTER_PAGE_SIZE
    }

    /** 返回详情页时刷新阅读进度（从阅读器返回后“看到这里 / 继续阅读”保持同步） */
    fun refreshProgress() = viewModelScope.launch {
        val s = _ui.value
        val progress = runCatching {
            withContext(Dispatchers.IO) { repo.readingProgress(s.kind, s.pathWord) }
        }.getOrNull()
        _ui.update {
            it.copy(
                readChapterUuid = progress?.chapterUuid.orEmpty(),
                readChapterName = progress?.chapterName.orEmpty(),
            )
        }
    }

    fun toggleFavorite() = viewModelScope.launch {
        val state = _ui.value
        val item = state.detail?.item ?: return@launch
        val next = !state.collected
        repo.setFavorite(item, next)
        _ui.update {
            it.copy(
                collected = next,
                actionMessage = if (next) "已收藏，可在书架中查看" else "已取消收藏",
            )
        }
    }

    fun clearActionMessage() = _ui.update { it.copy(actionMessage = null) }

    fun loadComments(offset: Int = 0) = viewModelScope.launch {
        val state = _ui.value
        val item = state.detail?.item
        // 漫画 uuid=作品 id；哔哩轻小说用最新章节地址（含 cid），拷贝漫画轻小说用作品 uuid
        val ref = when {
            state.kind == ContentKind.NOVEL -> {
                val last = item?.lastChapterUuid.orEmpty()
                if (last.contains("/novel/")) last else item?.uuid.orEmpty()
            }
            else -> item?.uuid.orEmpty()
        }
        if (ref.isBlank()) return@launch
        if (state.commentsLoading || state.commentsLoadingMore) return@launch
        if (offset > 0 && state.commentsEndReached) return@launch
        if (offset > 0) {
            _ui.update { it.copy(commentsLoadingMore = true) }
        } else {
            _ui.update { it.copy(commentsLoading = true) }
        }
        val rows = runCatching { withContext(Dispatchers.IO) { repo.comments(state.kind, ref, offset) } }
            .getOrDefault(emptyList())
        val pageSize = if (state.kind == ContentKind.NOVEL && ref.contains("/novel/")) 5 else 20
        _ui.update {
            it.copy(
                comments = if (offset == 0) rows else (it.comments + rows).distinctBy { c -> c.stableId },
                commentsLoading = false,
                commentsLoadingMore = false,
                commentsEndReached = rows.size < pageSize,
            )
        }
    }

    fun setCommentSort(sort: CommentSort) = _ui.update { it.copy(commentSort = sort) }

    /** 点击「回复」：记录回复目标，底部输入框切换为回复模式 */
    fun startReply(comment: CommentItem) = _ui.update { it.copy(replyingTo = comment) }

    fun cancelReply() = _ui.update { it.copy(replyingTo = null) }

    /** 点赞 / 取消点赞（本地交互并持久化，服务端未开放点赞写接口） */
    fun toggleLikeComment(comment: CommentItem) = viewModelScope.launch {
        runCatching { settingsStore.toggleCommentLike(comment.stableId) }
    }

    /** 评论滚动到底时自动加载下一页 */
    fun loadMoreComments() {
        val s = _ui.value
        if (s.comments.isEmpty() || s.commentsLoading || s.commentsLoadingMore || s.commentsEndReached) return
        loadComments(offset = s.comments.size)
    }

    fun setCommentInput(text: String) = _ui.update { it.copy(commentInput = text.take(200)) }

    /** 发表漫画评论 / 回复（仅拷贝漫画来源；需登录；长度 3-200 字） */
    fun sendComment() = viewModelScope.launch {
        val state = _ui.value
        val detail = state.detail ?: return@launch
        val text = state.commentInput.trim()
        val target = state.replyingTo
        if (state.kind != ContentKind.COMIC || state.postingComment) return@launch
        if (text.isEmpty()) return@launch
        if (!repo.isLoggedIn()) {
            _ui.update { it.copy(commentMessage = "请先登录后再发表评论") }
            return@launch
        }
        if (text.length < 3) {
            _ui.update { it.copy(commentMessage = "评论长度需为 3-200 字") }
            return@launch
        }
        _ui.update { it.copy(postingComment = true) }
        val result = runCatching {
            withContext(Dispatchers.IO) {
                repo.postComicComment(
                    comicId = detail.item.uuid,
                    content = text,
                    replyId = target?.replyTargetId?.takeIf { it.isNotBlank() },
                )
            }
        }
        result.onSuccess {
            val wasReply = target != null
            val localReply = CommentItem(
                author = repo.currentUsername()?.takeIf { it.isNotBlank() } ?: "我",
                content = text,
                time = "刚刚",
                likes = 0,
                replyTo = target?.author.orEmpty(),
            )
            _ui.update { st ->
                st.copy(
                    postingComment = false,
                    commentInput = "",
                    replyingTo = null,
                    commentMessage = if (wasReply) "回复成功" else "评论发表成功",
                    comments = if (wasReply && target != null) {
                        appendReply(st.comments, target.stableId, localReply)
                    } else {
                        st.comments
                    },
                )
            }
            // 新评论重新拉第一页，让服务端评论尽快出现在列表里
            if (!wasReply && state.kind == ContentKind.COMIC) loadComments(offset = 0)
        }.onFailure { e ->
            android.util.Log.e("BukaNet", "postComment failed", e)
            _ui.update {
                it.copy(
                    postingComment = false,
                    commentMessage = "发表失败：${e.message?.takeIf { m -> m.isNotBlank() } ?: "网络异常"}",
                )
            }
        }
    }

    /** 把新回复挂到目标评论（或其楼中楼）下 */
    private fun appendReply(
        list: List<CommentItem>,
        targetId: String,
        reply: CommentItem,
    ): List<CommentItem> = list.map { c ->
        when {
            c.stableId == targetId -> c.copy(replies = c.replies + reply)
            c.replies.any { it.stableId == targetId } -> c.copy(
                replies = c.replies.map { r -> if (r.stableId == targetId) r.copy(replies = r.replies + reply) else r },
            )
            else -> c
        }
    }

    fun clearCommentMessage() = _ui.update { it.copy(commentMessage = null) }

    fun downloadChapter(ch: ChapterItem) {
        val state = _ui.value
        _ui.update { it.copy(downloadMessage = "开始下载 ${ch.name}，可离开页面继续下载") }
        // 后台作用域执行：离开详情页不会中断下载
        repo.launchBackgroundDownload(
            title = state.detail?.item?.title ?: state.title,
            pathWord = state.pathWord,
            chapterUuid = ch.uuid,
            chapterName = ch.name,
        ) { result ->
            result.onSuccess {
                _ui.update { s -> s.copy(downloadMessage = "已下载 ${ch.name}") }
            }.onFailure { e ->
                _ui.update { s -> s.copy(downloadMessage = "下载失败：${e.message ?: "网络异常"}") }
            }
        }
    }

    fun clearDownloadMessage() = _ui.update { it.copy(downloadMessage = null) }

    private companion object {
        const val CHAPTER_PAGE_SIZE = 100
    }
}
