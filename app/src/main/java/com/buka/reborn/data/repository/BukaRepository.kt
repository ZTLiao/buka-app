package com.buka.reborn.data.repository

import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import com.buka.reborn.data.local.BukaDao
import com.buka.reborn.data.local.DownloadEntity
import com.buka.reborn.data.local.FavoriteEntity
import com.buka.reborn.data.local.HistoryEntity
import com.buka.reborn.data.local.SettingsStore
import com.buka.reborn.data.remote.CopyApiClient
import com.buka.reborn.data.remote.CopyService
import com.buka.reborn.data.remote.bili.BiliNovelClient
import com.buka.reborn.data.remote.bili.BiliNovelParser
import com.buka.reborn.data.remote.bili.BiliSearchCaptchaRequired
import com.buka.reborn.data.remote.dto.*
import com.buka.reborn.data.remote.protocol.CopyProtocol
import com.buka.reborn.domain.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.charset.Charset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 业务仓库：将 CopyManga 漫画/轻小说接口数据映射为 iBuka 原有的数据模型，
 * 并维护本地收藏、阅读历史与下载记录。
 */
@Singleton
private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

class BukaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: CopyApiClient,
    private val bili: BiliNovelClient,
    private val dao: BukaDao,
    private val settings: SettingsStore,
) {

    suspend fun initialize() {
        val pseudo = settings.pseudoId.firstOrNull()
        val token = settings.token.firstOrNull()
        val realAndroidId = runCatching {
            android.provider.Settings.Secure.getString(
                context.contentResolver,
                android.provider.Settings.Secure.ANDROID_ID,
            ).orEmpty()
        }.getOrDefault("")
        CopyProtocol.initDevice(realAndroidId, pseudo, token)
        if (pseudo == null) settings.savePseudoId(CopyProtocol.pseudoId)
        runCatching { api.discoverNodes() }
    }

    val currentHost: String get() = api.currentHost

    val favoritesFlow: Flow<List<FavoriteEntity>> = dao.favorites()
    val historyFlow: Flow<List<HistoryEntity>> = dao.history()
    val downloadsFlow = dao.downloads()

    suspend fun recommend(offset: Int = 0): List<ShelfItem> =
        api.request { it.recs(pos = "3200102", limit = 21, offset = offset) }
            .list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.COMIC) }
            .ifEmpty {
                api.request { it.comics(limit = 21, offset = offset, ordering = "-datetime_updated") }
                    .list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.COMIC) }
            }

    /**
     * 热门连载（首页 section）：人气榜。
     * （已移除时间维度筛选胶囊，对齐原版首屏体验）
     */
    suspend fun hot(offset: Int = 0): List<ShelfItem> =
        api.request { it.ranks(dateType = null, limit = 21, offset = offset) }
            .list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.COMIC) }

    /**
     * 轻小说列表（首页文库 tab / 排行榜轻小说）：来自哔哩轻小说（免登录）。
     *  - novels(offset)：文库最新入库 / 最近更新，每页 30 本
     *  - ranking(NOVEL, period)：映射到站点榜类型
     */
    suspend fun novels(offset: Int = 0): List<ShelfItem> {
        val page = offset / BILI_PAGE_SIZE + 1
        val html = bili.fetchHtml("/wenku/lastupdate_0_0_0_0_0_0_0_0_${page}_0.html")
        return BiliNovelParser.parseBookList(html).map { it.toShelfItem() }
    }

    /**
     * 排行榜（对齐拷贝漫画 App）：
     *  - 漫画 type=1，轻小说 type=5（走 CopyManga）
     *  - 轻小说额外映射到哔哩轻小说站点榜：day/week/month/total × 男/女/全部
     */
    suspend fun ranking(
        kind: ContentKind,
        period: String,
        audience: String?,
        offset: Int = 0,
    ): List<ShelfItem> {
        if (kind == ContentKind.NOVEL) {
            val rankType = biliRankType(period, audience)
            val page = offset / BILI_PAGE_SIZE + 1
            val html = bili.fetchHtml("/topfull/$rankType/$page.html")
            return BiliNovelParser.parseBookList(html).map { it.toShelfItem() }
        }
        return api.request {
            it.ranks(type = 1, dateType = period, audienceType = audience, limit = 21, offset = offset)
        }.list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.COMIC) }
    }

    /** period(day/week/month/total) × audience(male/female/null) → bilinovel topfull 榜类型段 */
    private fun biliRankType(period: String, audience: String?): String = when (period) {
        "day" -> if (audience == "male") "weekvisit" else if (audience == "female") "weekflower" else "weekvisit"
        "month" -> "monthvisit"
        "total" -> "postdate"
        else -> "lastupdate"
    }

    /**
     * 最近更新（首页 section）：
     *  - theme 为空时走 /update/newest（服务端追更流）
     *  - theme 非空时走 /comics?ordering=-datetime_updated&theme=xxx（对齐拷贝漫画"最近更新+题材筛选"）
     */
    suspend fun recent(offset: Int = 0, theme: String? = null): List<ShelfItem> {
        val rows = if (theme.isNullOrBlank()) {
            api.request { it.newestUpdates(limit = 21, offset = offset) }.list.orEmpty()
        } else {
            api.request {
                it.comics(limit = 21, offset = offset, ordering = "-datetime_updated", theme = theme)
            }.list.orEmpty()
        }
        return rows.mapNotNull { it.toShelfItem(ContentKind.COMIC) }
    }

    /** 漫画题材列表（/api/v3/theme/comic/count），按作品数排序；分页拉取全部题材（最近更新多分类） */
    suspend fun comicThemes(limit: Int = Int.MAX_VALUE): List<ThemeItem> = runCatching {
        val out = mutableListOf<ThemeItem>()
        val pageSize = 100
        var offset = 0
        while (true) {
            val dto = api.request { it.themeCount("comic", limit = pageSize, offset = offset) }
            val page = dto.list.orEmpty().mapNotNull { el ->
                val obj = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                val name = (obj["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                val pathWord = (obj["path_word"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
                val count = (obj["count"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
                ThemeItem(name = name, pathWord = pathWord, count = count)
            }
            out += page
            offset += pageSize
            if (page.size < pageSize || out.size >= 1000) break
        }
        out.sortedByDescending { it.count }.take(limit)
    }.getOrDefault(emptyList())

    /**
     * 搜索 / 分类筛选：
     *  - 漫画有筛选且关键词为空时走 /api/v3/comics（服务端题材 / 状态 / 排序）
     *  - 漫画关键词搜索走 /api/v3/search/comic，并按题材 / 状态 / 排序做本地过滤与排序
     *  - 轻小说走哔哩轻小说搜索，支持本地排序
     * 返回 [SearchPage]：items 为过滤后的条目，rawCount 为该页服务端原始条数（分页游标用）。
     */
    suspend fun search(
        kind: ContentKind,
        query: String,
        offset: Int = 0,
        theme: String? = null,
        finished: Boolean? = null,
        ordering: String? = null,
        themeName: String? = null,
    ): SearchPage {
        val q = query.trim()
        if (kind == ContentKind.NOVEL) {
            if (q.isBlank()) return SearchPage()
            val page = offset / BILI_PAGE_SIZE + 1
            return novelSearchPage(q, page, finished, ordering)
        }
        if (q.isBlank()) {
            val hasFilter = !theme.isNullOrBlank() || finished != null || !ordering.isNullOrBlank()
            if (!hasFilter) return SearchPage()
            val rows = api.request {
                it.comics(
                    limit = 20,
                    offset = offset,
                    ordering = ordering,
                    theme = theme,
                    finished = finished,
                )
            }.list.orEmpty()
            val base = rows.mapNotNull { it.toShelfItem(ContentKind.COMIC) }
            // /comics 列表项不含连载状态：按状态筛选时通过详情补齐状态（带内存缓存）
            val raw = if (finished != null) enrichComicMeta(base) else base
            val filtered = raw.filterShelf(finished = finished)
            return SearchPage(items = sortShelfItems(filtered, ordering), rawCount = base.size)
        }
        val rows = api.request {
            it.searchComic(
                query = q,
                limit = 20,
                offset = offset,
                theme = theme,
                finished = finished,
                ordering = ordering,
            )
        }.list.orEmpty()
        val base = rows.mapNotNull { it.toShelfItem(ContentKind.COMIC) }
        // 搜索接口不返回状态 / 题材：仅当用户选了状态或题材筛选时，才按需拉详情补齐并缓存
        val raw = if (finished != null || theme != null) enrichComicMeta(base) else base
        val filtered = raw.filterShelf(finished = finished, theme = theme, themeName = themeName)
        return SearchPage(items = sortShelfItems(filtered, ordering), rawCount = base.size)
    }

    /**
     * 轻小说搜索（双源合并）：拷贝漫画 /api/v3/search/books + 哔哩轻小说站点搜索。
     *  - 哔哩轻小说命中图片验证码时抛出 [BiliSearchCaptchaRequired]，携带已拿到的拷贝漫画结果
     *  - 分页按 [BILI_PAGE_SIZE] 推进：拷贝漫画用 limit/offset，哔哩轻小说用页码
     */
    private suspend fun novelSearchPage(
        q: String,
        page: Int,
        finished: Boolean?,
        ordering: String?,
    ): SearchPage {
        val cmOffset = (page - 1) * BILI_PAGE_SIZE
        val cmDto = runCatching {
            api.request { it.searchBooks(query = q, limit = BILI_PAGE_SIZE, offset = cmOffset) }
        }.getOrNull()
        val cmRaw = cmDto?.list.orEmpty()
        val cmItems = cmRaw
            .mapNotNull { it.toShelfItem(ContentKind.NOVEL) }
            .filter { it.pathWord.isNotBlank() && it.title.isNotBlank() }
        val cmHasMore = (cmDto?.total ?: 0) > cmOffset + cmRaw.size

        val html = bili.search(q, page)
        val challenge = BiliNovelParser.parseSearchChallenge(html)
        if (challenge != null) {
            val image = runCatching { bili.fetchSearchCaptchaImage(challenge) }.getOrDefault(ByteArray(0))
            throw BiliSearchCaptchaRequired(challenge, image, partialItems = cmItems)
        }
        val biliItems = BiliNovelParser.parseBookList(html).map { it.toShelfItem() }
        val merged = (biliItems + cmItems)
            .filterShelf(finished)
            .distinctBy { novelTitleKey(it.title).ifBlank { it.pathWord } }
            .let { sortShelfItems(it, ordering) }
        val hasMore = biliItems.size >= BILI_PAGE_SIZE || cmHasMore
        return SearchPage(
            items = merged,
            rawCount = if (hasMore) BILI_PAGE_SIZE else minOf(maxOf(biliItems.size, cmItems.size), BILI_PAGE_SIZE - 1),
        )
    }

    /** 轻小说跨源去重键：忽略大小写与标点空白 */
    private fun novelTitleKey(title: String): String = title.lowercase().filter { it.isLetterOrDigit() }

    /**
     * 轻小说来源判定：pathWord 为纯数字 aid（或旧版 /novel/{aid} 链接）走哔哩轻小说；
     * 其余 slug（拷贝漫画 path_word）走拷贝漫画书库接口。
     */
    fun isCopyNovel(pathWord: String): Boolean {
        val p = pathWord.trim()
        if (p.isEmpty()) return false
        if (p.toIntOrNull() != null) return false
        if (Regex("novel/(\\d+)").containsMatchIn(p)) return false
        return true
    }

    /**
     * 提交轻小说搜索验证码：通过后直接返回首页搜索结果；
     * 验证码错误时抛出携带新 challenge 与图片的 [BiliSearchCaptchaRequired]。
     */
    suspend fun verifyNovelSearchCaptcha(query: String, challenge: String, code: String): SearchPage {
        val q = query.trim()
        if (q.isBlank()) return SearchPage()
        val html = bili.submitSearchCaptcha(q, page = 1, challenge = challenge, code = code)
        val nextChallenge = BiliNovelParser.parseSearchChallenge(html)
        if (nextChallenge != null) {
            val image = runCatching { bili.fetchSearchCaptchaImage(nextChallenge) }.getOrDefault(ByteArray(0))
            throw BiliSearchCaptchaRequired(nextChallenge, image)
        }
        val raw = BiliNovelParser.parseBookList(html).map { it.toShelfItem() }
        return SearchPage(items = raw, rawCount = raw.size)
    }

    /** 重新拉取轻小说搜索验证码（弹窗内刷新验证码图片）；免验证已生效时返回 null */
    suspend fun refreshNovelSearchCaptcha(query: String): BiliSearchCaptchaRequired? {
        val html = bili.search(query.trim(), page = 1)
        val challenge = BiliNovelParser.parseSearchChallenge(html) ?: return null
        val image = runCatching { bili.fetchSearchCaptchaImage(challenge) }.getOrDefault(ByteArray(0))
        return BiliSearchCaptchaRequired(challenge, image)
    }

    /** 漫画状态 / 题材元数据缓存（详情接口补齐搜索结果缺失字段用） */
    private val comicMetaCache = java.util.concurrent.ConcurrentHashMap<String, Triple<String, List<String>, List<String>>>()

    /**
     * 为列表项补齐详情中的连载状态与题材标签（结果缓存，避免重复请求）。
     * 网络失败或详情受限时保留原条目，不因单个失败丢失整页结果。
     */
    private suspend fun enrichComicMeta(items: List<ShelfItem>): List<ShelfItem> = items.map { item ->
        if (item.kind != ContentKind.COMIC) return@map item
        val cached = comicMetaCache[item.pathWord]
        if (cached != null) {
            val (status, themes, paths) = cached
            return@map item.copy(
                status = status.ifBlank { item.status },
                themes = themes.ifEmpty { item.themes },
                themePaths = paths.ifEmpty { item.themePaths },
            )
        }
        val comic = runCatching { api.request { it.comicDetail2(item.pathWord) }.comic }.getOrNull()
            ?: return@map item
        val status = comic.statusText
        val themes = comic.theme.orEmpty().mapNotNull { it.themeName() }.distinct()
        val paths = comic.theme.orEmpty().mapNotNull { it.themePath() }.distinct()
        comicMetaCache[item.pathWord] = Triple(status, themes, paths)
        item.copy(
            status = status.ifBlank { item.status },
            themes = themes.ifEmpty { item.themes },
            themePaths = paths.ifEmpty { item.themePaths },
        )
    }

    /** 搜索联想：按当前内容类型实时返回候选标题 */
    suspend fun suggestions(kind: ContentKind, query: String): List<String> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        return runCatching {
            if (kind == ContentKind.NOVEL) {
                val biliTitles = runCatching {
                    val html = bili.search(q, page = 1)
                    BiliNovelParser.parseBookList(html).map { it.title }
                }.getOrDefault(emptyList())
                val copyTitles = runCatching {
                    api.request { it.searchBooks(query = q, limit = 8, offset = 0) }
                        .list.orEmpty().mapNotNull { row ->
                            row.book?.displayName?.takeIf { it.isNotBlank() }
                                ?: row.name?.takeIf { it.isNotBlank() }
                                ?: row.title?.takeIf { it.isNotBlank() }
                        }
                }.getOrDefault(emptyList())
                (biliTitles + copyTitles).filter { it.isNotBlank() }.distinct().take(8)
            } else {
                api.request { it.searchComic(query = q, limit = 8, offset = 0) }
                    .list.orEmpty()
                    .mapNotNull { row ->
                        row.comic?.displayName?.takeIf { it.isNotBlank() }
                            ?: row.cartoon?.displayName?.takeIf { it.isNotBlank() }
                            ?: row.name?.takeIf { it.isNotBlank() }
                            ?: row.title?.takeIf { it.isNotBlank() }
                    }
                    .distinct()
                    .take(8)
            }
        }.getOrDefault(emptyList())
    }

    private fun List<ShelfItem>.filterShelf(
        finished: Boolean? = null,
        theme: String? = null,
        themeName: String? = null,
    ): List<ShelfItem> = filter { item ->
        val finishedFlag = item.status.contains("完結") ||
            item.status.contains("完结") ||
            item.status.trim().equals("1", true) ||
            item.status.trim().equals("true", true)
        // 元数据缺失（接口未返回且详情补齐失败）时不误过滤，避免整页被过滤成空
        val statusOk = when (finished) {
            null -> true
            true -> item.status.isBlank() || finishedFlag
            false -> item.status.isBlank() || !finishedFlag
        }
        val knownTheme = item.themePaths.isNotEmpty() || item.themes.isNotEmpty()
        val themeOk = if (theme.isNullOrBlank() && themeName.isNullOrBlank()) {
            true
        } else if (!knownTheme) {
            true
        } else {
            item.themePaths.any { it == theme } || (themeName != null && item.themes.any { it == themeName })
        }
        statusOk && themeOk
    }

    private fun sortShelfItems(items: List<ShelfItem>, ordering: String?): List<ShelfItem> = when (ordering) {
        "-popular" -> items.sortedWith(
            compareByDescending<ShelfItem> { it.popular }.thenByDescending { it.updatedAt },
        )
        "-datetime_updated" -> items.sortedByDescending { it.updatedAt }
        "-datetime_created" -> items.sortedByDescending { it.updatedAt }
        else -> items
    }

    /** 书籍详情：漫画走 CopyManga，轻小说走哔哩轻小说 / 拷贝漫画（按 pathWord 来源） */
    suspend fun detail(kind: ContentKind, pathWord: String): DetailPage {
        if (kind == ContentKind.NOVEL) {
            if (isCopyNovel(pathWord)) return copyNovelDetail(pathWord)
            val aid = biliAid(pathWord)
            val detailHtml = bili.fetchHtml("/novel/$aid.html")
            val detail = BiliNovelParser.parseBookDetail(detailHtml, aid)
            val catalogHtml = bili.fetchHtml("/novel/$aid/catalog", referer = biliUrl("/novel/$aid.html"))
            val catalog = BiliNovelParser.parseCatalog(catalogHtml)
            // 卷 → 章节：保留卷信息（供详情页按卷分组、折叠显示）
            val groups = catalog.volumes.mapIndexed { idx, vol ->
                ChapterGroup(
                    pathWord = vol.volumeUrl.ifBlank { "vol_$idx" },
                    name = vol.name.ifBlank { "第${idx + 1}卷" },
                    count = vol.chapters.size,
                )
            }
            val chapters = catalog.volumes.flatMapIndexed { vIdx, vol ->
                val groupPath = vol.volumeUrl.ifBlank { "vol_$vIdx" }
                vol.chapters.map { ch ->
                    ChapterItem(
                        uuid = ch.url,
                        name = ch.name,
                        ordered = vIdx.toDouble(),
                        groupPathWord = groupPath,
                    )
                }
            }
            val item = ShelfItem(
                kind = ContentKind.NOVEL,
                pathWord = pathWord,
                uuid = aid,
                title = detail.title,
                cover = detail.cover,
                author = detail.author,
                status = detail.status,
                brief = detail.brief,
                lastChapter = detail.lastChapter,
                lastChapterUuid = detail.lastChapterUrl,
                updatedAt = detail.updatedAt,
            )
            return DetailPage(item = item, groups = groups, chapters = chapters, isCollected = false)
        }
        val result = api.request(
            validate = { dto ->
                val comic = dto.comic
                comic != null && comic.path_word == pathWord && !comic.uuid.isNullOrBlank()
            },
        ) { it.comicDetail2(pathWord) }
        val comic = result.comic!!
        val groups = result.groupList.map {
            ChapterGroup(it.path, it.name.orEmpty(), it.count ?: 0)
        }
        val firstGroup = groups.firstOrNull()?.pathWord ?: "default"
        val chapters = runCatching {
            api.request { it.groupChapters(pathWord, firstGroup, limit = 100, offset = 0) }
                .list.orEmpty()
        }.getOrDefault(emptyList()).map { it.toChapter(firstGroup) }
        val themes = comic.theme.orEmpty().mapNotNull { it.themeName() }.distinct().take(8)
        val suggestions = result.suggestion.orEmpty()
            .filter { it.path.isNotBlank() && it.displayName.isNotBlank() }
            .map { it.toShelfItem(ContentKind.COMIC) }
            .distinctBy { it.pathWord }
            .take(10)
        return DetailPage(
            item = comic.toShelfItem(ContentKind.COMIC),
            groups = groups,
            chapters = chapters,
            isCollected = result.is_collect == true,
            suggestions = suggestions,
            themes = themes,
        )
    }

    /**
     * 相关推荐兜底：接口未返回 suggestion 时，用同类型热门榜单作为「相关推荐」。
     * 在详情主数据展示之后再异步加载，不阻塞首屏。
     */
    suspend fun related(kind: ContentKind, pathWord: String): List<ShelfItem> = runCatching {
        if (kind == ContentKind.NOVEL) novels(offset = 0) else hot(offset = 0)
    }.getOrDefault(emptyList())
        .filter { it.pathWord != pathWord && it.pathWord.isNotBlank() && it.title.isNotBlank() }
        .distinctBy { it.pathWord }
        .take(10)

    /** 整部作品的全部章节（供阅读器目录抽屉使用）：漫画拉全部分页，轻小说直接取目录 */
    suspend fun allChapters(kind: ContentKind, pathWord: String): List<ChapterItem> {
        if (kind == ContentKind.NOVEL) return chapters(kind, pathWord, "default", 0)
        val out = mutableListOf<ChapterItem>()
        val pageSize = 100
        var offset = 0
        // 优先尝试整部章节接口
        while (out.size < 2000) {
            val rows = runCatching {
                api.request { it.allChapters(pathWord, limit = pageSize, offset = offset) }.list.orEmpty()
            }.getOrDefault(emptyList())
            if (rows.isEmpty()) break
            out += rows.map { it.toChapter("default") }
            if (rows.size < pageSize) break
            offset += pageSize
        }
        if (out.isNotEmpty()) return out.distinctBy { it.uuid }
        // 回退：默认分组（/comic/{path}/group/default/chapters）分页拉全
        offset = 0
        while (out.size < 2000) {
            val rows = runCatching {
                api.request { it.groupChapters(pathWord, "default", limit = pageSize, offset = offset) }.list.orEmpty()
            }.getOrDefault(emptyList())
            if (rows.isEmpty()) break
            out += rows.map { it.toChapter("default") }
            if (rows.size < pageSize) break
            offset += pageSize
        }
        return out.distinctBy { it.uuid }
    }

    /** 本地已下载完成的章节图片（file:// 地址）；未下载或未完成返回 null，用于离线阅读 */
    suspend fun localChapter(pathWord: String, chapterUuid: String): LocalChapter? {
        val row = runCatching { dao.downloadByUuid(chapterUuid) }.getOrNull() ?: return null
        if (row.status != "complete" || row.filePath.isBlank()) return null
        val dir = File(row.filePath)
        if (!dir.isDirectory) return null
        val files = dir.listFiles { f ->
            f.isFile && f.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp")
        }?.sortedBy { it.name }.orEmpty()
        if (files.isEmpty()) return null
        return LocalChapter(
            images = files.map { "file://${it.absolutePath}" },
            chapterName = row.chapterName,
        )
    }

    suspend fun chapters(
        kind: ContentKind,
        pathWord: String,
        groupPath: String,
        offset: Int = 0,
    ): List<ChapterItem> = when {
        kind == ContentKind.COMIC -> api.request { it.groupChapters(pathWord, groupPath, limit = 100, offset = offset) }
            .list.orEmpty().map { it.toChapter(groupPath) }
        isCopyNovel(pathWord) -> copyNovelChapters(pathWord, groupPath)
        else -> {
            // 哔哩轻小说：detail() 已返回完整章节列表；这里再拉一次目录保持接口一致（拍平）
            val aid = biliAid(pathWord)
            val catalogHtml = bili.fetchHtml("/novel/$aid/catalog", referer = biliUrl("/novel/$aid.html"))
            val catalog = BiliNovelParser.parseCatalog(catalogHtml)
            catalog.volumes.flatMapIndexed { vIdx, vol ->
                val groupPath = vol.volumeUrl.ifBlank { "vol_$vIdx" }
                vol.chapters.map { ch ->
                    ChapterItem(uuid = ch.url, name = ch.name, ordered = vIdx.toDouble(), groupPathWord = groupPath)
                }
            }
        }
    }

    /** 轻小说目录：哔哩轻小说返回全书目录；拷贝漫画返回章节所在卷的目录 */
    suspend fun novelCatalog(kind: ContentKind, pathWord: String, chapterUuid: String): List<ChapterItem> {
        if (kind == ContentKind.NOVEL && isCopyNovel(pathWord)) {
            val volumeId = chapterUuid.substringBefore(':')
            return if (volumeId.isBlank()) emptyList() else chapters(kind, pathWord, volumeId, 0)
        }
        return allChapters(kind, pathWord)
    }

    suspend fun chapterContent(pathWord: String, chapterUuid: String): MangaReaderPage {
        val result = api.request(
            validate = { dto -> !dto.chapter?.contents.isNullOrEmpty() },
        ) { it.chapterContent2(pathWord, chapterUuid) }
        return MangaReaderPage(
            images = orderedComicImages(result.chapter),
            prevUuid = result.prev,
            nextUuid = result.next,
            chapterTitle = result.chapter?.name.orEmpty(),
        )
    }

    /**
     * 轻小说正文页：
     *  - volumeId 是章节相对地址（/novel/{aid}/{cid}.html），直接抓章节页
     *  - 正文可能是 <p> 文本，也可能是 telegra.ph 图床图片（插画页），二者都映射进 NovelTextPage
     *  - 上/下章由章节页内联 ReadParams 的 url_previous / url_next 提供
     *  - 站点长章节会拆成多页（cid_2.html、cid_3.html…），首页返回 nextPageUrl，
     *    后续页由 [novelNextPage] 逐页拉取并由阅读器增量追加
     */
    suspend fun novelVolume(pathWord: String, volumeId: String): NovelTextPage {
        if (isCopyNovel(pathWord)) return copyNovelChapter(pathWord, volumeId)
        val aid = biliAid(pathWord)
        val url = if (volumeId.startsWith("/")) volumeId else "/novel/$aid/$volumeId.html"
        return fetchBiliNovelPage(aid, url, first = true)
    }

    /** 哔哩轻小说章节后续页（cid_2.html 等），返回该页正文与下一页地址 */
    suspend fun novelNextPage(pathWord: String, pageUrl: String): NovelTextPage {
        val aid = biliAid(pathWord)
        return fetchBiliNovelPage(aid, pageUrl, first = false)
    }

    private suspend fun fetchBiliNovelPage(aid: String, url: String, first: Boolean): NovelTextPage {
        val html = bili.fetchHtml(url, referer = biliUrl("/novel/$aid/catalog"))
        val page = BiliNovelParser.parseChapter(html)
        Log.d(
            "BiliNovel",
            "parse url=$url htmlLen=${html.length} chapterId=${page.chapterId} " +
                "title=${page.title} paragraphs=${page.paragraphs.size} images=${page.imageUrls.size} " +
                "truncated=${page.contentTruncated} nextPage=${page.nextPageUrl} " +
                "firstPara=${page.paragraphs.firstOrNull()?.take(40)}",
        )
        if (page.chapterId.isBlank() || (page.paragraphs.isEmpty() && page.imageUrls.isEmpty())) {
            throw IllegalStateException("书源没有返回有效正文，请重试")
        }
        val nextPage = page.nextPageUrl.ifBlank { null }
        return NovelTextPage(
            title = page.title,
            paragraphs = page.paragraphs,
            imageUrls = page.imageUrls,
            prevVolumeId = if (first) page.prevUrl.ifBlank { null } else null,
            // 还有下一页时下一章地址尚未可知，等末页解析出 url_next 再回填
            nextVolumeId = if (nextPage != null) null else page.nextUrl.ifBlank { null },
            nextPageUrl = nextPage,
            contentTruncated = page.contentTruncated,
            truncatedAfter = if (page.contentTruncated && page.paragraphs.isNotEmpty()) setOf(page.paragraphs.size - 1) else emptySet(),
        )
    }

    /** 评论：漫画走 CopyManga；轻小说走哔哩轻小说章评 / 拷贝漫画书评 */
    suspend fun comments(kind: ContentKind, uuid: String, offset: Int = 0): List<CommentItem> {
        if (uuid.isBlank()) return emptyList()
        if (kind == ContentKind.NOVEL) {
            // 哔哩轻小说：uuid 约定为最新章节地址 /novel/{aid}/{cid}.html，章评按章节拉取
            val m = Regex("/novel/(\\d+)/(\\d+)\\.html").find(uuid)
            if (m != null) {
                val aid = m.groupValues[1]
                val cid = m.groupValues[2]
                val pageSize = 5
                val page = offset / pageSize + 1
                return runCatching { bili.fetchComments(cid = cid, aid = aid, pageSize = pageSize, page = page) }
                    .getOrDefault(emptyList())
                    .map { CommentItem(it.author, it.content, it.time, it.likes) }
            }
            // 拷贝漫画轻小说：uuid 为作品 uuid（/api/v3/bookcomments）
            return runCatching {
                api.request { it.bookComments(bookId = uuid, limit = 20, offset = offset) }
                    .list.orEmpty().map { it.toCommentItem() }
            }.getOrDefault(emptyList())
        }
        return runCatching {
            api.request { it.comments(comicId = uuid, limit = 20, offset = offset) }
                .list.orEmpty().map { it.toCommentItem() }
        }.getOrDefault(emptyList())
    }

    private fun CommentDto.toCommentItem(): CommentItem = CommentItem(
        author = displayAuthor.ifBlank { user.userName() },
        content = displayContent,
        time = displayTime,
        likes = displayLikes,
        id = displayId,
        uuid = uuid.orEmpty(),
        replyTo = displayReplyTo,
        replies = displayReplies.map { it.toCommentItem() },
    )

    /** 下载整话漫画图片到应用私有外部目录，逐张更新 Room 进度 */
    suspend fun downloadChapter(
        title: String,
        pathWord: String,
        chapterUuid: String,
        chapterName: String,
        onState: (DownloadEntity) -> Unit = {},
    ): Result<DownloadEntity> = runCatching {
        val page = chapterContent(pathWord, chapterUuid)
        require(page.images.isNotEmpty()) { "该章节暂无可下载图片" }
        val root = ContextCompat.getExternalFilesDirs(context, null).firstOrNull() ?: context.filesDir
        val dir = File(root, "downloads/${safeName(title)}/${safeName(chapterName)}-${safeName(chapterUuid)}")
        dir.mkdirs()
        val entity = DownloadEntity(
            chapterUuid = chapterUuid,
            pathWord = pathWord,
            kind = ContentKind.COMIC.value,
            title = title,
            chapterName = chapterName,
            filePath = dir.absolutePath,
            total = page.images.size,
            downloaded = 0,
            status = "downloading",
            updatedAt = System.currentTimeMillis(),
        )
        dao.upsertDownload(entity)
        onState(entity)
        page.images.forEachIndexed { index, url ->
            val bytes = api.fetchBytes(url)
            val ext = when {
                url.contains(".png", true) -> "png"
                url.contains(".webp", true) -> "webp"
                else -> "jpg"
            }
            File(dir, "%03d.%s".format(index + 1, ext)).writeBytes(bytes)
            val progress = entity.copy(
                downloaded = index + 1,
                status = if (index + 1 == page.images.size) "complete" else "downloading",
                updatedAt = System.currentTimeMillis(),
            )
            dao.upsertDownload(progress)
            onState(progress)
        }
        val done = entity.copy(downloaded = page.images.size, status = "complete", updatedAt = System.currentTimeMillis())
        dao.upsertDownload(done)
        onState(done)
        done
    }

    /** 下载失败时标记状态，避免一直停留在「下载中」 */
    suspend fun markDownloadFailed(chapterUuid: String) {
        val row = runCatching { dao.downloadByUuid(chapterUuid) }.getOrNull() ?: return
        if (row.status == "downloading" || row.status == "waiting") {
            dao.upsertDownload(row.copy(status = "failed", updatedAt = System.currentTimeMillis()))
        }
    }

    /** 应用启动时清理上次进程被杀 / 离开页面中断后遗留的「下载中」状态 */
    suspend fun resetStaleDownloads() {
        val rows = runCatching { dao.downloads().firstOrNull() }.getOrNull().orEmpty()
        rows.filter { it.status == "downloading" }.forEach {
            dao.upsertDownload(it.copy(status = "failed", updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun deleteDownload(chapterUuid: String) {
        val row = dao.downloads().firstOrNull()?.firstOrNull { it.chapterUuid == chapterUuid }
        if (!row?.filePath.isNullOrBlank()) {
            runCatching { File(row!!.filePath).deleteRecursively() }
        }
        dao.deleteDownload(chapterUuid)
    }

    private fun safeName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").take(60).ifBlank { "untitled" }

    /** 下载任务独立于页面生命周期，离开详情页仍继续下载直到完成 */
    fun launchBackgroundDownload(
        title: String,
        pathWord: String,
        chapterUuid: String,
        chapterName: String,
        onFinished: (Result<DownloadEntity>) -> Unit = {},
    ) {
        backgroundScope.launch {
            val result = try {
                downloadChapter(title, pathWord, chapterUuid, chapterName)
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onFailure { markDownloadFailed(chapterUuid) }
            runCatching { onFinished(result) }
        }
    }

    suspend fun login(username: String, password: String): Result<UserSession> = runCatching {
        api.clearSession() // 登录绝不携带旧会员 Token 与旧会话 Cookie
        val salt = CopyProtocol.randomSalt()
        val body = api.form(
            "username" to username,
            "password" to CopyProtocol.encodePassword(password, salt),
            "salt" to salt.toString(),
        )
        val login = api.request(authenticated = true) { it.login(body) }
        val token = login.token.orEmpty()
        require(token.isNotBlank()) { "登录未返回 Token" }
        CopyProtocol.setToken(token)
        val info = runCatching { api.request(authenticated = true) { it.memberInfo() } }.getOrNull()
        CopyProtocol.setToken(token)
        settings.saveToken(token)
        settings.saveUsername(info?.nickname ?: login.nickname ?: login.username ?: username)
        settings.saveAvatar(normalizeAvatar(info?.avatar ?: login.avatar))
        UserSession(
            token = token,
            username = login.username ?: username,
            nickname = info?.nickname ?: login.nickname ?: username,
            avatar = normalizeAvatar(info?.avatar ?: login.avatar),
        )
    }.onFailure { CopyProtocol.setToken(null) }

    /**
     * 注册新账号：注册接口要求明文 password + source=freeSite（与原版/社区实现一致），
     * 与登录的 Base64(password-salt) 编码不同。
     */
    suspend fun register(username: String, password: String): Result<UserSession> = runCatching {
        api.clearSession()
        val body = api.form(
            "username" to username,
            "password" to password,
            "source" to "freeSite",
        )
        val result = api.request(authenticated = true) { it.register(body) }
        val token = result.token.orEmpty()
        // 拷贝注册接口成功时可能只返回 user_id / nickname，不直接下发 Token：
        // 此时用同一账号密码自动登录换取 Token，注册即登录
        if (token.isBlank()) {
            val session = login(username, password)
            session.getOrElse { e ->
                throw IllegalStateException("注册成功，请返回登录：${e.message ?: "自动登录失败"}")
            }
        } else {
            CopyProtocol.setToken(token)
            settings.saveToken(token)
            settings.saveUsername(result.nickname ?: result.username ?: username)
            settings.saveAvatar(normalizeAvatar(result.avatar))
            UserSession(
                token = token,
                username = result.username ?: username,
                nickname = result.nickname ?: username,
                avatar = normalizeAvatar(result.avatar),
            )
        }
    }.onFailure { CopyProtocol.setToken(null) }

    suspend fun logout() {
        runCatching {
            api.request(authenticated = true) { it.logout(api.form()) }
        }
        api.clearSession()
        settings.saveToken("")
        settings.saveUsername("")
        settings.saveAvatar("")
    }

    suspend fun currentUsername(): String? = settings.username.firstOrNull()
    suspend fun currentAvatar(): String? = settings.avatar.firstOrNull()
    suspend fun isLoggedIn(): Boolean = !settings.token.firstOrNull().isNullOrBlank()

    /** 已登录时拉一次会员信息，补齐头像 / 昵称（旧版本登录过、本地没有头像时尤为重要） */
    suspend fun refreshProfile(): String? {
        if (!isLoggedIn()) return null
        val info = runCatching { api.request(authenticated = true) { it.memberInfo() } }.getOrNull() ?: return null
        val avatar = normalizeAvatar(info.avatar)
        settings.saveAvatar(avatar)
        info.nickname?.takeIf { it.isNotBlank() }?.let { settings.saveUsername(it) }
        return avatar
    }

    /** 头像可能是完整地址，也可能是站内相对路径，统一成可加载的 URL；本地头像保留 file:// */
    private fun normalizeAvatar(raw: String?): String {
        val v = raw?.trim().orEmpty()
        return when {
            v.isEmpty() -> ""
            v.startsWith("file://") -> v
            v.startsWith("content://") -> v
            v.startsWith("http://") || v.startsWith("https://") -> v
            v.startsWith("//") -> "https:$v"
            v.startsWith("/") -> currentHost.trimEnd('/') + v
            else -> currentHost.trimEnd('/') + "/" + v
        }
    }

    /** 修改昵称（/api/v3/member/update/info，字段 nickname） */
    suspend fun updateNickname(nickname: String): Result<Unit> = runCatching {
        val name = nickname.trim()
        require(name.isNotEmpty()) { "昵称不能为空" }
        require(name.length <= 20) { "昵称最多 20 个字符" }
        val body = api.form("nickname" to name)
        val info = runCatching {
            api.request(authenticated = true) { it.updateMemberInfo(body) }
        }.getOrNull()
        settings.saveUsername(info?.nickname?.takeIf { it.isNotBlank() } ?: name)
    }

    /**
     * 修改头像：先上传图片到 /api/v3/upload/image/，拿到站内地址后更新 member info；
     * 上传接口不可用时退化为本地头像（file://），保证头像修改始终可见生效。
     */
    suspend fun updateAvatar(bytes: ByteArray): Result<String> = runCatching {
        require(bytes.isNotEmpty()) { "图片读取失败" }
        val uploaded = runCatching { uploadAvatarImage(bytes) }.getOrNull()
        if (!uploaded.isNullOrBlank()) {
            val body = api.form("avatar" to uploaded)
            val info = runCatching {
                api.request(authenticated = true) { it.updateMemberInfo(body) }
            }.getOrNull()
            val next = normalizeAvatar(info?.avatar?.takeIf { it.isNotBlank() } ?: uploaded)
            settings.saveAvatar(next)
            "头像已更新并同步到云端"
        } else {
            val file = File(context.filesDir, "avatar_local.jpg")
            file.writeBytes(bytes)
            settings.saveAvatar("file://${file.absolutePath}")
            "头像已在本地更新（云端上传失败，可稍后重试）"
        }
    }

    private suspend fun uploadAvatarImage(bytes: ByteArray): String {
        val builder = MultipartBody.Builder().setType(MultipartBody.FORM)
        builder.addFormDataPart("image", "avatar.jpg", bytes.toRequestBody("image/jpeg".toMediaType()))
        CopyProtocol.commonFormFields().forEach { (k, v) -> builder.addFormDataPart(k, v) }
        val result = api.request(authenticated = true) { it.uploadImage(builder.build()) }
        return extractUploadedUrl(result)
    }

    private fun extractUploadedUrl(el: JsonElement?): String {
        if (el == null) return ""
        when (el) {
            is JsonPrimitive -> {
                val v = el.content.trim()
                return if (v.startsWith("http") || v.startsWith("/")) v else ""
            }
            is JsonObject -> {
                listOf("url", "path", "avatar", "img_url", "image", "src").forEach { key ->
                    val v = (el[key] as? JsonPrimitive)?.content?.trim().orEmpty()
                    if (v.startsWith("http") || v.startsWith("/")) return v
                }
                el.values.forEach { child ->
                    val found = extractUploadedUrl(child)
                    if (found.isNotBlank()) return found
                }
            }
            is kotlinx.serialization.json.JsonArray -> {
                el.forEach { child ->
                    val found = extractUploadedUrl(child)
                    if (found.isNotBlank()) return found
                }
            }
            else -> Unit
        }
        return ""
    }

    /** 主动同步：线上收藏 + 阅读进度 + 会员资料 */
    suspend fun syncCloud(): Result<Unit> = runCatching {
        syncRemoteShelf()
        refreshProfile()
    }

    suspend fun remoteFavorites(kind: ContentKind): List<ShelfItem> {
        if (!isLoggedIn()) return emptyList()
        val pageSize = 100
        val out = mutableListOf<ShelfItem>()
        // 线上收藏可能超过一页，逐页拉全（最多 10 页 = 1000 部）
        for (page in 0 until 10) {
            val rows = runCatching {
                if (kind == ContentKind.COMIC) {
                    api.request(authenticated = true) { it.collectComics(limit = pageSize, offset = page * pageSize) }
                } else {
                    api.request(authenticated = true) { it.collectBooks(limit = pageSize, offset = page * pageSize) }
                }
            }.getOrNull() ?: break
            val list = rows.list.orEmpty().mapNotNull { it.toShelfItem(kind) }
            out += list
            if (list.size < pageSize) break
        }
        return out.distinctBy { "${it.kind.value}:${it.pathWord}" }
    }

    /**
     * 登录后同步线上收藏与阅读进度到本地书架（只拉取，不回写远端）：
     *  - 线上收藏 → 本地收藏
     *  - 线上浏览记录（含 last_browse_id / last_browse_name）→ 本地历史与阅读进度，
     *    本地没有记录或远端进度更新时间更晚时更新章节，保留同一章节的本地页码
     */
    suspend fun syncRemoteShelf() {
        if (!isLoggedIn()) return
        remoteFavorites(ContentKind.COMIC).forEach { saveLocalFavorite(it) }
        remoteFavorites(ContentKind.NOVEL).forEach { saveLocalFavorite(it) }
        val comicBrowse = runCatching {
            api.request(authenticated = true) { it.browseComics(limit = 30, offset = 0) }.list.orEmpty()
        }.getOrDefault(emptyList())
        val novelBrowse = runCatching {
            api.request(authenticated = true) { it.browseBooks(limit = 30, offset = 0) }.list.orEmpty()
        }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        (comicBrowse to ContentKind.COMIC).let { (rows, kind) ->
            rows.forEachIndexed { idx, row ->
                val item = row.toShelfItem(kind) ?: return@forEachIndexed
                mergeRemoteHistory(
                    item = item,
                    chapterUuid = row.browseChapterUuid,
                    chapterName = row.browseChapterName,
                    at = parseTimeMillis(row.datetime_browse).takeIf { it > 0 } ?: (now - idx * 60_000L),
                )
            }
        }
        (novelBrowse to ContentKind.NOVEL).let { (rows, kind) ->
            rows.forEachIndexed { idx, row ->
                val item = row.toShelfItem(kind) ?: return@forEachIndexed
                mergeRemoteHistory(
                    item = item,
                    chapterUuid = row.browseChapterUuid,
                    chapterName = row.browseChapterName,
                    at = parseTimeMillis(row.datetime_browse).takeIf { it > 0 } ?: (now - idx * 60_000L),
                )
            }
        }
    }

    /** 合并线上浏览记录：补齐缺失历史 / 用更新的云端章节校准阅读进度，保留同章节的本地页码 */
    suspend fun mergeRemoteHistory(
        item: ShelfItem,
        chapterUuid: String,
        chapterName: String,
        at: Long = System.currentTimeMillis(),
    ) {
        val key = "${item.kind.value}:${item.pathWord}"
        val old = runCatching { dao.historyItem(key) }.getOrNull()
        if (old == null) {
            dao.upsertHistory(
                HistoryEntity(
                    key = key,
                    kind = item.kind.value,
                    pathWord = item.pathWord,
                    title = item.title,
                    cover = item.cover,
                    chapterUuid = chapterUuid,
                    chapterName = chapterName,
                    page = 0,
                    updatedAt = at,
                ),
            )
            return
        }
        if (chapterUuid.isBlank() && chapterName.isBlank()) return
        val remoteNewer = at > old.updatedAt
        val localNoProgress = old.chapterUuid.isBlank() && old.chapterName.isBlank()
        if (remoteNewer || localNoProgress) {
            val sameChapter = chapterUuid.isNotBlank() && old.chapterUuid == chapterUuid
            dao.upsertHistory(
                old.copy(
                    title = item.title.ifBlank { old.title },
                    cover = item.cover.ifBlank { old.cover },
                    chapterUuid = chapterUuid.ifBlank { old.chapterUuid },
                    chapterName = chapterName.ifBlank { old.chapterName },
                    page = if (sameChapter) old.page else 0,
                    updatedAt = maxOf(old.updatedAt, at),
                ),
            )
        }
    }

    /** 兼容旧调用：本地没有这条历史时写入（用于仅展示条目、无阅读进度的场景） */
    suspend fun recordHistoryIfAbsent(item: ShelfItem, at: Long = System.currentTimeMillis()) {
        mergeRemoteHistory(item, chapterUuid = "", chapterName = "", at = at)
    }

    /** 仅写入本地书架，用于同步线上收藏时避免重复回写远端 */
    suspend fun saveLocalFavorite(item: ShelfItem) {
        val key = "${item.kind.value}:${item.pathWord}"
        val now = System.currentTimeMillis()
        val old = runCatching { dao.favorite(key) }.getOrNull()
        dao.upsertFavorite(
            FavoriteEntity(
                key = key,
                kind = item.kind.value,
                pathWord = item.pathWord,
                uuid = item.uuid.ifBlank { old?.uuid.orEmpty() },
                title = item.title.ifBlank { old?.title.orEmpty() },
                cover = item.cover.ifBlank { old?.cover.orEmpty() },
                author = item.author.ifBlank { old?.author.orEmpty() },
                lastChapter = item.lastChapter.ifBlank { old?.lastChapter.orEmpty() },
                lastChapterUuid = item.lastChapterUuid.ifBlank { old?.lastChapterUuid.orEmpty() },
                updateAt = item.updatedAt.takeIf { it > 0 } ?: old?.updateAt ?: 0L,
                addedAt = old?.addedAt?.takeIf { it > 0 } ?: now,
                updatedAt = now,
                groupName = old?.groupName.orEmpty(),
            ),
        )
    }

    /** 书架批量移动分组（本地分组；group 为空串 = 移出分组） */
    suspend fun moveFavorites(keys: Set<String>, group: String) {
        val list = keys.toList()
        if (list.isNotEmpty()) dao.moveFavorites(list, group.trim())
    }

    /**
     * 刷新本地收藏的最新话 / 更新时间，用于判断是否有更新。
     * 优先刷新最久没有刷新过的（updatedAt 最小），每次最多 [limit] 部，轮转覆盖全部收藏。
     */
    suspend fun refreshFavoriteMeta(limit: Int = 6): Int {
        val all = runCatching { dao.favorites().firstOrNull() }.getOrNull().orEmpty()
        val targets = all.sortedBy { it.updatedAt }.take(limit)
        var changed = 0
        targets.forEach { fav ->
            runCatching {
                val page = detail(ContentKind.from(fav.kind), fav.pathWord)
                val old = runCatching { dao.favorite(fav.key) }.getOrNull()
                val newLast = page.item.lastChapter
                val newUuid = page.item.lastChapterUuid
                val newUpdateAt = page.item.updatedAt
                if (old != null) {
                    // 仅在信息有变化时计入 changed；同时始终推进本地刷新时间，保证轮转刷新
                    val next = old.copy(
                        lastChapter = newLast.ifBlank { old.lastChapter },
                        lastChapterUuid = newUuid.ifBlank { old.lastChapterUuid },
                        updateAt = if (newUpdateAt > 0) newUpdateAt else old.updateAt,
                        updatedAt = System.currentTimeMillis(),
                    )
                    dao.upsertFavorite(next)
                    if (next.lastChapter != old.lastChapter || next.updateAt != old.updateAt) changed++
                }
            }
        }
        return changed
    }

    /** 当前是否已登录（供界面判断是否还能拉线上收藏） */
    suspend fun loggedIn(): Boolean = isLoggedIn()

    /** 登录状态变化流（token 非空即已登录），供详情页评论输入框等实时响应登录状态 */
    val loggedInFlow: Flow<Boolean> = settings.token.map { !it.isNullOrBlank() }

    /**
     * 发表漫画评论 / 回复（拷贝漫画：/api/v3/member/comment；成功时 results 为空）。
     * 回复某条评论时携带 reply_id / parent_id（目标评论 uuid / id）。
     */
    suspend fun postComicComment(comicId: String, content: String, replyId: String? = null) {
        require(comicId.isNotBlank()) { "缺少漫画 ID" }
        require(content.isNotBlank()) { "评论内容不能为空" }
        val fields = mutableListOf("comic_id" to comicId, "comment" to content)
        if (!replyId.isNullOrBlank()) {
            fields += "reply_id" to replyId
            fields += "parent_id" to replyId
        }
        val body = api.form(*fields.toTypedArray())
        api.requestUnit(authenticated = true) { it.postComment(body) }
    }

    suspend fun setFavorite(item: ShelfItem, collect: Boolean) {
        if (collect) saveLocalFavorite(item)
        else dao.deleteFavorite("${item.kind.value}:${item.pathWord}")
        // bilinovel 免登录小说（pathWord 为纯数字 aid）不回写远端收藏
        val isBiliNovel = item.kind == ContentKind.NOVEL && item.pathWord.toIntOrNull() != null
        if (isLoggedIn() && item.uuid.isNotBlank() && !isBiliNovel) {
            val body = if (item.kind == ContentKind.COMIC) {
                api.form("comic_id" to item.uuid, "is_collect" to if (collect) "1" else "0")
            } else {
                api.form("book_id" to item.uuid, "is_collect" to if (collect) "1" else "0")
            }
            runCatching {
                if (item.kind == ContentKind.COMIC) {
                    api.request(authenticated = true) { it.collectComic(body) }
                } else {
                    api.request(authenticated = true) { it.collectBook(body) }
                }
            }
        }
    }

    suspend fun isFavorite(kind: ContentKind, pathWord: String): Boolean =
        dao.favorites().firstOrNull().orEmpty().any { it.key == "${kind.value}:$pathWord" }

    suspend fun recordHistory(item: ShelfItem, chapterUuid: String, chapterName: String, page: Int = 0) {
        val key = "${item.kind.value}:${item.pathWord}"
        val old = runCatching { dao.historyItem(key) }.getOrNull()
        dao.upsertHistory(
            HistoryEntity(
                key = key,
                kind = item.kind.value,
                pathWord = item.pathWord,
                title = item.title.ifBlank { old?.title.orEmpty() },
                cover = item.cover.ifBlank { old?.cover.orEmpty() },
                chapterUuid = chapterUuid,
                chapterName = chapterName,
                page = page,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    /** 只更新阅读页码，不动时间（用于翻页时记录进度，避免刷新历史排序） */
    suspend fun recordHistoryPage(item: ShelfItem, chapterUuid: String, chapterName: String, page: Int) {
        val key = "${item.kind.value}:${item.pathWord}"
        val old = runCatching { dao.historyItem(key) }.getOrNull() ?: return
        if (old.chapterUuid != chapterUuid) return
        if (old.page == page) return
        dao.upsertHistory(old.copy(page = page, chapterName = chapterName.ifBlank { old.chapterName }))
    }

    /** 读取某部作品上次阅读位置 */
    suspend fun readingProgress(kind: ContentKind, pathWord: String): HistoryEntity? =
        runCatching { dao.historyItem("${kind.value}:$pathWord") }.getOrNull()

    suspend fun deleteHistory(key: String) = dao.deleteHistory(key)

    suspend fun fetchCdnBytes(url: String): ByteArray = api.fetchBytes(url)

    // ---------- 拷贝漫画轻小说辅助 ----------

    /** 拷贝漫画轻小说缓存：卷列表 / 卷详情（含 txt_addr 与 contents） / 卷 TXT 文本行 */
    private val copyVolumesCache = java.util.concurrent.ConcurrentHashMap<String, List<VolumeDto>>()
    private val copyVolumeCache = java.util.concurrent.ConcurrentHashMap<String, VolumeDto>()
    private val copyVolumeTxtCache = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    /** 拷贝漫画轻小说详情：书籍信息 + 卷列表（章节按卷懒加载） */
    private suspend fun copyNovelDetail(pathWord: String): DetailPage {
        val dto = api.request { it.bookDetail(pathWord) }
        val book = dto.book ?: throw IllegalStateException("作品不存在")
        val volumes = copyVolumes(pathWord)
        val groups = volumes.mapIndexed { idx, vol ->
            ChapterGroup(
                pathWord = vol.id.orEmpty().ifBlank { "vol_$idx" },
                name = vol.name.orEmpty().trim().ifBlank { "第${idx + 1}卷" },
                count = 0,
            )
        }
        val themes = book.theme.orEmpty().mapNotNull { it.themeName() }.distinct().take(8)
        val suggestions = dto.suggestion.orEmpty()
            .filter { it.path.isNotBlank() && it.displayName.isNotBlank() }
            .map { it.toShelfItem(ContentKind.NOVEL) }
            .distinctBy { it.pathWord }
            .take(10)
        return DetailPage(
            item = book.toShelfItem(ContentKind.NOVEL).copy(pathWord = pathWord),
            groups = groups,
            chapters = emptyList(),
            isCollected = dto.is_collect == true,
            suggestions = suggestions,
            themes = themes,
        )
    }

    private suspend fun copyVolumes(pathWord: String): List<VolumeDto> {
        copyVolumesCache[pathWord]?.let { return it }
        val list = api.request { it.bookVolumes(pathWord) }.list.orEmpty()
        if (list.isNotEmpty()) copyVolumesCache[pathWord] = list
        return list
    }

    private suspend fun copyVolume(pathWord: String, volumeId: String): VolumeDto {
        val key = "$pathWord:$volumeId"
        copyVolumeCache[key]?.let { return it }
        val dto = api.request { it.bookVolumeContent(pathWord, volumeId) }
        val source = dto.volume ?: VolumeDto(id = volumeId)
        // 部分节点将卷内条目置于 results.contents，并把 TXT 地址放在 results 顶层。
        val volume = source.copy(
            id = source.id?.takeIf { it.isNotBlank() } ?: volumeId,
            contents = source.contents?.takeIf { it.isNotEmpty() } ?: dto.contents.orEmpty().mapNotNull { element ->
                runCatching { com.buka.reborn.data.remote.protocol.CopyNodeManager.COPY_JSON
                    .decodeFromJsonElement(VolumeContentItemDto.serializer(), element) }.getOrNull()
            },
            txt_addr = source.txt_addr?.takeIf { it.isNotBlank() } ?: dto.txt_addr,
            txt_encoding = source.txt_encoding?.takeIf { it.isNotBlank() } ?: dto.txt_encoding,
        )
        copyVolumeCache[key] = volume
        return volume
    }

    private suspend fun copyVolumeContents(pathWord: String, volumeId: String): List<VolumeContentItemDto> =
        copyVolume(pathWord, volumeId).contents.orEmpty()

    /** 卷内条目 → 章节列表：文本章节 uuid="{volumeId}:{index}"，插图条目同样可作为章节打开 */
    private suspend fun copyNovelChapters(pathWord: String, volumeId: String): List<ChapterItem> {
        if (volumeId.isBlank()) return emptyList()
        val contents = copyVolumeContents(pathWord, volumeId)
        return contents.mapIndexed { idx, item ->
            ChapterItem(
                uuid = "$volumeId:$idx",
                name = item.name.orEmpty().trim().ifBlank { "第${idx + 1}节" },
                ordered = idx.toDouble(),
                groupPathWord = volumeId,
            )
        }
    }

    /**
     * 拷贝漫画轻小说正文：chapterUuid 形如 "{volumeId}:{index}"。
     *  - content_type=1 文本章节：下载卷 TXT（txt_addr），按 start_lines/end_lines 行号切分
     *  - content_type=2 插图：直接返回图片地址
     */
    private suspend fun copyNovelChapter(pathWord: String, chapterUuid: String): NovelTextPage {
        val volumeId = chapterUuid.substringBefore(':')
        val index = chapterUuid.substringAfter(':', "").toIntOrNull()
            ?: if (chapterUuid == volumeId) 0 else throw IllegalStateException("章节不存在")
        val volume = copyVolume(pathWord, volumeId)
        val contents = volume.contents.orEmpty()
        val item = contents.getOrNull(index) ?: throw IllegalStateException("该卷暂无可阅读章节")
        val title = item.name.orEmpty().trim().ifBlank { "第${index + 1}节" }
        val prevId = copyNovelNeighbor(pathWord, volumeId, index, -1)
        val nextId = copyNovelNeighbor(pathWord, volumeId, index, 1)
        if (item.content_type == 2) {
            return NovelTextPage(
                title = title,
                paragraphs = emptyList(),
                imageUrls = listOfNotNull(item.content?.takeIf { it.isNotBlank() }),
                prevVolumeId = prevId,
                nextVolumeId = nextId,
            )
        }
        val inline = item.content?.takeIf { it.isNotBlank() }
        val paragraphs = if (inline != null) {
            inline.split('\n').map { it.trim() }.filter { it.isNotBlank() }
        } else {
            copyNovelParagraphs(volume, item, title)
        }
        return NovelTextPage(
            title = title,
            paragraphs = paragraphs,
            prevVolumeId = prevId,
            nextVolumeId = nextId,
        )
    }

    /** 从卷 TXT 中按行号切出章节正文，去掉空行与重复的章节标题行 */
    private suspend fun copyNovelParagraphs(
        volume: VolumeDto,
        item: VolumeContentItemDto,
        title: String,
    ): List<String> {
        val lines = copyVolumeLines(volume)
        if (lines.isEmpty()) return emptyList()
        val total = lines.size
        // 拷贝漫画的 start_lines/end_lines 为从 0 起的 [start, end) 行号。
        val start = (item.start_lines ?: 0).coerceIn(0, total)
        val end = (item.end_lines ?: total).coerceIn(start, total)
        val out = ArrayList<String>()
        var titleChecked = false
        for (raw in lines.subList(start, end)) {
            val t = raw.trim()
            if (t.isEmpty()) continue
            if (!titleChecked) {
                titleChecked = true
                if (t == title) continue
            }
            out.add(t)
        }
        return out
    }

    private suspend fun copyVolumeLines(volume: VolumeDto): List<String> {
        val txtAddr = volume.txt_addr.orEmpty()
        if (txtAddr.isBlank()) return emptyList()
        copyVolumeTxtCache[txtAddr]?.let { return it }
        val url = when {
            txtAddr.startsWith("http://") || txtAddr.startsWith("https://") -> txtAddr
            txtAddr.startsWith("//") -> "https:$txtAddr"
            txtAddr.startsWith("/") -> "https://${api.currentHost}$txtAddr"
            else -> "https://${api.currentHost}/$txtAddr"
        }
        val bytes = api.fetchBytes(url)
        val encoding = volume.txt_encoding?.takeIf { it.isNotBlank() } ?: "UTF-8"
        val decoded = runCatching { String(bytes, Charset.forName(encoding)) }.getOrNull()
        val text = if (decoded == null || (encoding != "UTF-8" && decoded.contains('\uFFFD'))) {
            String(bytes, Charsets.UTF_8)
        } else {
            decoded
        }
        val lines = text.removePrefix("\uFEFF").split('\n').map { it.trimEnd('\r') }
        copyVolumeTxtCache[txtAddr] = lines
        return lines
    }

    /** 上/下一章：卷内顺序相邻；卷首/卷尾跨卷取上一卷末章 / 下一卷首章 */
    private suspend fun copyNovelNeighbor(pathWord: String, volumeId: String, index: Int, delta: Int): String? {
        val contents = copyVolumeContents(pathWord, volumeId)
        val nextIndex = index + delta
        if (nextIndex in contents.indices) return "$volumeId:$nextIndex"
        val volumes = copyVolumes(pathWord)
        val current = volumes.firstOrNull { it.id == volumeId } ?: return null
        val targetId = (if (delta < 0) current.prev else current.next)?.takeIf { it.isNotBlank() } ?: return null
        val targetContents = copyVolumeContents(pathWord, targetId)
        val targetIndex = if (delta < 0) targetContents.lastIndex else 0
        if (targetIndex < 0) return null
        return "$targetId:$targetIndex"
    }

    // ---------- 哔哩轻小说辅助 ----------

    /**
     * pathWord 编码：
     *  - bilinovel 来源直接存 aid（纯数字，如 "4279"）
     *  - 兼容旧 CopyManga 小说收藏：pathWord 可能是原站点 slug，此时退化为按详情页 url 提取
     */
    private fun biliAid(pathWord: String): String {
        val p = pathWord.trim()
        if (p.isBlank()) return ""
        // 直接是数字 aid
        p.toIntOrNull()?.let { return p }
        // 形如 /novel/4279.html 或 novel/4279
        val m = Regex("novel/(\\d+)").find(p)
        if (m != null) return m.groupValues[1]
        return p
    }

    private fun biliUrl(path: String): String = BiliNovelClient.BASE + path

    private companion object {
        const val BILI_PAGE_SIZE = 30
    }
}

private fun SearchRowDto.toShelfItem(kind: ContentKind): ShelfItem? {
    val c = comic ?: cartoon
    if (c != null && c.displayName.isNotBlank()) return c.toShelfItem(ContentKind.COMIC)
    val b = book
    if (b != null && b.displayName.isNotBlank()) return b.toShelfItem(ContentKind.NOVEL)
    if (name.isNullOrBlank() && title.isNullOrBlank()) return null
    val title = (name ?: title).orEmpty()
    if (title.isBlank()) return null
    return ShelfItem(
        kind = kind,
        pathWord = path_word.orEmpty(),
        uuid = uuid.orEmpty(),
        title = title,
        cover = cover.orEmpty(),
        author = authorText,
        status = status.statusTextOf(),
        brief = brief.orEmpty(),
        lastChapter = last_chapter.orEmpty(),
        updatedAt = parseTimeMillis(datetime_updated),
        popular = popular ?: 0,
        themes = theme.orEmpty().mapNotNull { it.themeName() }.distinct(),
        themePaths = theme.orEmpty().mapNotNull { it.themePath() }.distinct(),
    )
}

private fun ComicDto.toShelfItem(kind: ContentKind): ShelfItem = ShelfItem(
    kind = kind,
    pathWord = path,
    uuid = uuid.orEmpty(),
    title = displayName,
    cover = cover.orEmpty(),
    author = authorText,
    status = statusText,
    brief = brief.orEmpty(),
    lastChapter = lastChapterText,
    lastChapterUuid = last_chapter?.uuid.orEmpty(),
    updatedAt = parseTimeMillis(datetime_updated),
    popular = popular ?: 0,
    themes = theme.orEmpty().mapNotNull { it.themeName() }.distinct(),
    themePaths = theme.orEmpty().mapNotNull { it.themePath() }.distinct(),
)

private fun BookDto.toShelfItem(kind: ContentKind): ShelfItem = ShelfItem(
    kind = kind,
    pathWord = path,
    uuid = uuid.orEmpty(),
    title = displayName,
    cover = cover.orEmpty(),
    author = authorText,
    status = statusText,
    brief = brief.orEmpty(),
    lastChapter = last_chapter?.name ?: latest_volume?.name.orEmpty(),
    lastChapterUuid = last_chapter?.uuid ?: last_chapter?.id ?: latest_volume?.id.orEmpty(),
    updatedAt = parseTimeMillis(datetime_updated),
    popular = popular ?: 0,
)

/** 哔哩轻小说列表卡片 → 书架项；pathWord=aid（纯数字），uuid=aid */
private fun com.buka.reborn.data.remote.bili.BiliBookCard.toShelfItem(): ShelfItem = ShelfItem(
    kind = ContentKind.NOVEL,
    pathWord = aid,
    uuid = aid,
    title = title,
    cover = cover,
    author = author,
    status = "",
    brief = brief,
    lastChapter = "",
    lastChapterUuid = "",
    updatedAt = 0L,
    popular = score.toIntOrNull() ?: 0,
)

/** 兼容多种时间格式：时间戳、``2024-05-01T12:00:00`` / ``2024-05-01 12:00:00`` 等 */
internal fun parseTimeMillis(raw: String?): Long {
    val s = raw?.trim().orEmpty()
    if (s.isEmpty()) return 0L
    s.toLongOrNull()?.let { return if (it > 100_000_000_000L) it else it * 1000L }
    val normalized = s.replace(' ', 'T')
    runCatching {
        return java.time.OffsetDateTime.parse(normalized).toInstant().toEpochMilli()
    }
    runCatching {
        return java.time.LocalDateTime.parse(normalized)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    runCatching {
        return java.time.LocalDateTime.parse(normalized.substring(0, normalized.length.coerceAtMost(19)))
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    runCatching {
        return java.time.LocalDate.parse(s)
            .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    return 0L
}

private fun ChapterDto.toChapter(groupPath: String): ChapterItem = ChapterItem(
    uuid = uuid.orEmpty(),
    name = name.orEmpty(),
    ordered = ordered ?: 0.0,
    size = size ?: 0,
    groupPathWord = groupPath,
)

/** chapter2 的 contents 是乱序图片，words[i] 是对应图片的阅读序号。 */
internal fun orderedComicImages(chapter: ChapterDto?): List<String> {
    val contents = chapter?.contents.orEmpty()
    val words = chapter?.words.orEmpty()
    return contents.mapIndexedNotNull { index, element ->
        element.asUrl()?.let { url -> Triple(words.getOrNull(index) ?: index, index, url) }
    }.sortedWith(compareBy<Triple<Int, Int, String>> { it.first }.thenBy { it.second })
        .map { it.third }
}

private fun JsonElement?.userName(): String = when (this) {
    is JsonObject -> (this["nickname"] as? JsonPrimitive)?.content
        ?: (this["username"] as? JsonPrimitive)?.content
        ?: (this["name"] as? JsonPrimitive)?.content.orEmpty()
    is JsonPrimitive -> content
    else -> "匿名用户"
}

/** 题材元素可能是字符串，也可能是 {"name":"...","path_word":"..."} 对象 */
private fun JsonElement?.themeName(): String? = when (this) {
    is JsonPrimitive -> content.takeIf { it.isNotBlank() }
    is JsonObject -> (this["name"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
    else -> null
}

private fun JsonElement?.themePath(): String? = when (this) {
    is JsonObject -> ((this["path_word"] ?: this["pathWord"]) as? JsonPrimitive)?.content
        ?.takeIf { it.isNotBlank() }
    else -> null
}

/** 章节 contents 元素可能是字符串 URL，也可能是 {"url": "..."} 对象 */
internal fun JsonElement.asUrl(): String? = when (this) {
    is JsonPrimitive -> content.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    is JsonObject -> (this["url"] as? JsonPrimitive)?.content
        ?: (this["images"] as? JsonPrimitive)?.content
    else -> null
}
