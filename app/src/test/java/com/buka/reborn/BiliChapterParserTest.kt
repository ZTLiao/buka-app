package com.buka.reborn

import com.buka.reborn.data.remote.bili.BiliChapterOrder
import com.buka.reborn.data.remote.bili.BiliCookieJar
import com.buka.reborn.data.remote.bili.BiliNovelClient
import com.buka.reborn.data.remote.bili.BiliNovelParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test

class BiliChapterParserTest {
    private fun html(next: String, content: String) = """
        <script>var ReadParams={chapterid:'123',chaptername:'第一卷',url_previous:'/novel/9/122.html',url_next:'$next'}</script>
        <div id="acontent">$content</div>
    """.trimIndent()

    @Test
    fun pageLinksStayInsideChapterUntilLastPage() {
        val first = BiliNovelParser.parseChapter(html("/novel/9/123_2.html", "<p>第一段</p>"))
        val last = BiliNovelParser.parseChapter(html("/novel/9/124.html", "<p>末段</p>"))
        assertEquals("/novel/9/123_2.html", first.nextPageUrl)
        assertEquals("", last.nextPageUrl)
        assertEquals("/novel/9/124.html", last.nextUrl)
    }

    @Test
    fun detectsTruncatedSourceAndKeepsTextAlongsideImages() {
        val page = BiliNovelParser.parseChapter(html("/novel/9/124.html", """
            <p>正文</p><img class="imagecontent" src="/image.jpg">
            <p>更多正文</p><p>末尾……（內容加載失敗！請刷新或更換瀏覽器）
        """.trimIndent()))
        assertEquals(listOf("正文", "更多正文"), page.paragraphs)
        assertEquals(listOf("https://www.bilinovel.net/image.jpg"), page.imageUrls)
        assertTrue(page.contentTruncated)
        assertFalse(BiliNovelParser.parseChapter(html("/novel/9/124.html", "<p>完整正文</p>")).contentTruncated)
    }

    @Test
    fun twelvePageChapterKeepsAllParagraphsAndStopsAtNextChapter() {
        val pages = (1..12).map { page ->
            val next = if (page == 12) "/novel/9/124.html" else "/novel/9/123_${page + 1}.html"
            BiliNovelParser.parseChapter(html(next, "<p>第${page}页第一段</p><p>第${page}页第二段</p>"))
        }
        assertEquals(24, pages.flatMap { it.paragraphs }.size)
        assertEquals("第12页第二段", pages.flatMap { it.paragraphs }.last())
        assertTrue(pages.dropLast(1).all { it.nextPageUrl.isNotBlank() })
        assertEquals("", pages.last().nextPageUrl)
    }

    @Test
    fun nestedAdDivDoesNotSwallowChapterParagraphs() {
        val page = BiliNovelParser.parseChapter("""
            <script>var ReadParams={chapterid:'225496',chaptername:'测试',url_next:'/novel/1/225497.html'}</script>
            <div id="acontent" class="contente"><div class="csgo"><script>adsbygoogle.push({});</script></div>
            <p>第一段</p><p>第二段</p>
            <div class="co"><script>adsbygoogle.push({});</script></div>
            </div>
        """.trimIndent())
        assertEquals(listOf("第一段", "第二段"), page.paragraphs)
    }

    @Test
    fun restoresObfuscatedReaderParagraphOrder() {
        val paragraphs = (0 until 25).map { "段$it" }
        val html = """
            <script src="/themes/zhmb/js/0k7t7iag.js"></script>
            <script>var ReadParams={chapterid:'225496',chaptername:'测试',url_next:'/novel/1/225497.html'}</script>
            <div id="acontent">${paragraphs.joinToString("") { "<p>$it</p>" }}</div>
        """.trimIndent()
        val expected = listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15,
            16, 17, 18, 19, 24, 20, 23, 22, 21).map { "段$it" }
        assertEquals(expected, BiliNovelParser.parseChapter(html).paragraphs)
    }

    @Test
    fun emptyParagraphsKeepTheirSlotsDuringRestore() {
        val slots = listOf("<p>段0</p>", "<p></p>", "<p>段1</p>") +
            (2 until 25).map { "<p>段$it</p>" }
        val html = """
            <script src="/themes/zhmb/js/0k7t7iag.js"></script>
            <script>var ReadParams={chapterid:'225496',chaptername:'测试',url_next:'/novel/1/225497.html'}</script>
            <div id="acontent">${slots.joinToString("")}</div>
        """.trimIndent()
        val paragraphs = (0 until 25).map { "段$it" }
        val expected = BiliChapterOrder.restore(paragraphs, "225496")
        assertEquals(expected, BiliNovelParser.parseChapter(html).paragraphs)
    }

    @Test
    fun dropsHiddenCloneParagraphsFromScriptedDom() {
        val seed = BiliChapterOrder.seedFor("225496")!!
        val normal = (0 until 25).map { "段$it" }
        val hidden = (0 until 20).map {
            "<p data-${BiliChapterOrder.dataKey(seed, it + 25)}=\"\">干扰$it</p>"
        }
        val html = """
            <script>var ReadParams={chapterid:'225496',chaptername:'测试',url_next:'/novel/1/225497.html'}</script>
            <div id="acontent">${normal.joinToString("") { "<p data-${BiliChapterOrder.dataKey(seed, 0)}=\"\">$it</p>" }}${hidden.joinToString("")}</div>
        """.trimIndent()
        assertEquals(normal, BiliNovelParser.parseChapter(html).paragraphs)
    }

    @Test
    fun extractsLazyLoadedIllustrationImagesRegardlessOfAttributeOrder() {
        val html = """
            <script>var ReadParams={chapterid:'350527',chaptername:'插圖',url_next:'/novel/5600/350528.html'}</script>
            <div id="acontent" class="contente"><p></p>
            <img src="/images/sloading.svg" data-src="https://img3.readpai.com/5/5600/350527/334828.jpeg" class="imagecontent lazyload">
            <img class="imagecontent lazyload" data-src="https://img3.readpai.com/5/5600/350527/334829.jpeg" src="/images/sloading.svg">
            <img src="/images/sloading.svg" alt="占位">
            </div>
        """.trimIndent()
        val page = BiliNovelParser.parseChapter(html)
        assertEquals(
            listOf(
                "https://img3.readpai.com/5/5600/350527/334828.jpeg",
                "https://img3.readpai.com/5/5600/350527/334829.jpeg",
            ),
            page.imageUrls,
        )
        assertEquals("", page.nextPageUrl)
    }

    @Test
    fun cookieJarSeedsNightCookieForFullChapterContent() {
        val jar = BiliCookieJar()
        val url = (BiliNovelClient.BASE + "/novel/1/225496.html").toHttpUrl()
        assertEquals("0", jar.loadForRequest(url).firstOrNull { it.name == "night" }?.value)
        jar.rotateNightCookie()
        assertEquals("1", jar.loadForRequest(url).firstOrNull { it.name == "night" }?.value)
    }
}
