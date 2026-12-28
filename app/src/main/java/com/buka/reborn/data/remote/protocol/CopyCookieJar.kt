package com.buka.reborn.data.remote.protocol

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 持久化 CookieJar，对齐 Flutter dart:_http 的真实会话行为。
 *
 * 原版 /api/v3/login 会下发 11 个 set-cookie（name / token / user_id / avatar /
 * comic_vip / cartoon_vip / csrftoken / sessionid 等），服务端 vary 头包含 Cookie，
 * 若客户端不回传 Cookie，登录态画像与真机明显不一致。
 *
 * 存储采用「响应 URL + Set-Cookie 原文」，退出登录时整体清除。
 */
@Singleton
class CopyCookieJar @Inject constructor(
    @ApplicationContext context: Context,
) : CookieJar {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val entries = LinkedHashMap<String, String>()

    init {
        load()
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        return entries.values.mapNotNull { raw ->
            val sep = raw.indexOf('\n')
            if (sep <= 0) return@mapNotNull null
            val origin = runCatching { raw.substring(0, sep).toHttpUrl() }.getOrNull()
                ?: return@mapNotNull null
            Cookie.parse(origin, raw.substring(sep + 1))
        }.filter { it.expiresAt > now && it.matches(url) }
            .sortedBy { it.path.length }
    }

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { cookie ->
            val key = "${cookie.domain}|${cookie.path}|${cookie.name}"
            entries[key] = url.toString() + "\n" + serializeCookie(cookie)
        }
        persist()
    }

    @Synchronized
    fun clear() {
        entries.clear()
        persist()
    }

    @Synchronized
    fun snapshot(): List<String> = entries.values.toList()

    private fun load() {
        val saved = prefs.getString(KEY_COOKIES, null).orEmpty()
        if (saved.isBlank()) return
        saved.split(ENTRY_SEPARATOR).forEach { raw ->
            val sep = raw.indexOf('\n')
            if (sep <= 0) return@forEach
            val origin = runCatching { raw.substring(0, sep).toHttpUrl() }.getOrNull()
                ?: return@forEach
            val cookie = Cookie.parse(origin, raw.substring(sep + 1)) ?: return@forEach
            val key = "${cookie.domain}|${cookie.path}|${cookie.name}"
            entries[key] = raw
        }
    }

    private fun persist() {
        prefs.edit().putString(KEY_COOKIES, entries.values.joinToString(ENTRY_SEPARATOR)).apply()
    }

    companion object {
        /** 将 OkHttp Cookie 还原为标准 Set-Cookie 文本，供持久化与单元测试 roundtrip */
        fun serializeCookie(cookie: Cookie): String = buildString {
            append(cookie.name).append('=').append(cookie.value)
            if (cookie.expiresAt != Long.MAX_VALUE) {
                append("; Expires=").append(HTTP_DATE.format(Date(cookie.expiresAt)))
                val maxAge = (cookie.expiresAt - System.currentTimeMillis()) / 1000L
                if (maxAge > 0) append("; Max-Age=").append(maxAge)
            }
            if (!cookie.hostOnly) append("; Domain=").append(cookie.domain)
            append("; Path=").append(cookie.path)
            if (cookie.secure) append("; Secure")
            if (cookie.httpOnly) append("; HttpOnly")
        }

        private const val PREFS_NAME = "buka_cookie_store"
        private const val KEY_COOKIES = "entries"
        private const val ENTRY_SEPARATOR = "\u001e"

        private val HTTP_DATE = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
        }
    }
}
