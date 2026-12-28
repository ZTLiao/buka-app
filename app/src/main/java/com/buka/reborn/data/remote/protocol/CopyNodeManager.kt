package com.buka.reborn.data.remote.protocol

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonArray
import com.buka.reborn.data.remote.ssl.BukaSslSocketFactory
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 动态节点发现与故障切换：
 *  - /api/v3/system/network2 递归提取 api 域名
 *  - 按完整语义响应时间排序，超时 5 秒
 *  - 区分内容节点与国内账号节点，同步维护 region
 */
@Singleton
class CopyNodeManager @Inject constructor(
    private val cookieJar: CopyCookieJar,
) {

    private val probeClient = BukaSslSocketFactory.newOkHttpClientBuilder()
        .cookieJar(cookieJar)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    private val dynamicNodes = AtomicReference<List<String>>(emptyList())
    private val authNodes = AtomicReference<List<String>>(emptyList())
    private val preferredNode = AtomicReference<String>(CopyProtocol.MAINLAND_ENTRY)
    private val preferredAuthNode = AtomicReference<String>(CopyProtocol.MAINLAND_ENTRY)
    @Volatile
    private var lastDiscoverAt = 0L

    val currentHost: String get() = preferredNode.get()
    val currentAuthHost: String get() = preferredAuthNode.get()

    fun candidatesFor(authenticated: Boolean): List<String> {
        val primary = if (authenticated) preferredAuthNode.get() else preferredNode.get()
        val discovered = if (authenticated) authNodes.get() else dynamicNodes.get()
        return (listOf(primary) + discovered + CopyProtocol.STATIC_DOMAINS)
            .distinct()
            .filter { it !in CopyProtocol.RETIRED_DOMAINS }
    }

    fun promote(host: String, authenticated: Boolean) {
        if (authenticated) preferredAuthNode.set(host) else preferredNode.set(host)
        CopyProtocol.region = if (isMainland(host)) 0 else 1
    }

    fun demote(host: String) {
        dynamicNodes.set(dynamicNodes.get().filterNot { it == host })
    }

    fun isMainland(host: String): Boolean =
        host.contains("copy202602") || host.contains("mangacopy") || host.contains("copy-manga")

    /**
     * 单次串行探测当前国内入口的 network2，不做并发扫节点，避免触发上游频控。
     * 10 分钟内只发现一次；失败时保持默认可用节点，不抖动线路。
     */
    suspend fun discover(): List<String> {
        val now = System.currentTimeMillis()
        if (now - lastDiscoverAt < DISCOVER_COOLDOWN_MS) return dynamicNodes.get()
        lastDiscoverAt = now
        val entry = CopyProtocol.MAINLAND_ENTRY
        val urls = runCatching { probeNetwork2(entry) }.getOrDefault(emptyList())
            .filter { it !in CopyProtocol.RETIRED_DOMAINS }
        if (urls.isEmpty()) return emptyList()
        dynamicNodes.set(urls)
        authNodes.set(urls.filter(::isMainland).ifEmpty { listOf(entry) })
        preferredNode.set(entry)
        preferredAuthNode.set(entry)
        CopyProtocol.region = 0
        return urls
    }

    private suspend fun probeNetwork2(entry: String): List<String> {
        val url = "https://$entry/api/v3/system/network2?platform=3"
        val headers = CopyProtocol.authHeaders()
        val request = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> if (v.isNotEmpty()) header(k, v) }
        }.get().build()
        probeClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val json = runCatching { COPY_JSON.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
            val obj = json as? JsonObject ?: return emptyList()
            if ((obj["code"] as? JsonPrimitive)?.content?.toIntOrNull() != 200) return emptyList()
            return extractApiDomains(obj["results"])
        }
    }

    companion object {
        private const val DISCOVER_COOLDOWN_MS = 10 * 60 * 1000L

        val COPY_JSON = kotlinx.serialization.json.Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }

        /** 递归提取 network2 返回的 api 字段，兼容 Map / List / String / 嵌套结构 */
        fun extractApiDomains(element: JsonElement?): List<String> {
            val out = linkedSetOf<String>()
            fun walk(node: JsonElement?) {
                when (node) {
                    is JsonPrimitive -> {
                        val s = node.content
                        val host = if (s.startsWith("http://") || s.startsWith("https://")) {
                            runCatching { java.net.URI(s).host }.getOrNull()
                        } else s.trim()
                        if (!host.isNullOrBlank() &&
                            host !in CopyProtocol.RETIRED_DOMAINS &&
                            (host.startsWith("api.") || host.startsWith("mapi."))
                        ) out.add(host)
                    }
                    is JsonArray -> node.forEach(::walk)
                    is JsonObject -> {
                        node["api"]?.let(::walk)
                        node["domain"]?.let(::walk)
                        if (node.containsKey("url")) node["url"]?.let(::walk)
                        if (out.isEmpty()) node.values.forEach(::walk)
                    }
                    else -> Unit
                }
            }
            walk(element)
            return out.toList()
        }
    }
}
