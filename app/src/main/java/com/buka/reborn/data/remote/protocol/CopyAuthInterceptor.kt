package com.buka.reborn.data.remote.protocol

import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 统一协议拦截器（严格对齐CopyManga 3.1.1 原版 Flutter dart:_http 头族）：
 *  - Flutter dart:_http 仅支持 HTTP/1.1，默认头顺序为 host / accept-encoding / user-agent
 *  - 未登录时不发送 authorization 头，已登录时发送 "Token <token>"
 *  - 普通 API 注入原版公共头 + HMAC-SHA256 签名，绝不附加自造调试头
 *  - CDN 图片/TXT 请求只带 COPY User-Agent 与 referer，绝不带会员 Authorization / Cookie
 *  - 显式发送小写 accept-encoding: gzip 时，自行解压 gzip 响应体
 */
@Singleton
class CopyAuthInterceptor @Inject constructor() : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val isCdn = original.header(HEADER_CDN) == "1"
        val url = original.url

        if (isCdn) {
            val req = original.newBuilder()
                .removeHeader(HEADER_CDN)
                .header("User-Agent", CopyProtocol.USER_AGENT)
                .header("referer", CopyProtocol.REFERER)
                .build()
            return chain.proceed(req)
        }

        val auth = CopyProtocol.authHeaders()
        val hostHeader = buildString {
            append(url.host)
            if (url.port != 80 && url.port != 443) append(':').append(url.port)
        }
        val builder = original.newBuilder()
            .removeHeader(HEADER_CDN)
            .removeHeader("authorization")
            .header("Host", hostHeader)
            .header("accept-encoding", "gzip")
            .header("User-Agent", CopyProtocol.USER_AGENT)

        auth.forEach { (k, v) ->
            if (k.equals("Host", true) || k.equals("accept-encoding", true) || k.equals("User-Agent", true)) {
                return@forEach
            }
            if (v.isNotEmpty()) builder.header(k, v) else builder.removeHeader(k)
        }

        val newUrl = url.newBuilder()
            .setQueryParameter("platform", CopyProtocol.PLATFORM)
            .apply {
                if (url.queryParameter("in_mainland") != null) {
                    setQueryParameter("in_mainland", (CopyProtocol.region == 0).toString())
                }
            }
            .build()

        return inflateIfGzip(chain.proceed(builder.url(newUrl).build()))
    }

    /**
     * 因显式发送 Flutter 原式小写 accept-encoding: gzip，OkHttp 的 transparentGzip 关闭，
     * 需由本拦截器解压 gzip 响应，否则 Retrofit 会把压缩字节当 JSON 解析。
     */
    private fun inflateIfGzip(response: Response): Response {
        if (!"gzip".equals(response.header("Content-Encoding"), ignoreCase = true)) return response
        val body = response.body ?: return response
        val raw = runCatching { body.bytes() }.getOrNull() ?: return response
        val inflated = runCatching {
            GZIPInputStream(raw.inputStream()).use { it.readBytes() }
        }.getOrNull() ?: return response
        return response.newBuilder()
            .removeHeader("Content-Encoding")
            .removeHeader("Content-Length")
            .body(inflated.toResponseBody(body.contentType()))
            .build()
    }

    companion object {
        const val HEADER_CDN = "X-Buka-Cdn"
    }
}
