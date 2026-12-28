package com.buka.reborn

import com.buka.reborn.data.remote.CopyApiClient
import com.buka.reborn.data.remote.CopyService
import com.buka.reborn.data.remote.dto.ApiEnvelope
import com.buka.reborn.data.remote.dto.BookDetailDto
import com.buka.reborn.data.remote.dto.CommentListDto
import com.buka.reborn.data.remote.dto.ChapterContentDto
import com.buka.reborn.data.remote.dto.ComicDetailDto
import com.buka.reborn.data.remote.dto.SearchResultDto
import com.buka.reborn.data.remote.dto.VolumeContentDto
import com.buka.reborn.data.remote.dto.VolumeListDto
import com.buka.reborn.data.remote.protocol.CopyCookieJar
import com.buka.reborn.data.remote.protocol.CopyNodeManager
import com.buka.reborn.data.remote.protocol.CopyProtocol
import com.buka.reborn.data.repository.asUrl
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test
import retrofit2.http.GET
import retrofit2.http.POST
import java.lang.reflect.Method

class CopyProtocolTest {

    @Test
    fun signatureMatchesRealCapturedVector() {
        assertEquals("3af08590311032efe0660550a0563a53", CopyProtocol.TAP_STRING)
        assertEquals("b4c89ca4104ea9a97750314d791520ac", CopyProtocol.umString)
        assertEquals(
            "de67f0857f2c4882459c761687db8b2928a489451f418f01b59145e5fbd3f0e8",
            CopyProtocol.authSignature("1767081150"),
        )
    }

    @Test
    fun loginPasswordEncoding() {
        assertEquals("MTIzNC01Njc4", CopyProtocol.encodePassword("1234", 5678))
    }

    @Test
    fun authHeadersContainFullBaseline() {
        CopyProtocol.init("CesTp5KzGhSG480Y", null)
        val headers = CopyProtocol.authHeaders()
        val expected = setOf(
            "Accept", "User-Agent", "accept-encoding", "platform", "source",
            "version", "versionCode", "webp", "region",
            "referer", "deviceInfo", "pseudoID", "umString", "device", "dt",
            "X-Auth-Timestamp", "X-Auth-Signature",
        )
        assertTrue(expected.all { headers.containsKey(it) })
        assertEquals("gzip", headers["accept-encoding"])
        // 未登录绝不发送空 authorization 头（命中该条件会导致 comic2 返回 210 反破解）
        assertFalse(headers.containsKey("authorization"))
        assertEquals("zh-CN", headers["Accept-Language"])
        assertEquals("3", headers["platform"])
        assertEquals("copyApp", headers["source"])
        assertEquals("COPY/3.1.1", headers["User-Agent"])
        assertEquals(64, headers["X-Auth-Signature"]!!.length)

        CopyProtocol.setToken("valid_token_123")
        val authed = CopyProtocol.authHeaders()
        assertEquals("Token valid_token_123", authed["authorization"])
        CopyProtocol.setToken(null)
        assertFalse(CopyProtocol.authHeaders().containsKey("authorization"))
    }

    @Test
    fun deviceFingerprintIsSameOrigin() {
        CopyProtocol.initDevice("a1b2c3d4e5f6g7h8", null, null)
        val firstPseudo = CopyProtocol.pseudoId
        assertEquals(16, firstPseudo.length)
        assertTrue(firstPseudo.all { it.isLetterOrDigit() })
        assertEquals("a1b2c3d4e5f6g7h8", CopyProtocol.commonFormFields()["androidId"])
        assertEquals("3af08590311032efe0660550a0563a53", CopyProtocol.commonFormFields()["tapString"])
        assertEquals("2025.05.22", CopyProtocol.commonFormFields()["buildTime"])
        assertEquals("0", CopyProtocol.commonFormFields()["isGoogle"])
        assertEquals("COPY/3.1.1", CopyProtocol.commonFormFields()["userAgent"])

        CopyProtocol.initDevice("a1b2c3d4e5f6g7h8", firstPseudo, null)
        assertEquals(firstPseudo, CopyProtocol.pseudoId)
        CopyProtocol.initDevice("different-android-id", null, null)
        assertNotEquals(firstPseudo, CopyProtocol.pseudoId)
    }

