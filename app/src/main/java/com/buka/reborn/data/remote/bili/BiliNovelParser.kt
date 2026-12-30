package com.buka.reborn.data.remote.bili

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * 哔哩轻小说页面 HTML 解析器（纯正则，不引入额外依赖）。
 * 解析规则来自逆向项目实抓样本：
 *  - 列表卡片：<li class="book-li"> … <a href="/novel/{aid}.html"> … <img data-src=… alt=标题> …
 *  - 详情页：og:novel:* meta + #bookSummary content
 *  - 目录页：<div class="catalog-volume"> 卷块，<h3> 卷名，章节 <li class="chapter-li jsChapter"><a href="/novel/{aid}/{cid}.html"><span class="chapter-index">名</span>
 *  - 章节页：<div id="acontent"> 内 <p> 文本 或 <img class="imagecontent">，以及内联 ReadParams={…}
 */
object BiliNovelParser {

    // ---------- 通用 ----------

    private fun unescape(s: String): String = s
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&")

    private fun stripTags(html: String): String =
        unescape(html.replace(Regex("<[^>]+>"), "").replace(Regex("\\s+"), " ").trim())

    private fun absUrl(href: String): String = when {
        href.startsWith("http") -> href
        href.startsWith("//") -> "https:$href"
        href.startsWith("/") -> BiliNovelClient.BASE + href
        else -> BiliNovelClient.BASE + "/" + href
    }

    // ---------- 列表页（文库 / 排行 / 搜索结果共用） ----------

    private val BOOK_LI = Pattern.compile(
        "<li[^>]*class=\"[^\"]*book-li[^\"]*\"[^>]*>(.*?)</li>",
        Pattern.DOTALL,
    )
    private val NOVEL_LINK = Pattern.compile(
        "<a[^>]+href=\"(/novel/(\\d+)\\.html)\"[^>]*>",
    )
    private val LAZY_IMG = Pattern.compile(
        "<img[^>]+(?:data-src|src)=\"([^\"]+)\"[^>]*alt=\"([^\"]*)\"",
    )
    private val BOOK_TITLE = Pattern.compile(
        "<h4[^>]*class=\"[^\"]*book-title[^\"]*\"[^>]*>(.*?)</h4>",
        Pattern.DOTALL,
    )
    private val BOOK_DESC = Pattern.compile(
        "<p[^>]*class=\"[^\"]*book-(?:desc|intro)[^\"]*\"[^>]*>(.*?)</p>",
        Pattern.DOTALL,
    )
    private val BOOK_AUTHOR = Pattern.compile(
        "<span[^>]*class=\"[^\"]*book-author[^\"]*\"[^>]*>(.*?)</span>",
        Pattern.DOTALL,
    )
    private val BOOK_SCORE = Pattern.compile(
        "<span[^>]*class=\"[^\"]*corner[^\"]*\"[^>]*>\\s*<em[^>]*>([^<]+)</em>",
        Pattern.DOTALL,
    )

    /**
     * 解析书籍列表页。同一页面可能含多个 book-li（文库 / 排行）。
     * 按 aid 去重，保持页面出现顺序。
     */
    fun parseBookList(html: String): List<BiliBookCard> {
        val out = linkedMapOf<String, BiliBookCard>()
        val m = BOOK_LI.matcher(html)
        while (m.find()) {
            val block = m.group(1) ?: continue
            val lm = NOVEL_LINK.matcher(block)
            if (!lm.find()) continue
            val aid = lm.group(2) ?: continue
            if (out.containsKey(aid)) continue

            var title = ""
            val tm = BOOK_TITLE.matcher(block)
            if (tm.find()) title = stripTags(tm.group(1) ?: "")
            if (title.isBlank()) {
                // 退化为 a 标签文本 / img alt
                val im = LAZY_IMG.matcher(block)
                if (im.find()) title = unescape(im.group(2) ?: "")
            }

            var cover = ""
            val im = LAZY_IMG.matcher(block)
            if (im.find()) cover = absUrl(im.group(1) ?: "")

            var desc = ""
            val dm = BOOK_DESC.matcher(block)
            if (dm.find()) desc = stripTags(dm.group(1) ?: "")

            var author = ""
            val am = BOOK_AUTHOR.matcher(block)
            if (am.find()) author = stripTags(am.group(1) ?: "")

            var score = ""
            val sm = BOOK_SCORE.matcher(block)
            if (sm.find()) score = unescape(sm.group(1) ?: "").trim()

            if (title.isBlank()) continue
            out[aid] = BiliBookCard(
                aid = aid,
                title = title,
                cover = cover,
                author = author,
                brief = desc,
                score = score,
            )
        }
        return out.values.toList()
    }

