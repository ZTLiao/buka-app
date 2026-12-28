package com.buka.reborn.data.remote

import com.buka.reborn.data.local.SettingsStore
import com.buka.reborn.data.remote.dto.ApiEnvelope
import com.buka.reborn.data.remote.protocol.CopyAuthInterceptor
import com.buka.reborn.data.remote.protocol.CopyCookieJar
import com.buka.reborn.data.remote.protocol.CopyNodeManager
import com.buka.reborn.data.remote.protocol.CopyProtocol
import com.buka.reborn.data.remote.ssl.BukaSslSocketFactory
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import okhttp3.CipherSuite
import okhttp3.ConnectionSpec
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.TlsVersion
import retrofit2.Response
import retrofit2.Retrofit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** CopyManga API 业务错误 */
class CopyApiException(
    val apiCode: Int,
    message: String,
    val httpCode: Int = 200,
) : Exception("[$apiCode] $message")

/**
 * 请求网关：
 *  - 严格对齐原版头族（由 CopyAuthInterceptor 注入）
 *  - 全局最小请求间隔 + 单主机并发上限，避免触发上游频控
 *  - 遇到 210 反破解 / 403 / 429 立即进入冷却，不重试、不切节点放大处罚
 *  - 仅在明确网络错误或 HTTP 5xx 时切换匿名节点
 */
