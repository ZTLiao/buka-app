package com.buka.reborn.data.remote.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 兼容 status 字段：详情接口为 {"value":0,"display":"連載中"}，列表接口为 Int 0/1 */
internal fun JsonElement?.statusTextOf(): String = when (this) {
    is JsonPrimitive -> when (content) {
        "0" -> "连载中"
        "1" -> "已完结"
        else -> content
    }
    is kotlinx.serialization.json.JsonObject -> (this["display"] as? JsonPrimitive)?.content
        ?: (this["value"] as? JsonPrimitive)?.content.orEmpty()
    else -> ""
}

/** CopyManga统一响应包：code=200 才算业务成功，HTTP 200 不代表成功 */
@Serializable
data class ApiEnvelope<T>(
    val code: Int = -1,
    val message: String? = null,
    val results: T? = null,
)

@Serializable
data class TextValue(
    val display: String? = null,
    val value: String? = null,
) {
    val text: String get() = display ?: value.orEmpty()
}

@Serializable
data class AuthorDto(
    val uuid: String? = null,
    val name: String? = null,
    val path_word: String? = null,
    val alias: String? = null,
)

@Serializable
data class CoverDto(
    val url: String? = null,
)

@Serializable
data class ComicDto(
    val uuid: String? = null,
    val path_word: String? = null,
    val pathWord: String? = null,
    val name: String? = null,
    val title: String? = null,
    val alias: String? = null,
    val brief: String? = null,
    val cover: String? = null,
    val status: JsonElement? = null,
    val author: List<AuthorDto>? = null,
    val authors: List<AuthorDto>? = null,
    val last_chapter: LastChapterDto? = null,
    val last_chapter_name: String? = null,
    val popular: Int? = null,
    val datetime_updated: String? = null,
    val theme: List<JsonElement>? = null,
    val is_finish: Int? = null,
    val free_type: TextValue? = null,
) {
    val path: String get() = path_word ?: pathWord.orEmpty()
    val displayName: String get() = name ?: title.orEmpty()
    val authorText: String get() = (author ?: authors.orEmpty()).joinToString("、") { it.name.orEmpty() }
        .trim('、')
    val statusText: String get() = status.statusTextOf()
    val lastChapterText: String get() = last_chapter?.name ?: last_chapter_name.orEmpty()
}

@Serializable
data class LastChapterDto(
    val uuid: String? = null,
    val id: String? = null,
    val name: String? = null,
    val ordered: Double? = null,
)

@Serializable
data class ComicGroupDto(
    val path_word: String? = null,
    val pathWord: String? = null,
    val name: String? = null,
    val count: Int? = null,
) {
    val path: String get() = path_word ?: pathWord ?: "default"
}

@Serializable
data class ChapterDto(
    val uuid: String? = null,
    val name: String? = null,
    val ordered: Double? = null,
    val size: Int? = null,
    val prev: String? = null,
    val next: String? = null,
    val type: Int? = null,
    val words: List<String>? = null,
    val contents: List<JsonElement>? = null,
    val datetime_updated: String? = null,
)

/** /api/v3/comic2 的 groups 实际为 {"default":{...},"tankobon":{...}} 对象，兼容数组形态 */
internal fun JsonElement?.asGroupList(): List<ComicGroupDto> = when (this) {
    is JsonArray -> mapNotNull { runCatching {
        com.buka.reborn.data.remote.protocol.CopyNodeManager.COPY_JSON
            .decodeFromJsonElement(ComicGroupDto.serializer(), it)
    }.getOrNull() }
    is JsonObject -> values.mapNotNull { runCatching {
        com.buka.reborn.data.remote.protocol.CopyNodeManager.COPY_JSON
            .decodeFromJsonElement(ComicGroupDto.serializer(), it)
    }.getOrNull() }
    else -> emptyList()
}

@Serializable
data class ComicDetailDto(
    val comic: ComicDto? = null,
    val groups: JsonElement? = null,
    val suggestion: List<ComicDto>? = null,
    val is_collect: Boolean? = null,
) {
    val groupList: List<ComicGroupDto> get() = groups.asGroupList()
}

