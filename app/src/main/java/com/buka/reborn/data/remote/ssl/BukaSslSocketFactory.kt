package com.buka.reborn.data.remote.ssl

import okhttp3.CipherSuite
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.TlsVersion
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/** Feeds OkHttp sockets created by the restored BoringSSL network stack. */
class BukaSslSocketFactory : SSLSocketFactory() {

    override fun createSocket(socket: Socket?, host: String, port: Int, autoClose: Boolean): Socket {
        if (socket == null) return BukaSslSocket(host, port, DEFAULT_CONNECT_TIMEOUT_MS)
        // Reuse OkHttp's already-connected TCP socket via dup() so the App opens
        // exactly one TCP connection per request, matching the original Flutter stack.
        val pfd = android.os.ParcelFileDescriptor.fromSocket(socket)
        val handle = try {
            BukaTlsNative.nativeConnectFd(BukaTlsNative.context, pfd.fd, host)
        } finally {
            pfd.close()
        }
        // Keep `socket` alive: OkHttp's RealConnection holds it as rawSocket and
        // rejects the connection in isHealthy() if rawSocket.isClosed() is true.
        return BukaSslSocket(host, port, handle, socket)
    }

    override fun createSocket(host: String, port: Int): Socket =
        BukaSslSocket(host, port, DEFAULT_CONNECT_TIMEOUT_MS)

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        BukaSslSocket(host, port, DEFAULT_CONNECT_TIMEOUT_MS)

    override fun createSocket(host: InetAddress, port: Int): Socket =
        BukaSslSocket(host.hostAddress ?: host.hostName, port, DEFAULT_CONNECT_TIMEOUT_MS)

    override fun createSocket(
        host: InetAddress,
        port: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): Socket = BukaSslSocket(host.hostAddress ?: host.hostName, port, DEFAULT_CONNECT_TIMEOUT_MS)

    override fun getDefaultCipherSuites(): Array<String> = arrayOf("TLS_AES_128_GCM_SHA256")
    override fun getSupportedCipherSuites(): Array<String> = arrayOf("TLS_AES_128_GCM_SHA256")

    companion object {
        private const val DEFAULT_CONNECT_TIMEOUT_MS = 12_000

        /** System CA trust store used by OkHttp for chain + hostname verification. */
        fun systemTrustManager(): X509TrustManager {
            val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            factory.init(null as KeyStore?)
            return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
        }

        /**
         * Single source of truth for every HTTP client in the app (API + CDN images),
         * so all TLS handshakes come from the same restored BoringSSL stack as the
         * original libflutter.so: HTTP/1.1, no ALPN, 18-suite default preference list.
         */
        fun newOkHttpClientBuilder(): OkHttpClient.Builder = OkHttpClient.Builder()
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
            .sslSocketFactory(BukaSslSocketFactory(), systemTrustManager())
            .retryOnConnectionFailure(true)
    }
}