@Singleton
class CopyApiClient @Inject constructor(
    private val nodeManager: CopyNodeManager,
    private val authInterceptor: CopyAuthInterceptor,
    private val cookieJar: CopyCookieJar,
    private val settings: SettingsStore,
) {

    private val dispatcher = Dispatcher().apply {
        maxRequests = 8
        maxRequestsPerHost = 3
    }

    /**
     * 原版 Flutter dart:_http 仅实现 HTTP/1.1，不带 h2 ALPN；这里强制 HTTP/1.1，
     * 并通过 BukaSslSocketFactory 直接接入 libflutter.so 同版本 BoringSSL
     * (74646566e93de7551bfdfc5f49de7462f13d1d05)：18 个默认套件、10 个扩展、
     * 无 GREASE、无 ALPN，ClientHello 与原版同源。
     * CookieJar 用于回传服务端 login 下发的会话 Cookie。
     */
    private val okHttp: OkHttpClient = buildOkHttpClient(
        dispatcher,
        cookieJar,
        authInterceptor,
        BukaSslSocketFactory(),
        BukaSslSocketFactory.systemTrustManager(),
    )

    private val json: Json = CopyNodeManager.COPY_JSON
    private val services = ConcurrentHashMap<String, CopyService>()
    private val throttleMutex = Mutex()
    private var lastRequestAt = 0L
    @Volatile
    private var cooldownUntil = 0L

    fun serviceFor(host: String): CopyService = services.getOrPut(host) {
        Retrofit.Builder()
            .baseUrl("https://$host/")
            .client(okHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(CopyService::class.java)
    }

    suspend fun discoverNodes(): List<String> = nodeManager.discover()

    val currentHost: String get() = nodeManager.currentHost

    private suspend fun waitForSlot() {
        if (System.currentTimeMillis() < cooldownUntil) {
            val remain = cooldownUntil - System.currentTimeMillis()
            throw CopyApiException(210, "上游风控冷却中，请 ${(remain / 1000L) + 1} 秒后重试", 210)
        }
        throttleMutex.withLock {
            val wait = MIN_INTERVAL_MS - (System.currentTimeMillis() - lastRequestAt)
            if (wait > 0) delay(wait)
            lastRequestAt = System.currentTimeMillis()
        }
    }

    private fun enterCooldown(durationMs: Long) {
        cooldownUntil = maxOf(cooldownUntil, System.currentTimeMillis() + durationMs)
    }

    /** 执行带语义校验的 API 调用；账号请求只走当前账号节点一轮 */
    suspend fun <T> request(
        authenticated: Boolean = false,
        validate: (T) -> Boolean = { true },
        invoke: suspend (CopyService) -> Response<ApiEnvelope<T>>,
    ): T {
        waitForSlot()
        val candidates = nodeManager.candidatesFor(authenticated).take(if (authenticated) 1 else MAX_ANON_CANDIDATES)
        var lastError: Exception? = null
        for (host in candidates) {
            try {
                nodeManager.promote(host, authenticated)
                val response = invoke(serviceFor(host))
                if (response.code() == 401) {
                    // 失效凭据不得继续重放：清除本地 Token 与会话 Cookie，提示重新登录
                    CopyProtocol.setToken(null)
                    cookieJar.clear()
                    settings.saveToken("")
                    settings.saveUsername("")
                    throw CopyApiException(401, "登录已过期，请重新登录", 401)
                }
                if (response.code() == 403 || response.code() == 429) {
                    enterCooldown(RISK_COOLDOWN_MS)
                    throw CopyApiException(response.code(), "访问受限，请稍后重试", response.code())
                }
                if (!response.isSuccessful) {
                    lastError = CopyApiException(response.code(), "HTTP ${response.code()}", response.code())
                    nodeManager.demote(host)
                    if (response.code() in 500..599) continue
                    break
                }
                val envelope = response.body()
                    ?: throw IllegalStateException("empty response body")
                if (envelope.code != 200) {
                    // 210 为上游反破解/参数风控，禁止换节点重试，直接进入冷却
                    if (envelope.code == 210) enterCooldown(RISK_COOLDOWN_MS)
                    throw CopyApiException(envelope.code, envelope.message.orEmpty())
                }
                val results = envelope.results
                    ?: throw IllegalStateException("empty results")
                if (!validate(results)) {
                    throw IllegalStateException("semantic validation failed")
                }
                nodeManager.promote(host, authenticated)
                return results
            } catch (e: CopyApiException) {
                // 业务错误来自服务端权威响应，换节点重放只会制造额外连接与风控特征
                throw e
            } catch (e: Exception) {
                lastError = e
                nodeManager.demote(host)
            }
        }
        throw lastError ?: CopyApiException(-1, "无可用 API 节点")
    }

    /** 构造 POST 表单：业务字段在前，公共参数在后，URL-encoded */
    fun form(vararg fields: Pair<String, String>): RequestBody {
        val builder = FormBody.Builder()
        fields.forEach { (k, v) -> builder.add(k, v) }
        CopyProtocol.commonFormFields().forEach { (k, v) -> builder.add(k, v) }
        return builder.build()
    }

    /** 读取 CDN 图片 / TXT 字节：绝不携带会员 Authorization，仅受单主机并发限制 */
    suspend fun fetchBytes(url: String): ByteArray {
        val request = Request.Builder()
            .url(url)
            .header(CopyAuthInterceptor.HEADER_CDN, "1")
            .get()
            .build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                if (response.code == 429 || response.code == 403) enterCooldown(RISK_COOLDOWN_MS)
                throw CopyApiException(response.code, "CDN HTTP ${response.code}", response.code)
            }
            return response.body?.bytes() ?: throw IllegalStateException("empty CDN body")
        }
    }

    /** 退出登录时清除会话 Cookie 与 Token */
    fun clearSession() {
        CopyProtocol.setToken(null)
        cookieJar.clear()
    }

    companion object {
        /** 供单元测试直接验证传输层指纹对齐，避免依赖 Android Context */
        fun buildOkHttpClient(
            dispatcher: Dispatcher,
            cookieJar: okhttp3.CookieJar,
            authInterceptor: okhttp3.Interceptor,
            sslSocketFactory: javax.net.ssl.SSLSocketFactory? = null,
            trustManager: javax.net.ssl.X509TrustManager? = null,
        ): OkHttpClient = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectionSpecs(
                listOf(
                    ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                        .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
                        .cipherSuites(
                            CipherSuite.TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256,
                            CipherSuite.TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256,
                            CipherSuite.TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256,
                            CipherSuite.TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256,
                            CipherSuite.TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384,
                            CipherSuite.TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384,
                        )
                        .build(),
                ),
            )
            .apply {
                if (sslSocketFactory != null && trustManager != null) {
                    sslSocketFactory(sslSocketFactory, trustManager)
                }
            }
            .cookieJar(cookieJar)
            .addInterceptor(authInterceptor)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            // 连接被服务端空闲断开 / 复用到失效连接时自动换新连接重试，避免偶发 "BoringSSL read failed"
            .retryOnConnectionFailure(true)
            .build()

        private const val MIN_INTERVAL_MS = 350L
        private const val RISK_COOLDOWN_MS = 5 * 60_000L
        private const val MAX_ANON_CANDIDATES = 2
    }
}