    @Test
    fun transportStackMatchesFlutterHttp11() {
        val jar = object : okhttp3.CookieJar {
            override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> = emptyList()
            override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) = Unit
        }
        val interceptor = okhttp3.Interceptor { chain -> chain.proceed(chain.request()) }
        val client = CopyApiClient.buildOkHttpClient(okhttp3.Dispatcher(), jar, interceptor)
        assertEquals(listOf(okhttp3.Protocol.HTTP_1_1), client.protocols)
        assertSame(jar, client.cookieJar)
        val spec = client.connectionSpecs.single()
        assertEquals(listOf(okhttp3.TlsVersion.TLS_1_3, okhttp3.TlsVersion.TLS_1_2), spec.tlsVersions)
        assertEquals(
            okhttp3.CipherSuite.TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256,
            spec.cipherSuites!!.first(),
        )
        assertEquals(6, spec.cipherSuites!!.size)
    }

    @Test
    fun cookieRoundTripPreservesSessionAttributes() {
        val url = "https://api.copy202602.com/api/v3/login".toHttpUrl()
        val setCookie = "sessionid=1qcym8yo4v1ez7wsxtpm6jbr66hg4skk; " +
            "expires=Thu, 07 Jan 2027 02:42:37 GMT; HttpOnly; Max-Age=864000; Path=/; SameSite=Lax"
        val parsed = okhttp3.Cookie.parse(url, setCookie)!!
        val restored = okhttp3.Cookie.parse(url, CopyCookieJar.serializeCookie(parsed))!!
        assertEquals(parsed.name, restored.name)
        assertEquals(parsed.value, restored.value)
        assertEquals(parsed.domain, restored.domain)
        assertEquals(parsed.path, restored.path)
        assertEquals(parsed.httpOnly, restored.httpOnly)
        assertTrue(restored.expiresAt > System.currentTimeMillis())
        assertTrue(restored.matches("https://api.copy202602.com/api/v3/member/info".toHttpUrl()))
    }

    @Test
    fun extractApiDomainsRecursively() {
        val json = Json.parseToJsonElement(
            """{"code":200,"results":{"api":["https://api.manga2026.xyz","https://api.copy202602.com","https://api.copy-manga.com",{"domain":"https://mapi.copy202602.com"}]}}""",
        )
        val domains = CopyNodeManager.extractApiDomains(
            (json as kotlinx.serialization.json.JsonObject)["results"],
        )
        assertTrue(domains.contains("api.copy202602.com"))
        assertTrue(domains.contains("mapi.copy202602.com"))
        assertFalse(domains.contains("api.manga2026.xyz"))
        assertFalse(domains.contains("api.copy-manga.com"))
    }

    @Test
    fun staticDomainsMatchOriginalGroundTruth() {
        // 真机 ground truth 中只有 api.copy202602.com；其他静态域名已失效并会触发 RST/超时
        assertEquals(listOf("api.copy202602.com"), CopyProtocol.STATIC_DOMAINS)
        assertTrue("api.manga2026.xyz" in CopyProtocol.RETIRED_DOMAINS)
        assertTrue("mapi.mangacopy.com" in CopyProtocol.RETIRED_DOMAINS)
        assertTrue("manga.aiacgn.com" in CopyProtocol.RETIRED_DOMAINS)
    }

    @Test
    fun todoFullMangaAndNovelEndpointSurface() {
        val paths = CopyService::class.java.declaredMethods
            .filter { it.isAnnotationPresent(GET::class.java) || it.isAnnotationPresent(POST::class.java) }
            .map { m: Method ->
                m.getAnnotation(GET::class.java)?.value ?: m.getAnnotation(POST::class.java)?.value.orEmpty()
            }
        assertTrue("endpoint count=${paths.size}", paths.size >= 80)
        val mustHave = listOf(
            "/api/v3/system/network2",
            "/api/v3/h5/homeIndex2",
            "/api/v3/recs",
            "/api/v3/ranks",
            "/api/v3/comics",
            "/api/v3/comic2/{pathWord}",
            "/api/v3/comic/{pathWord}/group/{groupPathWord}/chapters",
            "/api/v3/comic/{pathWord}/chapter2/{chapterUuid}",
            "/api/v3/comic/{pathWord}/chapter/{chapterUuid}",
            "/api/v3/comic/{pathWord}/chapter2download/{chapterUuid}",
            "/api/v3/search/comic",
            "/api/v3/search/cartoons",
            "/api/v3/books",
            "/api/v3/book/{pathWord}",
            "/api/v3/book/{pathWord}/volumes",
            "/api/v3/book/{pathWord}/volume/{volumeId}",
            "/api/v3/search/books",
            "/api/v3/login",
            "/api/v3/member/info",
            "/api/v3/member/collect/comics",
            "/api/v3/member/collect/comic",
            "/api/v3/member/collect/books",
            "/api/v3/member/collect/book",
            "/api/v3/update/newest",
        )
        mustHave.forEach { assertTrue("missing $it", paths.contains(it)) }
    }

    @Test
    fun parseMangaAndNovelResponses() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }
        val comic = json.decodeFromString<ApiEnvelope<ComicDetailDto>>(
            """{"code":200,"results":{"comic":{"uuid":"abc","path_word":"yijian","name":"一拳","cover":"https://img/a.jpg","author":[{"name":"ONE"}],"status":{"display":"连载中"},"popular":999},"groups":[{"path_word":"default","name":"默认","count":10}]}}""",
        )
        assertEquals(200, comic.code)
        assertEquals("yijian", comic.results!!.comic!!.path)
        assertEquals("ONE", comic.results.comic!!.authorText)
        assertEquals("连载中", comic.results.comic!!.statusText)
        assertEquals(1, comic.results.groupList.size)
        assertEquals("default", comic.results.groupList.first().path)

        val realGroups = json.decodeFromString<ApiEnvelope<ComicDetailDto>>(
            """{"code":200,"results":{"groups":{"default":{"path_word":"default","count":92,"name":"默認"},"tankobon":{"path_word":"tankobon","count":1,"name":"单行本"}}}}""",
        )
        assertEquals(2, realGroups.results!!.groupList.size)
        assertEquals("tankobon", realGroups.results.groupList[1].path)
        assertEquals(92, realGroups.results.groupList[0].count)

        val chapter = json.decodeFromString<ApiEnvelope<ChapterContentDto>>(
            """{"code":200,"results":{"chapter":{"uuid":"u1","name":"第1话","contents":["https://cdn/1.jpg",{"url":"https://cdn/2.jpg"}]}}}""",
        )
        val contents = chapter.results!!.chapter!!.contents.orEmpty().mapNotNull { it.asUrl() }
        assertEquals(listOf("https://cdn/1.jpg", "https://cdn/2.jpg"), contents)

        val volumes = json.decodeFromString<ApiEnvelope<VolumeListDto>>(
            """{"code":200,"results":{"total":1,"list":[{"id":"v1","name":"第一卷","book_path_word":"novel_a","txt_encoding":"utf-8"}]}}""",
        )
        assertEquals("v1", volumes.results!!.list!!.first().id)
    }

    @Test
    fun parseRealWorldNovelShapes() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }
        val books = json.decodeFromString<ApiEnvelope<SearchResultDto>>(
            """{"code":200,"results":{"total":4520,"list":[{"path_word":"dushixilie","name":"都市系列","cover":"https://s3/a.jpg","author":[{"name":"川上稔"}],"status":1,"popular":316}]}}""",
        )
        val row = books.results!!.list!!.first()
        assertEquals("都市系列", row.name)
        assertEquals("川上稔", row.authorText)

        val detail = json.decodeFromString<ApiEnvelope<BookDetailDto>>(
            """{"code":200,"results":{"book":{"uuid":"b1","path_word":"dushixilie","name":"都市系列","status":{"value":1,"display":"已完結"}}}}""",
        )
        assertEquals("已完結", detail.results!!.book!!.statusText)

        val volume = json.decodeFromString<ApiEnvelope<VolumeContentDto>>(
            """{"code":200,"results":{"volume":{"id":"15786","name":"第一卷","txt_addr":"https://s3/a.txt","txt_encoding":"GBK","prev":null,"next":"15795","contents":[{"name":"序章","content_type":1,"content":null,"start_lines":1,"end_lines":76}]}}}""",
        )
        val v = volume.results!!.volume!!
        assertEquals("15786", v.id)
        assertEquals("15795", v.next)
        assertEquals("GBK", v.txt_encoding)
        assertEquals(1, v.contents!!.first().start_lines)
        assertEquals(76, v.contents.first().end_lines)

        val sample = java.io.File("src/test/resources/volume_sample.json").readText()
        val real = json.decodeFromString<ApiEnvelope<VolumeContentDto>>(sample)
        assertEquals("https://s3.mangafunb.fun/book/dushixilie/17929281026818494.txt", real.results!!.volume!!.txt_addr)
        assertEquals("GBK", real.results.volume!!.txt_encoding)
        assertEquals(29, real.results.volume!!.contents!!.size)

        val comments = json.decodeFromString<ApiEnvelope<CommentListDto>>(
            """{"code":200,"results":{"total":1,"list":[{"id":1015,"create_at":"2026-11-22 20:44:36","user_name":"zrssss","comment":"看我刷到了什么","count":0}]}}""",
        )
        val c = comments.results!!.list!!.first()
        assertEquals("zrssss", c.displayAuthor)
        assertEquals("看我刷到了什么", c.displayContent)
        assertEquals("2026-11-22 20:44:36", c.displayTime)
    }
}