    // ---------- 搜索验证页 ----------

    private val SEARCH_CHALLENGE = Pattern.compile(
        "name=\"search_challenge\"\\s+value=\"([^\"]+)\"",
    )

    /** 搜索命中站点图片验证码页时返回 challenge；正常结果页返回 null */
    fun parseSearchChallenge(html: String): String? {
        val m = SEARCH_CHALLENGE.matcher(html)
        if (!m.find()) return null
        return m.group(1) ?: ""
    }

    // ---------- 详情页 ----------

    private fun meta(html: String, prop: String): String? {
        val m = Pattern.compile(
            "<meta[^>]+property=\"$prop\"[^>]*content=\"([^\"]*)\"",
            Pattern.CASE_INSENSITIVE,
        ).matcher(html)
        return if (m.find()) unescape(m.group(1) ?: "").trim().ifBlank { null } else null
    }

    fun parseBookDetail(html: String, aid: String): BiliBookDetail {
        val title = meta(html, "og:novel:book_name")
            ?: meta(html, "og:title")
            ?: run {
                val m = Pattern.compile("<h1[^>]*class=\"[^\"]*book-title[^\"]*\"[^>]*>(.*?)</h1>", Pattern.DOTALL)
                    .matcher(html)
                if (m.find()) stripTags(m.group(1) ?: "") else ""
            }
        val cover = meta(html, "og:image") ?: run {
            val m = Pattern.compile("<img[^>]+class=\"[^\"]*book-cover[^\"]*\"[^>]*src=\"([^\"]+)\"")
                .matcher(html)
            if (m.find()) absUrl(m.group(1) ?: "") else ""
        }
        val author = meta(html, "og:novel:author") ?: ""
        val status = meta(html, "og:novel:status") ?: ""
        val lastChapter = meta(html, "og:novel:latest_chapter_name") ?: ""
        val lastChapterUrl = meta(html, "og:novel:latest_chapter_url").orEmpty()
        val updated = parseTime(meta(html, "og:novel:update_time"))

        // 简介：<section id="bookSummary" ...><content>...</content>
        var brief = ""
        val bm = Pattern.compile(
            "<section[^>]*id=\"bookSummary\"[^>]*>(.*?)</section>",
            Pattern.DOTALL,
        ).matcher(html)
        if (bm.find()) {
            val inner = bm.group(1) ?: ""
            val cm = Pattern.compile("<content>(.*?)</content>", Pattern.DOTALL).matcher(inner)
            brief = if (cm.find()) stripTags(cm.group(1) ?: "") else stripTags(inner)
        }
        if (brief.isBlank()) brief = meta(html, "og:description").orEmpty()

        return BiliBookDetail(
            aid = aid,
            title = title,
            cover = cover,
            author = author,
            status = status,
            brief = brief,
            lastChapter = lastChapter,
            lastChapterUrl = lastChapterUrl,
            updatedAt = updated,
        )
    }

