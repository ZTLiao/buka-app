package com.buka.reborn.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buka.reborn.data.repository.BukaRepository
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.domain.model.RankAudience
import com.buka.reborn.domain.model.RankPeriod
import com.buka.reborn.domain.model.ShelfItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class RankUiState(
    val kind: ContentKind = ContentKind.COMIC,
    val period: RankPeriod = RankPeriod.WEEK,
    val audience: RankAudience = RankAudience.ALL,
    val items: List<ShelfItem> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val endReached: Boolean = false,
)

/** 排行榜：漫画 / 轻小说 × 日/周/月/总榜 × 全部/男频/女频 */
@HiltViewModel
class RankViewModel @Inject constructor(
    private val repo: BukaRepository,
) : ViewModel() {

    private val _ui = MutableStateFlow(RankUiState())
    val ui = _ui.asStateFlow()

    private var job: Job? = null

    init {
        reload()
    }

    fun setKind(kind: ContentKind) {
        if (_ui.value.kind == kind) return
        _ui.update { it.copy(kind = kind) }
        reload()
    }

    fun setPeriod(period: RankPeriod) {
        if (_ui.value.period == period) return
        _ui.update { it.copy(period = period) }
        reload()
    }

    fun setAudience(audience: RankAudience) {
        if (_ui.value.audience == audience) return
        _ui.update { it.copy(audience = audience) }
        reload()
    }

    /** 切换筛选 / 重试时重新拉第一页 */
    fun reload() {
        job?.cancel()
        val s = _ui.value
        _ui.update {
            it.copy(loading = true, loadingMore = false, error = null, endReached = false, items = emptyList())
        }
        job = viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    repo.ranking(s.kind, s.period.value, s.audience.value, offset = 0)
                }
            }
            result.onSuccess { list ->
                _ui.update {
                    if (it.kind != s.kind || it.period != s.period || it.audience != s.audience) it
                    else it.copy(loading = false, items = list, endReached = list.size < PAGE_SIZE)
                }
            }.onFailure { e ->
                android.util.Log.e("BukaNet", "rank load failed", e)
                _ui.update {
                    if (it.kind != s.kind || it.period != s.period || it.audience != s.audience) it
                    else it.copy(loading = false, error = e.message ?: "网络异常")
                }
            }
        }
    }

    /** 滚动到底部时加载下一页 */
    fun loadMore() {
        val s = _ui.value
        if (s.loading || s.loadingMore || s.endReached) return
        _ui.update { it.copy(loadingMore = true) }
        job = viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    repo.ranking(s.kind, s.period.value, s.audience.value, offset = s.items.size)
                }
            }
            result.onSuccess { list ->
                _ui.update { state ->
                    if (state.kind != s.kind || state.period != s.period || state.audience != s.audience) state
                    else state.copy(
                        loadingMore = false,
                        items = state.items + list,
                        endReached = list.size < PAGE_SIZE,
                    )
                }
            }.onFailure { e ->
                android.util.Log.e("BukaNet", "rank loadMore failed", e)
                _ui.update {
                    if (it.kind != s.kind || it.period != s.period || it.audience != s.audience) it
                    else it.copy(loadingMore = false)
                }
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 21
    }
}
