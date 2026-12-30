package com.buka.reborn

import com.buka.reborn.data.remote.bili.BiliNovelParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
}