    private fun parseTime(raw: String?): Long {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return 0L
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(s)?.time ?: 0L
        }.getOrDefault(0L)
    }

    // ---------- 目录页 ----------

    private val VOLUME_BLOCK = Pattern.compile(
        "<div[^>]*class=\"[^\"]*catalog-volume[^\"]*\"[^>]*>(.*?)(?=<div[^>]*class=\"[^\"]*catalog-volume|$)",
        Pattern.DOTALL,
    )
    private val VOLUME_HEADING = Pattern.compile(
        "<h3[^>]*>(.*?)</h3>",
        Pattern.DOTALL,
    )
    private val VOLUME_LINK = Pattern.compile(
        "<a[^>]+href=\"(/novel/\\d+/vol_(\\d+)\\.html)\"",
    )
    private val CHAPTER_LINK = Pattern.compile(
        "<a[^>]+href=\"(/novel/\\d+/(\\d+)\\.html)\"[^>]*>\\s*<span[^>]*class=\"[^\"]*chapter-index[^\"]*\"[^>]*>(.*?)</span>",
        Pattern.DOTALL,
    )

    fun parseCatalog(html: String): BiliCatalog {
        val volumes = mutableListOf<BiliVolume>()
        val m = VOLUME_BLOCK.matcher(html)
        while (m.find()) {
            val block = m.group(1) ?: continue
            // 卷名：第一个 <h3>
            val hm = VOLUME_HEADING.matcher(block)
            val name = if (hm.find()) stripTags(hm.group(1) ?: "") else "卷"
            // 卷链接：优先 h3 内的 a，其次块内第一个 vol_ 链接
            var volumeUrl = ""
            val vm = VOLUME_LINK.matcher(block)
            if (vm.find()) volumeUrl = vm.group(1) ?: ""
            if (volumeUrl.isBlank()) continue

            val chapters = mutableListOf<BiliChapterLink>()
            val cm = CHAPTER_LINK.matcher(block)
            while (cm.find()) {
                val href = cm.group(1) ?: continue
                val cName = stripTags(cm.group(3) ?: "")
                if (cName.isBlank()) continue
                chapters.add(BiliChapterLink(url = href, name = cName))
            }
            if (chapters.isEmpty()) continue
            volumes.add(BiliVolume(volumeUrl = volumeUrl, name = name, chapters = chapters))
        }
        return BiliCatalog(volumes = volumes)
    }

    // ---------- 章节页 ----------

    private val ACONTENT_OPEN = Pattern.compile(
        "<div[^>]*id=\"acontent\"[^>]*>",
        Pattern.CASE_INSENSITIVE,
    )
    private val DIV_TAG = Pattern.compile(
        "<(/?)div\\b[^>]*>",
        Pattern.CASE_INSENSITIVE,
    )
    private val PARAGRAPH_TAG = Pattern.compile(
        "<p\\b([^>]*)>(.*?)</p>",
        Pattern.DOTALL or Pattern.CASE_INSENSITIVE,
    )
    private val IMG_TAG = Pattern.compile(
        "<img\\b([^>]*)>",
        Pattern.CASE_INSENSITIVE,
    )
    private val IMG_ATTR = Pattern.compile(
        "([a-zA-Z0-9_:-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')",
    )
    private val READ_PARAMS = Pattern.compile(
        "ReadParams\\s*=\\s*\\{([^}]*)\\}",
    )
    private val ATITLE = Pattern.compile(
        "<h1[^>]*id=\"atitle\"[^>]*>(.*?)</h1>",
        Pattern.DOTALL,
    )

    /**
     * 提取 #acontent 的完整内容。站点会在正文前后插入 <div class="csgo"> / <div class="co">
     * 广告块，非贪婪匹配到第一个 </div> 会把整章正文吞掉，必须按 div 深度配对。
     */
    private fun extractAContent(html: String): String {
        val open = ACONTENT_OPEN.matcher(html)
        if (!open.find()) return ""
        val bodyStart = open.end()
        var depth = 1
        var pos = bodyStart
        val tag = DIV_TAG.matcher(html)
        while (tag.find(pos)) {
            depth += if (tag.group(1).isNullOrEmpty()) 1 else -1
            pos = tag.end()
            if (depth <= 0) return html.substring(bodyStart, tag.start())
        }
        return html.substring(bodyStart)
    }

    fun parseChapter(html: String): BiliChapterPage {
        // ReadParams
        var chapterId = ""
        var chapterName = ""
        var prevUrl = ""
        var nextUrl = ""
        val rm = READ_PARAMS.matcher(html)
        if (rm.find()) {
            val body = rm.group(1).orEmpty()
            chapterId = rp(body, "chapterid")
            chapterName = rp(body, "chaptername")
            prevUrl = rp(body, "url_previous")
            nextUrl = rp(body, "url_next")
        }

        // 正文
        var paragraphs = emptyList<String>()
        val images = mutableListOf<String>()
        var contentTruncated = false
        val content = extractAContent(html)
        if (content.isNotEmpty()) {
            contentTruncated = content.contains("內容加載失敗") || content.contains("内容加载失败")
            // 先取图床：站点懒加载图片为 src=占位SVG ... data-src=真图 ... class="imagecontent lazyload"，
            // 属性顺序不固定，必须按标签整体解析并优先取 data-src
            extractContentImages(content, images)
            // 同一页也可能同时含插图和正文，不能因为有图片而丢弃文本
            val rulesApplied = html.contains("JIEQI_READER_RULES_BEGIN") ||
                html.contains("0k7t7iag.js") || content.contains("data-k")
            paragraphs = extractParagraphs(content, if (rulesApplied) chapterId else "")
        }

        if (chapterName.isBlank()) {
            val tm = ATITLE.matcher(html)
            if (tm.find()) chapterName = stripTags(tm.group(1) ?: "")
        }
        // 站点长章节按页拆分：同章节下一页形如 /novel/{aid}/{cid}_2.html；
        // 末页的 url_next 指向下一章（无 _{page} 后缀），据此判断是否还有下一页
        val nextPageUrl = if (
            chapterId.isNotBlank() &&
            Regex("^/novel/\\d+/${Regex.escape(chapterId)}_\\d+\\.html$").matches(nextUrl)
        ) {
            nextUrl
        } else {
            ""
        }
        return BiliChapterPage(
            chapterId = chapterId,
            title = chapterName,
            paragraphs = paragraphs,
            imageUrls = images,
            prevUrl = prevUrl,
            nextUrl = nextUrl,
            nextPageUrl = nextPageUrl,
            contentTruncated = contentTruncated,
        )
    }

    /** 提取 #acontent 内正文插图，跳过懒加载占位图 */
    private fun extractContentImages(content: String, out: MutableList<String>) {
        val tag = IMG_TAG.matcher(content)
        while (tag.find()) {
            val attrs = tag.group(1).orEmpty()
            val map = HashMap<String, String>(8)
            val am = IMG_ATTR.matcher(attrs)
            while (am.find()) {
                map[am.group(1).lowercase(Locale.ROOT)] = am.group(2) ?: am.group(3).orEmpty()
            }
            val cls = map["class"].orEmpty()
            val real = map["data-src"] ?: map["data-original"] ?: map["src"] ?: ""
            if (real.isBlank()) continue
            if (!cls.contains("imagecontent") && map["data-src"] == null) continue
            val url = absUrl(real)
            if (url.contains("sloading.svg") || url.contains("loading.svg") || url.startsWith("data:image")) continue
            out.add(url)
        }
    }

    /**
     * 按阅读脚本 DOM 规则提取正文段落：
     *  - 剔除脚本插入的隐藏克隆干扰段落（data-k<hash(seed, i + n)>）；
     *  - 空 <p> 在脚本中保留原位、不参与洗牌，因此按非空槽位逆置换后回填；
     *  - chapterId 非空且 DOM 未执行过脚本时，还原 0k7t7iag.js 的段落置换。
     */
    private fun extractParagraphs(content: String, chapterId: String): List<String> {
        val pm = PARAGRAPH_TAG.matcher(content)
        val raw = mutableListOf<Pair<String, String?>>()
        while (pm.find()) {
            val attrs = pm.group(1).orEmpty()
            val text = stripTags(pm.group(2).orEmpty()).ifBlank { null }
            raw.add(attrs to text)
        }
        if (raw.isEmpty()) return emptyList()

        val alreadyRestored = raw.any { it.first.contains("data-k") }
        val hiddenKeys = if (chapterId.isNotBlank() && alreadyRestored) {
            BiliChapterOrder.hiddenCloneKeys(chapterId, raw.size)
        } else {
            emptySet()
        }
        val slots = raw.map { (attrs, text) ->
            val hidden = hiddenKeys.any { key -> attrs.contains("data-$key") }
            if (hidden) null else text
        }
        if (chapterId.isBlank() || alreadyRestored) return slots.filterNotNull()

        val restored = BiliChapterOrder.restore(slots.filterNotNull(), chapterId)
        var index = 0
        return slots.mapNotNull { slot -> if (slot == null) null else restored[index++] }
    }

    private fun rp(body: String, key: String): String {
        val m = Pattern.compile("$key\\s*:\\s*'([^']*)'").matcher(body)
        return if (m.find()) m.group(1) ?: "" else ""
    }
}
