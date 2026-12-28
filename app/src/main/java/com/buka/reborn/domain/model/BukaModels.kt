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
)

data class CommentItem(
    val author: String,
    val content: String,
    val time: String,
    val likes: Int = 0,
)

data class UserSession(
    val token: String,
    val username: String,
    val nickname: String,
    val avatar: String,
)
