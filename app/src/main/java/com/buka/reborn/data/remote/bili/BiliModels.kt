package com.buka.reborn.data.remote.bili

import com.buka.reborn.domain.model.ShelfItem

/**
 * 哔哩轻小说（www.bilinovel.net）免登录资源模型。
 * 字段命名对齐站点页面结构，由 BiliNovelParser 从 HTML 解析而来。
 */

/** 书籍卡片（文库 / 排行 / 搜索 / 首页共用） */
data class BiliBookCard(
    val aid: String,
    val title: String,
    val cover: String = "",
    val author: String = "",
    val brief: String = "",
    val score: String = "",
)

/** 书籍详情 */
data class BiliBookDetail(
    val aid: String,
    val title: String,
    val cover: String = "",
    val author: String = "",
    val status: String = "",
    val brief: String = "",
    val lastChapter: String = "",
    val lastChapterUrl: String = "",
    val updatedAt: Long = 0L,
)

/** 目录页：卷 + 卷下章节 */
data class BiliCatalog(
    val volumes: List<BiliVolume>,
)

data class BiliVolume(
    /** 卷页地址 /novel/{aid}/vol_{vid}.html，作为章节 uuid 键 */
    val volumeUrl: String,
    val name: String,
    val chapters: List<BiliChapterLink>,
)

data class BiliChapterLink(
    /** 章节地址 /novel/{aid}/{cid}.html */
    val url: String,
    val name: String,
)

/** 章节正文页 */
data class BiliChapterPage(
    val chapterId: String,
    val title: String,
    val paragraphs: List<String>,
    val imageUrls: List<String>,
    val prevUrl: String = "",
    val nextUrl: String = "",
    /** 同一章节的下一页地址（/novel/{aid}/{cid}_{page}.html），无更多页时为空 */
    val nextPageUrl: String = "",
    /** 书源返回的正文以“內容加載失敗”截断 */
    val contentTruncated: Boolean = false,
)

/** 章评列表（/comment/php/api.php?action=get_list） */
data class BiliComment(
    val author: String,
    val content: String,
    val time: String,
    val likes: Int = 0,
)

/**
 * 轻小说搜索命中站点图片验证码页。
 * 上层弹出验证码弹窗，用户输入后调用验证接口；通过后站点写入免验证 Cookie（30 分钟）。
 * [partialItems] 为同一次搜索中拷贝漫画源已返回的结果，验证弹窗期间仍可展示。
 */
class BiliSearchCaptchaRequired(
    val challenge: String,
    val image: ByteArray,
    val partialItems: List<ShelfItem> = emptyList(),
) : Exception("轻小说搜索需要输入验证码")
