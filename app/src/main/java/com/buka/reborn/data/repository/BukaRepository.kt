package com.buka.reborn.data.repository

import android.content.Context
import androidx.core.content.ContextCompat
import com.buka.reborn.data.local.BukaDao
import com.buka.reborn.data.local.DownloadEntity
import com.buka.reborn.data.local.FavoriteEntity
import com.buka.reborn.data.local.HistoryEntity
import com.buka.reborn.data.local.SettingsStore
import com.buka.reborn.data.remote.CopyApiClient
import com.buka.reborn.data.remote.CopyService
import com.buka.reborn.data.remote.dto.*
import com.buka.reborn.data.remote.protocol.CopyProtocol
import com.buka.reborn.domain.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
class BukaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: CopyApiClient,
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

    suspend fun hot(offset: Int = 0): List<ShelfItem> =
        api.request { it.ranks(limit = 21, offset = offset) }
            .list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.COMIC) }

    suspend fun recent(offset: Int = 0): List<ShelfItem> =
        api.request { it.newestUpdates(limit = 21, offset = offset) }
            .list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.COMIC) }

    suspend fun novels(offset: Int = 0): List<ShelfItem> =
        api.request { it.books(limit = 21, offset = offset, ordering = "-datetime_updated") }
            .list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.NOVEL) }

    suspend fun search(kind: ContentKind, query: String, offset: Int = 0): List<ShelfItem> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        val rows = if (kind == ContentKind.COMIC) {
            api.request { it.searchComic(query = q, limit = 20, offset = offset) }.list.orEmpty()
        } else {
            api.request { it.searchBooks(query = q, limit = 20, offset = offset) }.list.orEmpty()
        }
        return rows.mapNotNull { it.toShelfItem(kind) }
    }

    suspend fun detail(kind: ContentKind, pathWord: String): DetailPage {
        return if (kind == ContentKind.COMIC) {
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
            DetailPage(comic.toShelfItem(ContentKind.COMIC), groups, chapters, result.is_collect == true)
        } else {
            val result = api.request(
                validate = { dto ->
                    val book = dto.book
                    book != null && book.path_word == pathWord && !book.uuid.isNullOrBlank()
                },
            ) { it.bookDetail(pathWord) }
            val book = result.book!!
            val volumes = runCatching { api.request { it.bookVolumes(pathWord) } }
                .getOrDefault(VolumeListDto())
            val chapters = volumes.list.orEmpty().mapIndexed { idx, v ->
                ChapterItem(
                    uuid = v.id.orEmpty(),
                    name = v.name.orEmpty(),
                    ordered = idx.toDouble(),
                    size = v.chapter_count ?: v.size ?: 0,
                )
            }
            DetailPage(book.toShelfItem(ContentKind.NOVEL), emptyList(), chapters, result.is_collect == true)
        }
    }

    suspend fun chapters(
        kind: ContentKind,
        pathWord: String,
        groupPath: String,
        offset: Int = 0,
    ): List<ChapterItem> = if (kind == ContentKind.COMIC) {
        api.request { it.groupChapters(pathWord, groupPath, limit = 100, offset = offset) }
            .list.orEmpty().map { it.toChapter(groupPath) }
    } else {
        api.request { it.bookVolumes(pathWord) }.list.orEmpty().mapIndexed { idx, v ->
            ChapterItem(v.id.orEmpty(), v.name.orEmpty(), idx.toDouble(), v.chapter_count ?: 0)
        }
    }

    suspend fun chapterContent(pathWord: String, chapterUuid: String): MangaReaderPage {
        val result = api.request(
            validate = { dto -> !dto.chapter?.contents.isNullOrEmpty() },
        ) { it.chapterContent2(pathWord, chapterUuid) }
        return MangaReaderPage(
            images = result.chapter?.contents.orEmpty().mapNotNull { it.asUrl() },
            prevUuid = result.prev,
            nextUuid = result.next,
            chapterTitle = result.chapter?.name.orEmpty(),
        )
    }

    /**
     * 轻小说卷内容：
     * 1) 卷详情返回 volume.contents（章节段与 start_lines/end_lines）以及 txt_addr / txt_encoding；
     * 2) 若段内 content 有内联正文则直接使用，否则从 CDN 拉取 TXT 并按原编码（GBK/UTF-8）解码。
     */
    suspend fun novelVolume(pathWord: String, volumeId: String): NovelTextPage {
        val result = api.request { it.bookVolumeContent(pathWord, volumeId) }
        val volume = result.volume
        val sections = volume?.contents.orEmpty()
        // content_type=2 为插图（content 是图片 URL）；content_type=1 才是正文文本段
        val images = mutableListOf<String>()
        val inlineTexts = mutableListOf<String>()
        sections.forEach { sec ->
            val c = sec.content?.trim().orEmpty()
            if (c.isEmpty()) return@forEach
            if (sec.content_type == 2 || c.startsWith("http://") || c.startsWith("https://")) {
                images.add(c)
            } else {
                inlineTexts.add(c)
            }
        }
        val rootTexts = result.contents.orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }
        val rawText = when {
            inlineTexts.isNotEmpty() -> inlineTexts.joinToString("\n")
            rootTexts.isNotEmpty() -> rootTexts.joinToString("\n")
            else -> {
                val txtUrl = volume?.txt_addr ?: result.txt_addr
                if (txtUrl.isNullOrBlank()) "" else readNovelTxt(txtUrl, volume?.txt_encoding ?: result.txt_encoding)
            }
        }
        val lines = mutableListOf<String>()
        rawText.split("\r\n", "\n", "\r").forEach { raw ->
            val trimmed = raw.trim()
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                images.add(trimmed)
            } else if (trimmed.isNotEmpty()) {
                lines.add(trimmed)
            }
        }
        return NovelTextPage(
            title = volume?.name.orEmpty(),
            paragraphs = lines,
            imageUrls = images,
            prevVolumeId = volume?.prev,
            nextVolumeId = volume?.next,
        )
    }

    private suspend fun readNovelTxt(url: String, encoding: String?): String {
        val bytes = api.fetchBytes(url)
        val candidates = linkedSetOf<Charset>()
        when {
            encoding.isNullOrBlank() -> Unit
            encoding.equals("GBK", true) || encoding.equals("GB2312", true) -> candidates.add(Charset.forName("GB18030"))
            encoding.equals("UTF-8", true) || encoding.equals("UTF8", true) -> candidates.add(Charsets.UTF_8)
            else -> runCatching { candidates.add(Charset.forName(encoding)) }
        }
        candidates.add(Charset.forName("GB18030"))
        candidates.add(Charsets.UTF_8)
        candidates.forEach { cs ->
            runCatching {
                val text = String(bytes, cs)
                if (!text.contains('\uFFFD')) return text
            }
        }
        return String(bytes, Charsets.UTF_8)
    }

    suspend fun comments(kind: ContentKind, uuid: String, offset: Int = 0): List<CommentItem> {
        if (uuid.isBlank()) return emptyList()
        return runCatching {
            if (kind == ContentKind.COMIC) {
                api.request { it.comments(comicId = uuid, limit = 20, offset = offset) }
            } else {
                api.request { it.bookComments(bookId = uuid, limit = 20, offset = offset) }
            }.list.orEmpty().map { dto ->
                CommentItem(
                    author = dto.displayAuthor.ifBlank { dto.user.userName() },
                    content = dto.displayContent,
                    time = dto.displayTime,
                    likes = dto.displayLikes,
                )
            }
        }.getOrDefault(emptyList())
    }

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

    suspend fun deleteDownload(chapterUuid: String) {
        val row = dao.downloads().firstOrNull()?.firstOrNull { it.chapterUuid == chapterUuid }
        if (!row?.filePath.isNullOrBlank()) {
            runCatching { File(row!!.filePath).deleteRecursively() }
        }
        dao.deleteDownload(chapterUuid)
    }

    private fun safeName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").take(60).ifBlank { "untitled" }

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

    /** 注册新账号：与登录一致的 salt + Base64(password-salt) 编码 */
    suspend fun register(username: String, password: String): Result<UserSession> = runCatching {
        api.clearSession()
        val salt = CopyProtocol.randomSalt()
        val body = api.form(
            "username" to username,
            "password" to CopyProtocol.encodePassword(password, salt),
            "salt" to salt.toString(),
        )
        val result = api.request(authenticated = true) { it.register(body) }
        val token = result.token.orEmpty()
        require(token.isNotBlank()) { "注册未返回 Token" }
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

    /** 头像可能是完整地址，也可能是站内相对路径，统一成可加载的 URL */
    private fun normalizeAvatar(raw: String?): String {
        val v = raw?.trim().orEmpty()
        return when {
            v.isEmpty() -> ""
            v.startsWith("http://") || v.startsWith("https://") -> v
            v.startsWith("//") -> "https:$v"
            v.startsWith("/") -> currentHost.trimEnd('/') + v
            else -> currentHost.trimEnd('/') + "/" + v
        }
    }

    suspend fun remoteFavorites(kind: ContentKind): List<ShelfItem> {
        if (!isLoggedIn()) return emptyList()
        return runCatching {
            if (kind == ContentKind.COMIC) {
                api.request(authenticated = true) { it.collectComics(limit = 100, offset = 0) }
                    .list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.COMIC) }
            } else {
                api.request(authenticated = true) { it.collectBooks(limit = 100, offset = 0) }
                    .list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.NOVEL) }
            }
        }.getOrDefault(emptyList())
    }

    /** 登录后同步线上收藏与阅读历史到本地书架（只拉取，不回写远端） */
    suspend fun syncRemoteShelf() {
        if (!isLoggedIn()) return
        remoteFavorites(ContentKind.COMIC).forEach { saveLocalFavorite(it) }
        remoteFavorites(ContentKind.NOVEL).forEach { saveLocalFavorite(it) }
        val comicHistory = runCatching {
            api.request(authenticated = true) { it.browseComics(limit = 30, offset = 0) }
                .list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.COMIC) }
        }.getOrDefault(emptyList())
        val novelHistory = runCatching {
            api.request(authenticated = true) { it.browseBooks(limit = 30, offset = 0) }
                .list.orEmpty().mapNotNull { it.toShelfItem(ContentKind.NOVEL) }
        }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        // 线上浏览记录只补充本地不存在的历史；本地已有详细记录（含章节 uuid / 页码）时绝不覆盖
        (comicHistory + novelHistory).forEachIndexed { idx, item ->
            recordHistoryIfAbsent(item, at = now - idx * 60_000L)
        }
    }

    /** 只在本地没有这条历史时写入（用于同步线上浏览记录，保留本地阅读进度） */
    suspend fun recordHistoryIfAbsent(item: ShelfItem, at: Long = System.currentTimeMillis()) {
        val key = "${item.kind.value}:${item.pathWord}"
        if (runCatching { dao.historyItem(key) }.getOrNull() != null) return
        dao.upsertHistory(
            HistoryEntity(
                key = key,
                kind = item.kind.value,
                pathWord = item.pathWord,
                title = item.title,
                cover = item.cover,
                chapterUuid = "",
                chapterName = "",
                page = 0,
                updatedAt = at,
            ),
        )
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
            ),
        )
    }

    /**
     * 刷新未同步过 / 缺少最新章节信息的本地收藏（如未登录时收藏的作品），用于判断是否有更新。
     * 逐部拉一次详情，每次最多 [limit] 部，避免一次请求过多。
     */
    suspend fun refreshFavoriteMeta(limit: Int = 6): Int {
        val all = runCatching { dao.favorites().firstOrNull() }.getOrNull().orEmpty()
        val targets = all.filter { it.updateAt == 0L || it.lastChapter.isBlank() }.take(limit)
        var changed = 0
        targets.forEach { fav ->
            runCatching {
                val page = detail(ContentKind.from(fav.kind), fav.pathWord)
                if (page.item.lastChapter.isNotBlank() || page.item.updatedAt > 0) {
                    saveLocalFavorite(page.item)
                    changed++
                }
            }
        }
        return changed
    }

    /** 当前是否已登录（供界面判断是否还能拉线上收藏） */
    suspend fun loggedIn(): Boolean = isLoggedIn()

    suspend fun setFavorite(item: ShelfItem, collect: Boolean) {
        if (collect) saveLocalFavorite(item)
        else dao.deleteFavorite("${item.kind.value}:${item.pathWord}")
        if (isLoggedIn() && item.uuid.isNotBlank()) {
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
        brief = brief.orEmpty(),
        lastChapter = last_chapter.orEmpty(),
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
    lastChapterUuid = last_chapter?.uuid ?: latest_volume?.id.orEmpty(),
    updatedAt = parseTimeMillis(datetime_updated),
    popular = popular ?: 0,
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

private fun JsonElement?.userName(): String = when (this) {
    is JsonObject -> (this["nickname"] as? JsonPrimitive)?.content
        ?: (this["username"] as? JsonPrimitive)?.content
        ?: (this["name"] as? JsonPrimitive)?.content.orEmpty()
    is JsonPrimitive -> content
    else -> "匿名用户"
}

/** 章节 contents 元素可能是字符串 URL，也可能是 {"url": "..."} 对象 */
internal fun JsonElement.asUrl(): String? = when (this) {
    is JsonPrimitive -> content.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    is JsonObject -> (this["url"] as? JsonPrimitive)?.content
        ?: (this["images"] as? JsonPrimitive)?.content
    else -> null
}