@Serializable
data class ChapterListDto(
    val total: Int? = null,
    val list: List<ChapterDto>? = null,
    val limit: Int? = null,
    val offset: Int? = null,
)

@Serializable
data class ChapterContentDto(
    val chapter: ChapterDto? = null,
    val comic: ComicDto? = null,
    val prev: String? = null,
    val next: String? = null,
    val is_free: Boolean? = null,
    val show_ad: Int? = null,
)

@Serializable
data class SearchRowDto(
    val comic: ComicDto? = null,
    val book: BookDto? = null,
    val cartoon: ComicDto? = null,
    val name: String? = null,
    val title: String? = null,
    val path_word: String? = null,
    val uuid: String? = null,
    val cover: String? = null,
    val author: JsonElement? = null,
    val brief: String? = null,
    val last_chapter: String? = null,
    /** 浏览记录（/member/browse/comics|books）返回的最近阅读章节 */
    val last_chapter_id: String? = null,
    val last_chapter_name: String? = null,
    val total: Int? = null,
    val popular: Int? = null,
    val datetime_updated: String? = null,
    val status: JsonElement? = null,
    val theme: List<JsonElement>? = null,
    val last_browse_id: String? = null,
    val last_browse_name: String? = null,
    val last_browse: JsonElement? = null,
    val datetime_browse: String? = null,
) {
    /** 云端浏览记录中的上次阅读章节（uuid / 名称），兼容 last_browse / last_chapter 两种字段 */
    val browseChapterUuid: String
        get() = last_browse_id.orEmpty().ifBlank { last_chapter_id.orEmpty() }.ifBlank {
            when (val b = last_browse) {
                is JsonObject -> (b["uuid"] as? JsonPrimitive)?.content
                    ?: (b["chapter_uuid"] as? JsonPrimitive)?.content
                    ?: (b["id"] as? JsonPrimitive)?.content.orEmpty()
                is JsonPrimitive -> b.content
                else -> ""
            }
        }
    val browseChapterName: String
        get() = last_browse_name.orEmpty().ifBlank { last_chapter_name.orEmpty() }.ifBlank {
            when (val b = last_browse) {
                is JsonObject -> (b["name"] as? JsonPrimitive)?.content.orEmpty()
                is JsonPrimitive -> b.content
                else -> ""
            }
        }

    val authorText: String get() = when (author) {
        is JsonPrimitive -> author.content
        is JsonArray -> author.joinToString("、") { ((it as? JsonObject)?.get("name") as? JsonPrimitive)?.content.orEmpty() }
            .trim('、')
        else -> ""
    }
}

@Serializable
data class SearchResultDto(
    val list: List<SearchRowDto>? = null,
    val total: Int? = null,
    val limit: Int? = null,
    val offset: Int? = null,
)

@Serializable
data class BookDto(
    val uuid: String? = null,
    val path_word: String? = null,
    val pathWord: String? = null,
    val name: String? = null,
    val title: String? = null,
    val brief: String? = null,
    val cover: String? = null,
    val author: List<AuthorDto>? = null,
    val author_name: String? = null,
    val status: JsonElement? = null,
    val last_chapter: LastChapterDto? = null,
    val latest_volume: VolumeDto? = null,
    val words: Int? = null,
    val total: Int? = null,
    val popular: Int? = null,
    val datetime_updated: String? = null,
    val theme: List<JsonElement>? = null,
) {
    val path: String get() = path_word ?: pathWord.orEmpty()
    val displayName: String get() = name ?: title.orEmpty()
    val authorText: String get() = author_name ?: author.orEmpty().joinToString("、") { it.name.orEmpty() }
    val statusText: String get() = status.statusTextOf()
}

@Serializable
data class BookDetailDto(
    val book: BookDto? = null,
    val is_collect: Boolean? = null,
    val suggestion: List<BookDto>? = null,
)

/** 卷内章节条目：content 可能为内联正文，也可能为 null（需按行号从 txt_addr 切分） */
@Serializable
data class VolumeContentItemDto(
    val name: String? = null,
    val content_type: Int? = null,
    val content: String? = null,
    val start_lines: Int? = null,
    val end_lines: Int? = null,
)

