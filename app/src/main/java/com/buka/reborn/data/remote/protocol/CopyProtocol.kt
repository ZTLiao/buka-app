package com.buka.reborn.data.remote.protocol

import android.os.Build
import com.buka.reborn.BuildConfig
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/**
 * CopyManga 3.1.1 (85) 协议基线，取自 copymanga_re 逆向证据：
 *  - assets/flutter_assets/.env : APP_BUILD_TIME / APP_KEY_VALUE / APP_KEY_VI
 *  - libapp.so 字符串池 : X-Auth-Signature / X-Auth-Timestamp / APP_BUILD_TIME / host_comic / host_novel
 *  - apktool-out/original/META-INF/COPY.RSA : 原版公开签名证书 DER MD5 = 3af08590311032efe0660550a0563a53
 * 签名：HMAC-SHA256(key=UTF8(tapString), message=UTF8(unixSeconds)) 小写 hex
 * umString：MD5(UTF8(tapString)) 小写 hex
 */
object CopyProtocol {

    const val VERSION = "3.1.1"
    const val VERSION_CODE = 85
    const val PLATFORM = "3"
    const val SOURCE = "copyApp"
    const val WEBP = "1"
    const val USER_AGENT = "COPY/3.1.1"
    const val REFERER = "com.copymanga.app-3.1.1"
    const val API_PREFIX = "/api/v3"

    /** 原版 APK 公共签名证书 DER 的 MD5；不是用户密钥 */
    const val TAP_STRING = BuildConfig.AUTH_CERT_MD5

    /** 国内内容 / 账号入口；真机 ground truth 中唯一被原版 App 访问的 API 域名 */
    const val MAINLAND_ENTRY = "api.copy202602.com"

    /** 已停用的历史域名，仅保留常量备查，不参与节点候选 */
    @Deprecated("服务端已停止服务，真机 ground truth 中从未出现")
    const val OVERSEAS_ENTRY = "api.manga2026.xyz"
    @Deprecated("服务端已停止服务")
    const val LEGACY_MAINLAND = "mapi.mangacopy.com"
    @Deprecated("服务端已停止服务")
    const val ALT_OVERSEAS = "manga.aiacgn.com"

    /** 与原版客户端一致：只有一个内置入口，其余节点只能来自 network2 动态发现 */
    val STATIC_DOMAINS = listOf(MAINLAND_ENTRY)

    val RETIRED_DOMAINS = setOf(
        "api.copy-manga.com", "mapi.copy-manga.com", "api.copy2000.online",
        "api.2024manga.com", "api.mangacopy.com",
        "api.manga2026.xyz", "mapi.mangacopy.com", "manga.aiacgn.com",
    )

    /** 启动时固定，进程内不随请求更新，格式 yyyy.MM.dd */
    val DT: String = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())

    /** 海外 1 / 国内 0 */
    @Volatile
    var region: Int = 0

    /** 真实系统 Android ID（Settings.Secure.ANDROID_ID），用于 POST 表单与设备画像同源 */
    @Volatile
    var androidId: String = "unknown"
        private set

    /** 16 位 base62 安装标识，持久化后不抖动 */
    @Volatile
    lateinit var pseudoId: String
        private set

    @Volatile
    var token: String = ""
        private set

    fun init(persistedPseudoId: String?, persistedToken: String?) {
        pseudoId = persistedPseudoId?.takeIf { it.length == 16 && it.all(BASE62::contains) }
            ?: generatePseudoId()
        token = persistedToken.orEmpty()
    }

    /** Android 入口：绑定真实 Android ID，首次安装的 pseudoID 由它派生，保证设备画像同源 */
    fun initDevice(realAndroidId: String, persistedPseudoId: String?, persistedToken: String?) {
        androidId = realAndroidId.ifBlank { "unknown" }
        pseudoId = persistedPseudoId?.takeIf { it.length == 16 && it.all(BASE62::contains) }
            ?: derivePseudoId(androidId)
        token = persistedToken.orEmpty()
    }

    fun setToken(newToken: String?) {
        token = newToken.orEmpty()
    }

    /**
     * 未登录时必须返回空串，拦截器会彻底移除 authorization 头。
     * 真实抓包对照证实：发送 "Token " 空占位会被服务端判定为破解客户端特征，
     * 导致 /api/v3/comic2 等详情接口返回 code=210 反破解提示。
     */
    val authorization: String get() = if (token.isBlank()) "" else "Token $token"

    val umString: String by lazy { md5(TAP_STRING) }

    val device: String get() = runCatching { Build.ID }.getOrDefault("unknown")
    val deviceInfo: String get() = runCatching { "${Build.MODEL}-${Build.DEVICE}" }.getOrDefault("unknown-unknown")

    fun timestampSeconds(): String = (System.currentTimeMillis() / 1000L).toString()

    fun authSignature(timestamp: String): String =
        hmacSha256Hex(TAP_STRING, timestamp)

    fun authHeaders(): Map<String, String> {
        val ts = timestampSeconds()
        return buildMap {
            put("Accept", "application/json")
            put("Accept-Language", "zh-CN")
            put("User-Agent", USER_AGENT)
            // Flutter dart:_http 对每个请求默认添加 accept-encoding: gzip（小写）
            put("accept-encoding", "gzip")
            put("platform", PLATFORM)
            put("source", SOURCE)
            put("version", VERSION)
            put("versionCode", VERSION_CODE.toString())
            // 未登录绝不发送空的 authorization 头（真机行为 + 反破解校验要求）
            if (authorization.isNotBlank()) put("authorization", authorization)
            put("webp", WEBP)
            put("region", region.toString())
            put("referer", REFERER)
            put("deviceInfo", deviceInfo)
            put("pseudoID", pseudoId)
            put("umString", umString)
            put("device", device)
            put("dt", DT)
            put("X-Auth-Timestamp", ts)
            put("X-Auth-Signature", authSignature(ts))
        }
    }

    /** POST 公共表单字段：附加在业务字段之后 */
    fun commonFormFields(): Map<String, String> = mapOf(
        "platform" to PLATFORM,
        "version" to VERSION,
        "versionCode" to VERSION_CODE.toString(),
        "source" to SOURCE,
        "webp" to WEBP,
        "region" to region.toString(),
        "userAgent" to USER_AGENT,
        "androidId" to androidId,
        "tapString" to TAP_STRING,
        "isGoogle" to "0",
        "buildTime" to "2025.05.22",
    )

    /** 登录密码编码：Base64("$password-$salt") */
    fun encodePassword(password: String, salt: Int): String {
        val bytes = "$password-$salt".toByteArray(Charsets.UTF_8)
        return java.util.Base64.getEncoder().encodeToString(bytes)
    }

    fun randomSalt(): Int = Random.nextInt(0, 10000)

    private fun generatePseudoId(): String =
        (0 until 16).map { BASE62[Random.nextInt(BASE62.length)] }.joinToString("")

    /** 由真实 Android ID 确定性派生 16 位 base62，避免设备画像与表单字段相互矛盾 */
    private fun derivePseudoId(seed: String): String {
        val digest = md5("buka:$seed")
        var value = digest.fold(0L) { acc, ch -> acc * 31 + ch.code }
        if (value < 0) value = -value
        return (0 until 16).map {
            val c = BASE62[(value % BASE62.length).toInt()]
            value = value / BASE62.length + 37
            c
        }.joinToString("")
    }

    private const val BASE62 =
        "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"

    fun md5(input: String): String =
        MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8)).toHex()

    fun hmacSha256Hex(key: String, message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8)).toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
