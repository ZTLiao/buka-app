package com.buka.reborn

import com.buka.reborn.data.remote.bili.BiliNovelParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** 可选的本地网页样本测试；CI 使用 BiliChapterParserTest 的自包含用例。 */
class BiliPagingFixtureTest {
    private fun read(name: String): String {
        val directory = System.getenv("BILI_PAGING_FIXTURES")
        assumeTrue("Set BILI_PAGING_FIXTURES to run local HTML fixture tests", !directory.isNullOrBlank())
        val file = File(directory.orEmpty(), name)
        assumeTrue("Missing local HTML fixture: $name", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun firstPagePointsToNextPage() {
        val p = BiliNovelParser.parseChapter(read("ch1.html"))
        assertEquals("76759", p.chapterId)
        assertEquals("/novel/5366/76759_2.html", p.nextPageUrl)
        assertEquals("/novel/5366/129558.html", p.prevUrl)
        assertTrue(p.paragraphs.isNotEmpty())
        assertTrue(p.paragraphs.none { it.contains("內容加載失敗") })
    }

    @Test
    fun middlePagePointsToNextPage() {
        val p = BiliNovelParser.parseChapter(read("par_2.html"))
        assertEquals("76759", p.chapterId)
        assertEquals("/novel/5366/76759_3.html", p.nextPageUrl)
    }

    @Test
    fun lastPagePointsToNextChapter() {
        val p = BiliNovelParser.parseChapter(read("par_12.html"))
        assertEquals("76759", p.chapterId)
        assertEquals("", p.nextPageUrl)
        assertEquals("/novel/5366/76760.html", p.nextUrl)
        assertTrue(p.paragraphs.isNotEmpty())
    }

    @Test
    fun nextChapterFirstPage() {
        val p = BiliNovelParser.parseChapter(read("ch_next.html"))
        assertEquals("76760", p.chapterId)
        assertEquals("/novel/5366/76760_2.html", p.nextPageUrl)
    }

    @Test
    fun allPagesMerge() {
        val pages = (1..12).map { i -> BiliNovelParser.parseChapter(read("par_$i.html")) }
        val merged = pages.flatMap { it.paragraphs }
        val firstPage = pages.first().paragraphs.size
        assertTrue(merged.size > firstPage * 8)
    }
}
