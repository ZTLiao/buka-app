package com.buka.reborn.data.remote.bili

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * 复用同一 jar 持有 cf_clearance / jieqiUserView 等会话 Cookie。
 *
 * 站点 `/scripts/darkmode.js` 在首次加载时会写入 `night=0|1`；源站据此区分
 * 「已初始化会话」与裸爬虫请求，缺少该 Cookie 时每章正文会被截断到约 500 字
 * 并追加「（內容加載失敗！請刷新或更換瀏覽器）」。这里预先补齐该 Cookie，
 * 与真实浏览器刷新后拿到的完整正文保持一致。
 */
class BiliCookieJar : CookieJar {
    private val store = mutableMapOf<String, MutableList<Cookie>>()

    init {
        seedNightCookie()
    }

    private fun seedNightCookie() {
        val url = "${BiliNovelClient.BASE}/".toHttpUrl()
        val cookie = Cookie.parse(url, "night=0; Path=/; Max-Age=31536000") ?: return
        synchronized(store) {
            val list = store.getOrPut(url.host) { mutableListOf() }
            list.removeAll { it.name == "night" }
            list.add(cookie)
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(store) {
            val list = store.getOrPut(url.host) { mutableListOf() }
            cookies.forEach { c ->
                list.removeAll { it.name == c.name }
                if (c.expiresAt >= System.currentTimeMillis()) list.add(c)
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        synchronized(store) {
            return store[url.host].orEmpty().filter { it.expiresAt >= System.currentTimeMillis() }
        }
    }

    /** 正文命中截断时轮换 night 值，模拟浏览器「刷新或更換瀏覽器」 */
    fun rotateNightCookie() {
        val url = "${BiliNovelClient.BASE}/".toHttpUrl()
        val current = synchronized(store) {
            store[url.host].orEmpty().firstOrNull { it.name == "night" }?.value
        }
        val next = if (current == "1") "0" else "1"
        val cookie = Cookie.parse(url, "night=$next; Path=/; Max-Age=31536000") ?: return
        synchronized(store) {
            val list = store.getOrPut(url.host) { mutableListOf() }
            list.removeAll { it.name == "night" }
            list.add(cookie)
        }
    }

    fun nightValue(): String =
        synchronized(store) {
            store[BiliNovelClient.BASE.toHttpUrl().host].orEmpty().firstOrNull { it.name == "night" }?.value ?: "none"
        }

    fun clear() {
        synchronized(store) { store.clear() }
        seedNightCookie()
    }
}
