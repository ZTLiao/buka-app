package com.buka.reborn.data.remote.bili

import android.util.Log
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 哔哩轻小说（www.bilinovel.net）免登录资源网关。
 *
 * 复刻逆向项目（bili-lightnovel-re / docs/03-免登录资源接口.md）实测指纹：
 *  - UA 必须是字面量 "Chrome (Android)"（WebView 原样下发）
 *  - 必须显式携带 Accept 头：OkHttp 默认不发送 Accept，源站据此将章节正文截断到约 500 字
 *    并追加「（內容加載失敗！請刷新或更換瀏覽器）」，且不带广告块；补齐 Accept 后恢复完整正文
 *  - night Cookie 由 darkmode.js 写入，缺失时同样会触发正文截断
 *  - 全局单线程顺序、最小请求间隔 ≥ 1s，避免触发 Cloudflare challenge / 搜索验证码
 *  - 首次先 GET 任一 200 页面拿 cf_clearance Cookie，AJAX 复用同一 CookieJar
 *  - 正文图床 telegra.ph 带 Referer
 */
@Singleton
class BiliNovelClient @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true }

    private val cookieJar = BiliCookieJar()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val throttle = Mutex()
    private var lastRequestAt = 0L

    /** 单主机顺序限速：Cloudflare 高频会从 200 变 403 / challenge */
    private suspend fun acquire() {
        throttle.withLock {
            val wait = MIN_INTERVAL_MS - (System.currentTimeMillis() - lastRequestAt)
            if (wait > 0) Thread.sleep(wait)
            lastRequestAt = System.currentTimeMillis()
        }
    }

    private fun buildRequest(url: String, referer: String? = null): Request =
        Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .apply { referer?.let { header("Referer", it) } }
            .get()
            .build()

    /**
     * 拉取 HTML 文本（已按 UTF-8 解码）。
     * 站点偶发把章节正文截断到约 500 字并追加「內容加載失敗！請刷新或更換瀏覽器」，
     * 这里轮换 night Cookie 后按浏览器「刷新」语义重试，尽量拿到完整正文。
     */
    suspend fun fetchHtml(path: String, referer: String? = null): String {
        var last = ""
        repeat(MAX_TRUNCATED_RETRIES) { attempt ->
            acquire()
            val url = BASE + path
            client.newCall(buildRequest(url, referer)).execute().use { resp ->
                if (!resp.isSuccessful) throw BiliException(resp.code, "HTTP ${resp.code}")
                val body = resp.body?.bytes() ?: throw BiliException(-1, "empty body")
                last = String(body, Charsets.UTF_8)
                Log.d(
                    TAG,
                    "fetchHtml attempt=$attempt url=$url bytes=${body.size} " +
                        "truncated=${isTruncated(last)} night=${cookieJar.nightValue()}",
                )
            }
            if (!isTruncated(last)) return last
            if (attempt < MAX_TRUNCATED_RETRIES - 1) cookieJar.rotateNightCookie()
        }
        return last
    }

    private fun isTruncated(html: String): Boolean =
        html.contains("內容加載失敗") || html.contains("内容加载失败")

    /** 拉取任意字节（封面 / 正文图床），供 Coil 之外直接读写 */
    suspend fun fetchBytes(url: String, referer: String? = null): ByteArray {
        acquire()
        client.newCall(
            Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .apply { referer?.let { header("Referer", it) } }
                .get()
                .build(),
        ).execute().use { resp ->
            if (!resp.isSuccessful) throw BiliException(resp.code, "HTTP ${resp.code}")
            return resp.body?.bytes() ?: throw BiliException(-1, "empty body")
        }
    }

    private fun searchPath(query: String, page: Int): String =
        "/search.html?searchkey=${java.net.URLEncoder.encode(query, "UTF-8")}&page=$page"

    /**
     * 轻小说搜索：命中站点图片验证码页时原样返回验证页 HTML，由上层解析 challenge 后走验证流程。
     */
    suspend fun search(query: String, page: Int): String =
        fetchHtml(searchPath(query, page), referer = "$BASE/")

    /** 下载搜索验证码图片（/checkcode.php?scope=search&module=article&id={challenge}） */
    suspend fun fetchSearchCaptchaImage(challenge: String): ByteArray =
        fetchBytes("$BASE/checkcode.php?scope=search&module=article&id=$challenge", referer = "$BASE/search.html")

    /**
     * 提交搜索验证码：通过后站点写入免验证 Cookie（30 分钟）并直接返回搜索结果页；
     * 验证码错误时返回带新 challenge 的验证页。
     */
    suspend fun submitSearchCaptcha(query: String, page: Int, challenge: String, code: String): String {
        acquire()
        val path = searchPath(query, page)
        val form = FormBody.Builder()
            .add("searchkey", query)
            .add("searchtype", "all")
            .add("page", page.toString())
            .add("search_challenge", challenge)
            .add("search_code", code)
            .build()
        val req = Request.Builder()
            .url(BASE + path)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .header("Referer", BASE + path)
            .post(form)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw BiliException(resp.code, "HTTP ${resp.code}")
            val body = resp.body?.bytes() ?: throw BiliException(-1, "empty body")
            return String(body, Charsets.UTF_8)
        }
    }

    /** 章评列表 AJAX（form POST，需 X-Requested-With + Referer） */
    suspend fun fetchComments(cid: String, aid: String, pageSize: Int, page: Int): List<BiliComment> {
        acquire()
        val form = FormBody.Builder()
            .add("cmtid", cid)
            .add("catid", aid)
            .add("pageSize", pageSize.toString())
            .add("page", page.toString())
            .add("query", "hot")
            .add("targetId", "0")
            .build()
        val req = Request.Builder()
            .url("$BASE/comment/php/api.php?action=get_list")
            .header("User-Agent", USER_AGENT)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", "$BASE/novel/$aid/$cid.html")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(form)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw BiliException(resp.code, "HTTP ${resp.code}")
            val raw = resp.body?.string().orEmpty()
            return parseComments(raw)
        }
    }

    private fun parseComments(raw: String): List<BiliComment> = runCatching {
        val root = json.parseToJsonElement(raw).jsonObject
        val data = root["data"]?.jsonArray ?: return@runCatching emptyList()
        data.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            BiliComment(
                author = (obj["plusername"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                content = stripHtml((obj["saytext"] as? JsonPrimitive)?.contentOrNull.orEmpty()),
                time = (obj["formattime"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                likes = (obj["zcnum"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0,
            )
        }
    }.getOrDefault(emptyList())

    /** 去掉 <p> 正文里残留的 HTML 标签 / 实体，只留纯文本 */
    private fun stripHtml(raw: String): String {
        if (raw.isBlank()) return raw
        return raw
            .replace(Regex("<br\\s*/?>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .trim()
    }

    companion object {
        const val BASE = "https://www.bilinovel.net"
        const val USER_AGENT = "Chrome (Android)"
        private const val TAG = "BiliNovel"
        private const val MIN_INTERVAL_MS = 1000L
        private const val MAX_TRUNCATED_RETRIES = 3
    }
}

class BiliException(val code: Int, message: String) : Exception(message)
