package com.buka.reborn.data.remote.bili

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/** 复用同一 jar 持有 cf_clearance / jieqiUserView 等会话 Cookie */
class BiliCookieJar : CookieJar {
    private val store = mutableMapOf<String, MutableList<Cookie>>()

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

    fun clear() {
        synchronized(store) { store.clear() }
    }
}
