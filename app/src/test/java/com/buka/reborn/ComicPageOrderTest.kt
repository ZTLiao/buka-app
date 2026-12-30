package com.buka.reborn

import com.buka.reborn.data.remote.dto.ChapterDto
import com.buka.reborn.data.repository.orderedComicImages
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ComicPageOrderTest {
    @Test fun chapterWordsDetermineReadingOrder() {
        val contents = Json.parseToJsonElement("""[{"url":"https://example.com/third"},{"url":"https://example.com/first"},{"url":"https://example.com/second"}]""")
            .let { it as kotlinx.serialization.json.JsonArray }
        assertEquals(
            listOf("https://example.com/first", "https://example.com/second", "https://example.com/third"),
            orderedComicImages(ChapterDto(contents = contents, words = listOf(2, 0, 1))),
        )
        assertEquals(
            listOf("https://example.com/third", "https://example.com/first", "https://example.com/second"),
            orderedComicImages(ChapterDto(contents = contents)),
        )
    }
}
