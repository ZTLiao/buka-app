package com.buka.reborn.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton

val Context.bukaSettings: DataStore<Preferences> by preferencesDataStore(name = "buka_settings")

enum class ReadMode(val value: String) {
    HORZ("horz"), VERT("vert"), PAGE("page");

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.value == value } ?: HORZ
    }
}

data class ReaderSettings(
    val readMode: ReadMode = ReadMode.HORZ,
    val vertFlow: Boolean = false,       // 原版 read_vert_mode: slide / flow
    val brightness: Float = 1f,
    val fontSize: Int = 18,
    val lineHeight: Int = 28,
    val paragraphSpacing: Int = 8,
    val margin: Int = 16,
    val reverseChapterOrder: Boolean = false,
    val showInfoBar: Boolean = true,
    val leftHandMode: Boolean = false,  // 原版 左手模式 / 右手模式
    val blueScreen: Boolean = false,    // 原版 蓝屏护眼
    val regionAuto: Boolean = true,
    val mainland: Boolean = false,
    val novelTheme: Int = 0,            // 轻小说背景：0 浅灰 / 1 米黄 / 2 夜间
)

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext context: Context) {

    private val store = context.bukaSettings

    val settings: Flow<ReaderSettings> = store.data.map { p ->
        ReaderSettings(
            readMode = ReadMode.from(p[READ_MODE]),
            vertFlow = p[VERT_FLOW] ?: false,
            brightness = p[BRIGHTNESS] ?: 1f,
            fontSize = p[FONT_SIZE] ?: 18,
            lineHeight = p[LINE_HEIGHT] ?: 28,
            paragraphSpacing = p[PARAGRAPH_SPACING] ?: 8,
            margin = p[MARGIN] ?: 16,
            reverseChapterOrder = p[REVERSE_ORDER] ?: false,
            showInfoBar = p[SHOW_INFO] ?: true,
            leftHandMode = p[LEFT_HAND] ?: false,
            blueScreen = p[BLUE_SCREEN] ?: false,
            regionAuto = p[REGION_AUTO] ?: true,
            mainland = p[MAINLAND] ?: false,
            novelTheme = p[NOVEL_THEME] ?: 0,
        )
    }

    val pseudoId: Flow<String?> = store.data.map { it[PSEUDO_ID] }
    val token: Flow<String?> = store.data.map { it[TOKEN] }
    val username: Flow<String?> = store.data.map { it[USERNAME] }
    val avatar: Flow<String?> = store.data.map { it[AVATAR] }

    /** 书架排序方式，默认按作品更新时间 */
    val shelfSort: Flow<String> = store.data.map { it[SHELF_SORT] ?: com.buka.reborn.domain.model.ShelfSort.UPDATED.value }

    /** 搜索历史：最新在前，最多 12 条 */
    val searchHistory: Flow<List<String>> = store.data.map { p ->
        p[SEARCH_HISTORY].orEmpty()
            .split(SEARCH_HISTORY_SEP)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    /** 全局主题：system / light / dark */
    val themeMode: Flow<String> = store.data.map { it[THEME_MODE] ?: "system" }

    suspend fun saveThemeMode(value: String) = store.edit { it[THEME_MODE] = value }

    /** 书架自定义分组名（不含默认的「未分组」空串） */
    val shelfGroups: Flow<List<String>> = store.data.map { p ->
        p[SHELF_GROUPS].orEmpty()
            .split(SHELF_GROUP_SEP)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    suspend fun addShelfGroup(name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        store.edit { p ->
            val old = p[SHELF_GROUPS].orEmpty()
                .split(SHELF_GROUP_SEP)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (old.none { it == n }) p[SHELF_GROUPS] = (old + n).joinToString(SHELF_GROUP_SEP)
        }
    }

    /** 已点赞评论 id 集合（本地持久化） */
    val likedComments: Flow<Set<String>> = store.data.map { it[LIKED_COMMENTS].orEmpty() }

    suspend fun toggleCommentLike(id: String): Boolean {
        if (id.isBlank()) return false
        var liked = false
        store.edit { p ->
            val old = p[LIKED_COMMENTS].orEmpty()
            val next = if (id in old) {
                liked = false
                old - id
            } else {
                liked = true
                old + id
            }
            p[LIKED_COMMENTS] = next
        }
        return liked
    }

    suspend fun saveShelfSort(value: String) = store.edit { it[SHELF_SORT] = value }

    suspend fun addSearchHistory(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        store.edit { p ->
            val old = p[SEARCH_HISTORY].orEmpty()
                .split(SEARCH_HISTORY_SEP)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val next = (listOf(q) + old.filter { !it.equals(q, ignoreCase = true) }).take(12)
            p[SEARCH_HISTORY] = next.joinToString(SEARCH_HISTORY_SEP)
        }
    }

    suspend fun clearSearchHistory() = store.edit { it[SEARCH_HISTORY] = "" }

    suspend fun savePseudoId(value: String) = store.edit { it[PSEUDO_ID] = value }
    suspend fun saveToken(value: String) = store.edit { it[TOKEN] = value }
    suspend fun saveUsername(value: String) = store.edit { it[USERNAME] = value }
    suspend fun saveAvatar(value: String) = store.edit { it[AVATAR] = value }

    suspend fun update(transform: (ReaderSettings) -> ReaderSettings) {
        store.edit { p ->
            val current = ReaderSettings(
                readMode = ReadMode.from(p[READ_MODE]),
                vertFlow = p[VERT_FLOW] ?: false,
                brightness = p[BRIGHTNESS] ?: 1f,
                fontSize = p[FONT_SIZE] ?: 18,
                lineHeight = p[LINE_HEIGHT] ?: 28,
                paragraphSpacing = p[PARAGRAPH_SPACING] ?: 8,
                margin = p[MARGIN] ?: 16,
                reverseChapterOrder = p[REVERSE_ORDER] ?: false,
                showInfoBar = p[SHOW_INFO] ?: true,
                regionAuto = p[REGION_AUTO] ?: true,
                mainland = p[MAINLAND] ?: false,
                novelTheme = p[NOVEL_THEME] ?: 0,
            )
            val next = transform(current)
            p[READ_MODE] = next.readMode.value
            p[VERT_FLOW] = next.vertFlow
            p[BRIGHTNESS] = next.brightness
            p[FONT_SIZE] = next.fontSize
            p[LINE_HEIGHT] = next.lineHeight
            p[PARAGRAPH_SPACING] = next.paragraphSpacing
            p[MARGIN] = next.margin
            p[REVERSE_ORDER] = next.reverseChapterOrder
            p[SHOW_INFO] = next.showInfoBar
            p[LEFT_HAND] = next.leftHandMode
            p[BLUE_SCREEN] = next.blueScreen
            p[REGION_AUTO] = next.regionAuto
            p[MAINLAND] = next.mainland
            p[NOVEL_THEME] = next.novelTheme
        }
    }

    companion object {
        private val READ_MODE = stringPreferencesKey("read_mode")
        private val VERT_FLOW = booleanPreferencesKey("read_vert_flow")
        private val BRIGHTNESS = floatPreferencesKey("brightness")
        private val FONT_SIZE = intPreferencesKey("font_size")
        private val LINE_HEIGHT = intPreferencesKey("line_height")
        private val PARAGRAPH_SPACING = intPreferencesKey("paragraph_spacing")
        private val MARGIN = intPreferencesKey("novel_margin")
        private val REVERSE_ORDER = booleanPreferencesKey("chapter_reverse")
        private val SHOW_INFO = booleanPreferencesKey("show_info")
        private val LEFT_HAND = booleanPreferencesKey("left_hand_mode")
        private val BLUE_SCREEN = booleanPreferencesKey("blue_screen")
        private val REGION_AUTO = booleanPreferencesKey("region_auto")
        private val MAINLAND = booleanPreferencesKey("mainland")
        private val NOVEL_THEME = intPreferencesKey("novel_theme")
        private val PSEUDO_ID = stringPreferencesKey("pseudo_id")
        private val TOKEN = stringPreferencesKey("token")
        private val USERNAME = stringPreferencesKey("username")
        private val AVATAR = stringPreferencesKey("avatar")
        private val SHELF_SORT = stringPreferencesKey("shelf_sort")
        private val SEARCH_HISTORY = stringPreferencesKey("search_history")
        private const val SEARCH_HISTORY_SEP = "\u0001"
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val SHELF_GROUPS = stringPreferencesKey("shelf_groups")
        private const val SHELF_GROUP_SEP = "\u0002"
        private val LIKED_COMMENTS = stringSetPreferencesKey("liked_comments")
    }
}
