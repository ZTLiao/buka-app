package com.buka.reborn.data.remote.ssl

/**
 * JNI bridge to the exact BoringSSL revision statically linked in the original
 * CopyManga libflutter.so (Flutter 3.13.0 engine / Dart 3.1.0):
 *   boringssl@74646566e93de7551bfdfc5f49de7462f13d1d05
 */
object BukaTlsNative {
    init {
        System.loadLibrary("buka_tls")
    }

    external fun nativeVersion(): String
    external fun nativeNewContext(): Long
    external fun nativeConnect(ctx: Long, host: String, port: Int, timeoutMs: Int): Long
    external fun nativeConnectFd(ctx: Long, rawFd: Int, host: String): Long
    external fun nativeSetTimeout(handle: Long, timeoutMs: Int)
    external fun nativeRead(handle: Long, buffer: ByteArray, offset: Int, length: Int): Int
    external fun nativeWrite(handle: Long, buffer: ByteArray, offset: Int, length: Int): Int
    external fun nativePeerCertificates(handle: Long): Array<ByteArray>?
    external fun nativeCipherName(handle: Long): String?
    external fun nativeClose(handle: Long)

    val context: Long by lazy { nativeNewContext() }
}