@Serializable
data class VolumeDto(
    val id: String? = null,
    val name: String? = null,
    val book_path_word: String? = null,
    val txt_addr: String? = null,
    val txt_encoding: String? = null,
    val contents: List<VolumeContentItemDto>? = null,
    val chapter_count: Int? = null,
    val size: Int? = null,
    val index: Int? = null,
    val sort: Int? = null,
    val prev: String? = null,
    val next: String? = null,
)

@Serializable
data class VolumeListDto(
    val list: List<VolumeDto>? = null,
    val total: Int? = null,
)

@Serializable
data class VolumeContentDto(
    val volume: VolumeDto? = null,
    val book: BookDto? = null,
    val contents: List<JsonElement>? = null,
    val txt_addr: String? = null,
    val txt_encoding: String? = null,
)

@Serializable
data class HomeIndexDto(
    val recs: List<JsonElement>? = null,
    val banners: List<JsonElement>? = null,
    val cartoons: List<JsonElement>? = null,
    val comics: List<JsonElement>? = null,
    val books: List<JsonElement>? = null,
    val topics: List<JsonElement>? = null,
    val results: JsonElement? = null,
)

@Serializable
data class RankDto(
    val list: List<SearchRowDto>? = null,
    val total: Int? = null,
    val limit: Int? = null,
    val offset: Int? = null,
)

@Serializable
data class FilterResultDto(
    val results: List<JsonElement>? = null,
    val list: List<JsonElement>? = null,
    val total: Int? = null,
)

@Serializable
data class LoginResultDto(
    val token: String? = null,
    val user_id: String? = null,
    val username: String? = null,
    val nickname: String? = null,
    val avatar: String? = null,
)

@Serializable
data class MemberInfoDto(
    val username: String? = null,
    val nickname: String? = null,
    val avatar: String? = null,
    val user_id: String? = null,
    val premium: JsonElement? = null,
)

@Serializable
data class FavoriteListDto(
    val list: List<SearchRowDto>? = null,
    val total: Int? = null,
    val limit: Int? = null,
    val offset: Int? = null,
)

@Serializable
data class NetworkResultDto(
    val api: JsonElement? = null,
    val in_mainland: Boolean? = null,
    val domain: JsonElement? = null,
)

@Serializable
data class CommentDto(
    val uuid: String? = null,
    val id: JsonElement? = null,
    val content: String? = null,
    val comment: String? = null,
    val user_name: String? = null,
    val user: JsonElement? = null,
    val datetime_created: String? = null,
    val create_at: String? = null,
    val like_count: Int? = null,
    val count: Int? = null,
    val parent_id: JsonElement? = null,
    val reply_id: JsonElement? = null,
    val parent_user_name: String? = null,
    val reply_user_name: String? = null,
    val datetime_reply: String? = null,
    val children: List<CommentDto>? = null,
    val replies: List<CommentDto>? = null,
    val reply_list: List<CommentDto>? = null,
    val is_like: Boolean? = null,
    val has_like: Boolean? = null,
) {
    val displayContent: String get() = comment ?: content.orEmpty()
    val displayAuthor: String get() = user_name ?: ""
    val displayTime: String get() = create_at ?: datetime_created.orEmpty()
    val displayLikes: Int get() = count ?: like_count ?: 0
    val displayId: String
        get() = when (val v = id) {
            is JsonPrimitive -> v.content
            else -> ""
        }
    val displayReplyTo: String
        get() = parent_user_name?.takeIf { it.isNotBlank() }
            ?: reply_user_name?.takeIf { it.isNotBlank() }.orEmpty()
    val displayReplies: List<CommentDto>
        get() = (children ?: replies ?: reply_list).orEmpty()
}

@Serializable
data class CommentListDto(
    val list: List<CommentDto>? = null,
    val total: Int? = null,
)

@Serializable
data class TopicDto(
    val uuid: String? = null,
    val path_word: String? = null,
    val title: String? = null,
    val cover: String? = null,
    val brief: String? = null,
)

@Serializable
data class TopicListDto(
    val list: List<TopicDto>? = null,
    val total: Int? = null,
)

@Serializable
data class GenericResultsDto(
    val list: List<JsonElement>? = null,
    val total: Int? = null,
    val config: JsonElement? = null,
    val results: JsonElement? = null,
)
