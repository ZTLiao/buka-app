package com.buka.reborn.data.remote.ssl

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSessionContext
import javax.net.ssl.SSLSocket

/**
 * SSLSocket backed by the same BoringSSL build and SSL_CTX configuration as the
 * original Flutter app. OkHttp keeps its connection pool, interceptors, cookie
 * jar and X509ExtendedTrustManager; only the TLS transport is replaced.
 *
 * Intentionally does NOT implement setAlpnProtocols(): the original dart:_http
 * ClientHello carries no ALPN extension, so OkHttp's reflective ALPN hook is a
 * no-op and HTTP/1.1 is retained.
 */
class BukaSslSocket internal constructor(
    private val peerHost: String,
    private val peerPort: Int,
    @Volatile private var handle: Long,
    private val rawSocket: java.net.Socket? = null,
) : SSLSocket() {

    constructor(host: String, port: Int, connectTimeoutMs: Int) : this(
        host,
        port,
        BukaTlsNative.nativeConnect(BukaTlsNative.context, host, port, connectTimeoutMs),
    )

    private val session = BukaTlsSession()

    init {
        android.util.Log.d(
            "BukaTls",
            "connected $peerHost:$peerPort cipher=${runCatching { session.cipherSuite }.getOrElse { "err:$it" }} " +
                "certs=${runCatching { session.peerCertificates.size }.getOrElse { "err:$it" }} " +
                "version=${BukaTlsNative.nativeVersion()}",
        )
    }
    private val inputStream = object : InputStream() {
        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else (one[0].toInt() and 0xff)
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            checkOpen()
            val h = handle
            if (closed || h == 0L) throw IOException("BoringSSL socket is closed")
            // 句柄在 native 侧有引用计数：即使另一个线程同时 close() 也不会 UAF
            return when (val n = BukaTlsNative.nativeRead(h, b, off, len)) {
                -1 -> -1
                -2 -> throw IOException("BoringSSL read failed")
                else -> n
            }
        }
    }
    private val outputStream = object : OutputStream() {
        override fun write(b: Int) {
            write(byteArrayOf(b.toByte()), 0, 1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len == 0) return
            checkOpen()
            val h = handle
            if (closed || h == 0L) throw IOException("BoringSSL socket is closed")
            val n = BukaTlsNative.nativeWrite(h, b, off, len)
            if (n < 0) throw IOException("BoringSSL write failed ($n)")
        }

        override fun flush() {}
    }
    private val attributes = HashMap<String, Any>()
    private var soTimeout = 0

    @Volatile
    private var closed = false

    private fun checkOpen() {
        if (closed || handle == 0L) throw IOException("BoringSSL socket is closed")
    }

    override fun startHandshake() {
        checkOpen() // Handshake completed during construction, matching SSL_connect.
    }

    override fun getSession(): SSLSession = session

    override fun getHandshakeSession(): SSLSession = session

    // Ignore OkHttp's ConnectionSpec cipher/protocol overrides so the ClientHello
    // keeps the exact 18-suite BoringSSL default preference list and TLS 1.3/1.2.
    override fun setEnabledCipherSuites(suites: Array<String>) {}
    override fun setEnabledProtocols(protocols: Array<String>) {}

    override fun getSupportedCipherSuites(): Array<String> = DEFAULT_CIPHERS.clone()
    override fun getEnabledCipherSuites(): Array<String> = DEFAULT_CIPHERS.clone()
    override fun getSupportedProtocols(): Array<String> = arrayOf("TLSv1.3", "TLSv1.2")
    override fun getEnabledProtocols(): Array<String> = arrayOf("TLSv1.3", "TLSv1.2")

    override fun getApplicationProtocol(): String = ""

    override fun getInputStream(): InputStream = inputStream
    override fun getOutputStream(): OutputStream = outputStream

    override fun getSoTimeout(): Int = soTimeout
    override fun setSoTimeout(timeout: Int) {
        soTimeout = timeout
        val h = handle
        if (!closed && h != 0L) BukaTlsNative.nativeSetTimeout(h, timeout)
    }

    override fun setTcpNoDelay(on: Boolean) {}

    override fun addHandshakeCompletedListener(listener: javax.net.ssl.HandshakeCompletedListener) {
        listener.handshakeCompleted(javax.net.ssl.HandshakeCompletedEvent(this, session))
    }
    override fun removeHandshakeCompletedListener(listener: javax.net.ssl.HandshakeCompletedListener) {}
    override fun setUseClientMode(mode: Boolean) {
        require(mode) { "BoringSSL socket only supports client mode" }
    }
    override fun getUseClientMode(): Boolean = true
    override fun setNeedClientAuth(need: Boolean) {}
    override fun getNeedClientAuth(): Boolean = false
    override fun setWantClientAuth(want: Boolean) {}
    override fun getWantClientAuth(): Boolean = false
    override fun setEnableSessionCreation(flag: Boolean) {}
    override fun getEnableSessionCreation(): Boolean = true

    override fun isConnected(): Boolean = !closed
    override fun isClosed(): Boolean = closed
    override fun isBound(): Boolean = !closed
    override fun getLocalAddress(): InetAddress = InetAddress.getByName("127.0.0.1")
    override fun getLocalPort(): Int = 0
    override fun getInetAddress(): InetAddress = InetAddress.getByName(peerHost)
    override fun getPort(): Int = peerPort
    override fun getLocalSocketAddress(): java.net.SocketAddress? = null
    override fun getRemoteSocketAddress(): java.net.SocketAddress? = null

    override fun close() {
        if (closed) return
        closed = true
        val h = handle
        handle = 0L
        if (h != 0L) BukaTlsNative.nativeClose(h)
        // OkHttp's RealConnection.isHealthy() checks rawSocket.isClosed(); keep the
        // original socket open for the TLS connection lifetime and close it here.
        try {
            rawSocket?.close()
        } catch (_: IOException) {
        }
    }

    private inner class BukaTlsSession : SSLSession {
        private val certificates: Array<Certificate>? by lazy {
            val derList = BukaTlsNative.nativePeerCertificates(handle) ?: return@lazy null
            val factory = CertificateFactory.getInstance("X.509")
            derList.map { factory.generateCertificate(ByteArrayInputStream(it)) }.toTypedArray()
        }

        override fun getPeerHost(): String = peerHost
        override fun getPeerPort(): Int = peerPort
        override fun getSessionContext(): SSLSessionContext? = null
        override fun getCreationTime(): Long = 0L
        override fun getLastAccessedTime(): Long = 0L
        override fun getId(): ByteArray = ByteArray(0)
        override fun getPeerCertificates(): Array<Certificate> =
            certificates ?: throw javax.net.ssl.SSLPeerUnverifiedException("no peer certificates")
        @Suppress("DEPRECATION")
        override fun getPeerCertificateChain(): Array<javax.security.cert.X509Certificate> = emptyArray()
        override fun getLocalCertificates(): Array<Certificate>? = null
        override fun getPeerPrincipal(): java.security.Principal =
            (getPeerCertificates().firstOrNull() as? X509Certificate)?.subjectX500Principal
                ?: throw javax.net.ssl.SSLPeerUnverifiedException("no peer principal")
        override fun getLocalPrincipal(): java.security.Principal? = null
        override fun getPacketBufferSize(): Int = 16709
        override fun getApplicationBufferSize(): Int = 16384
        override fun getCipherSuite(): String = BukaTlsNative.nativeCipherName(handle) ?: "TLS_AES_128_GCM_SHA256"
        override fun getProtocol(): String = "TLSv1.3"
        override fun isValid(): Boolean = !closed
        override fun invalidate() {}
        override fun getValue(name: String): Any? = attributes[name]
        override fun putValue(name: String, value: Any?) {
            if (value == null) attributes.remove(name) else attributes[name] = value
        }
        override fun removeValue(name: String) { attributes.remove(name) }
        override fun getValueNames(): Array<String> = attributes.keys.toTypedArray()
    }

    companion object {
        // BoringSSL 74646566 default client cipher preference order (18 suites).
        private val DEFAULT_CIPHERS = arrayOf(
            "TLS_CHACHA20_POLY1305_SHA256",
            "TLS_AES_128_GCM_SHA256",
            "TLS_AES_256_GCM_SHA384",
            "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA",
            "TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA",
            "TLS_ECDHE_ECDSA_WITH_AES_256_CBC_SHA",
            "TLS_ECDHE_RSA_WITH_AES_256_CBC_SHA",
            "TLS_RSA_WITH_AES_128_GCM_SHA256",
            "TLS_RSA_WITH_AES_256_GCM_SHA384",
            "TLS_RSA_WITH_AES_128_CBC_SHA",
            "TLS_RSA_WITH_AES_256_CBC_SHA",
            "TLS_RSA_WITH_3DES_EDE_CBC_SHA",
        )
    }
}
