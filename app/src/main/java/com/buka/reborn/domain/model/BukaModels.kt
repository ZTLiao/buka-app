package com.buka.reborn.domain.model

enum class ContentKind(val value: String) {
    COMIC("comic"), NOVEL("novel");

    companion object {
        fun from(value: String) = entries.firstOrNull { it.value == value } ?: COMIC
    }
}

/** 书架（收藏）排序方式，默认按作品更新时间 */
enum class ShelfSort(val value: String, val label: String) {
    UPDATED("updated", "更新时间"),
    READ("read", "最近阅读"),
    NAME("name", "名称");

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.value == value } ?: UPDATED
    }
}

/** 排行榜时间维度，对应 /api/v3/ranks 的 date_type */
enum class RankPeriod(val value: String, val label: String) {
    DAY("day", "日榜"),
    WEEK("week", "周榜"),
    MONTH("month", "月榜"),
    TOTAL("total", "总榜"),
}

/** 排行榜受众，对应 /api/v3/ranks 的 audience_type（ALL 不传，即全部） */
enum class RankAudience(val value: String?, val label: String) {
    ALL(null, "全部"),
    MALE("male", "男频"),
    FEMALE("female", "女频"),
}

data class ShelfItem(
    val kind: ContentKind = ContentKind.COMIC,
    val pathWord: String,
    val uuid: String = "",
    val title: String,
    val cover: String = "",
    val author: String = "",
    val status: String = "",
    val brief: String = "",
    val lastChapter: String = "",
    val lastChapterUuid: String = "",
    val updatedAt: Long = 0L,
    val popular: Int = 0,
    /** 题材名称（详情 / 搜索 / 列表返回的 theme 字段） */
    val themes: List<String> = emptyList(),
    /** 题材 path_word（搜索筛选按题材精确匹配） */
    val themePaths: List<String> = emptyList(),
)

/** 搜索状态筛选 */
enum class SearchStatus(val label: String, val finished: Boolean?) {
    ALL("全部", null),
    ONGOING("连载中", false),
    FINISHED("已完结", true),
}

/** 搜索排序 */
enum class SearchOrder(val label: String, val ordering: String?) {
    DEFAULT("默认", null),
    POPULAR("人气", "-popular"),
    UPDATED("最近更新", "-datetime_updated"),
    NEWEST("最新上架", "-datetime_created"),
}

/** 一页原始搜索结果：items 为应用筛选后的条目，rawCount 为该页服务端原始条数 */
data class SearchPage(
    val items: List<ShelfItem> = emptyList(),
    val rawCount: Int = 0,
)

data class ChapterGroup(
    val pathWord: String,
    val name: String,
    val count: Int,
)

data class ChapterItem(
    val uuid: String,
    val name: String,
    val ordered: Double = 0.0,
    val size: Int = 0,
    val groupPathWord: String = "default",
)

data class DetailPage(
    val item: ShelfItem,
    val groups: List<ChapterGroup>,
    val chapters: List<ChapterItem>,
    val isCollected: Boolean = false,
    /** 相关推荐（拷贝漫画详情 suggestion 字段） */
    val suggestions: List<ShelfItem> = emptyList(),
    /** 题材标签（拷贝漫画详情 theme 字段） */
    val themes: List<String> = emptyList(),
)

/** 本地已下载完成的章节（离线阅读用） */
data class LocalChapter(
    val images: List<String>,
    val chapterName: String = "",
)

data class MangaReaderPage(
    val images: List<String>,
    val prevUuid: String? = null,
    val nextUuid: String? = null,
    val chapterTitle: String = "",
)

data class NovelVolume(
    val id: String,
    val name: String,
    val txtAddr: String = "",
    val encoding: String = "",
    val chapterCount: Int = 0,
)

data class NovelTextPage(
    val title: String,
    val paragraphs: List<String>,
    val imageUrls: List<String> = emptyList(),
    val prevVolumeId: String? = null,
    val nextVolumeId: String? = null,
    /** 非空表示该章节还有后续页待加载（哔哩轻小说长章节分页） */
    val nextPageUrl: String? = null,
    /** 书源至少有一页返回了截断正文 */
    val contentTruncated: Boolean = false,
    /** 正文在这些段落之后被书源截断，用于在缺口处提示读者 */
    val truncatedAfter: Set<Int> = emptySet(),
)

enum class CommentSort(val label: String) {
    HOT("热度"),
    LATEST("最新"),
}

data class CommentItem(
    val author: String,
    val content: String,
    val time: String,
    val likes: Int = 0,
    val id: String = "",
    val uuid: String = "",
    /** 被回复者昵称（回复楼中楼时展示） */
    val replyTo: String = "",
    /** 子回复列表（接口返回或本地刚发出的回复） */
    val replies: List<CommentItem> = emptyList(),
    /** 本地已点赞（服务端未提供点赞写接口） */
    val liked: Boolean = false,
) {
    /** 稳定的本地标识：优先服务端 uuid / id，其次内容指纹 */
    val stableId: String
        get() = uuid.ifBlank { id.ifBlank { "${author}|${content}|${time}" } }

    /** 提交回复时带给服务端的目标 id（优先 uuid） */
    val replyTargetId: String
        get() = uuid.ifBlank { id }
}

/** 漫画题材（/api/v3/theme/comic/count），用于"最近更新"题材筛选 */
data class ThemeItem(
    val name: String,
    val pathWord: String,
    val count: Int = 0,
)

data class UserSession(
    val token: String,
    val username: String,
    val nickname: String,
    val avatar: String,
)
