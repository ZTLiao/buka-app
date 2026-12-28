// BoringSSL 74646566e93de7551bfdfc5f49de7462f13d1d05 (Flutter 3.13.0 engine
// 1ac611c64eadbd93c5f5aba5494b8fc3b35ee952 / Dart 3.1.0) TLS client bridge.
//
// Reproduces the original CopyManga App's libflutter.so SSL_CTX behaviour:
//   - TLS_client_method(), min version TLS 1.2, max TLS 1.3
//   - GREASE disabled (Dart SecurityContext default)
//   - Default BoringSSL cipher preference list (18 suites)
//   - Default BoringSSL extension order (no ALPN, no status_request)
//   - SNI from host, certificate verification delegated to OkHttp TrustManager
//
// 句柄安全（避免闪崩）：
//   OkHttp 取消请求时会在读线程仍阻塞在 SSL_read 的时候从另一个线程 close()
//   套接字。早期实现直接 SSL_free + delete，会造成 use-after-free →
//   SIGSEGV（nativeRead 空指针崩溃）。现在所有连接都登记在全局句柄表里，
//   read/write/close 走引用计数：close 只把句柄摘掉并 shutdown(fd) 唤醒阻塞的
//   读，等所有在途操作返回后才真正 SSL_free / close(fd) / delete。
//
#include <jni.h>
#include <openssl/ssl.h>
#include <openssl/x509.h>
#include <openssl/err.h>
#include <sys/socket.h>
#include <sys/time.h>
#include <linux/in.h>
#include <linux/tcp.h>
#include <netdb.h>
#include <unistd.h>
#include <poll.h>
#include <fcntl.h>
#include <errno.h>
#include <cstring>
#include <string>
#include <mutex>
#include <unordered_map>

namespace {

struct Connection {
    SSL* ssl;
    int fd;
    int refs;         // 由 g_mu 保护
    bool closing;     // 由 g_mu 保护
};

std::mutex g_mu;
std::unordered_map<jlong, Connection*> g_conns;
jlong g_next_handle = 1;

SSL_CTX* g_ctx = nullptr;

SSL_CTX* context() {
    if (g_ctx != nullptr) return g_ctx;
    SSL_CTX* ctx = SSL_CTX_new(TLS_client_method());
    if (ctx == nullptr) return nullptr;
    SSL_CTX_set_min_proto_version(ctx, TLS1_2_VERSION);
    SSL_CTX_set_grease_enabled(ctx, 0);
    // OkHttp's X509ExtendedTrustManager performs chain and hostname verification.
    SSL_CTX_set_verify(ctx, SSL_VERIFY_NONE, nullptr);
    g_ctx = ctx;
    return ctx;
}

jlong register_connection(Connection* c) {
    std::lock_guard<std::mutex> lk(g_mu);
    jlong id = g_next_handle++;
    if (g_next_handle <= 0) g_next_handle = 1;
    c->refs = 1;          // 句柄表自己持有一份引用
    c->closing = false;
    g_conns[id] = c;
    return id;
}

/** 取一份引用；句柄已被关闭/无效时返回 nullptr。 */
Connection* acquire(jlong handle) {
    if (handle == 0) return nullptr;
    std::lock_guard<std::mutex> lk(g_mu);
    auto it = g_conns.find(handle);
    if (it == g_conns.end()) return nullptr;
    Connection* c = it->second;
    if (c == nullptr || c->closing) return nullptr;
    c->refs++;
    return c;
}

void destroy_connection(Connection* c) {
    if (c == nullptr) return;
    if (c->ssl != nullptr) {
        // 不调用 SSL_shutdown：fd 已 shutdown，避免在对端无响应时阻塞。
        SSL_free(c->ssl);
        c->ssl = nullptr;
    }
    if (c->fd >= 0) {
        close(c->fd);
        c->fd = -1;
    }
    delete c;
}

/** 释放一份引用，最后一个引用返回时销毁连接。 */
void release(Connection* c) {
    if (c == nullptr) return;
    bool last = false;
    {
        std::lock_guard<std::mutex> lk(g_mu);
        c->refs--;
        last = c->refs <= 0;
    }
    if (last) destroy_connection(c);
}

int connect_tcp(const char* host, int port, int timeout_ms) {
    char port_str[16];
    snprintf(port_str, sizeof(port_str), "%d", port);
    addrinfo hints{};
    hints.ai_family = AF_UNSPEC;
    hints.ai_socktype = SOCK_STREAM;
    hints.ai_flags = AI_ADDRCONFIG;
    addrinfo* res = nullptr;
    if (getaddrinfo(host, port_str, &hints, &res) != 0 || res == nullptr) return -1;

    int connected_fd = -1;
    for (addrinfo* ai = res; ai != nullptr; ai = ai->ai_next) {
        int fd = socket(ai->ai_family, ai->ai_socktype, ai->ai_protocol);
        if (fd < 0) continue;
        int flags = fcntl(fd, F_GETFL, 0);
        if (flags >= 0) fcntl(fd, F_SETFL, flags | O_NONBLOCK);
        int rc = ::connect(fd, ai->ai_addr, ai->ai_addrlen);
        if (rc != 0 && errno != EINPROGRESS) {
            close(fd);
            continue;
        }
        if (rc != 0) {
            pollfd pfd{fd, POLLOUT, 0};
            int pr = poll(&pfd, 1, timeout_ms > 0 ? timeout_ms : 10000);
            if (pr <= 0) {
                close(fd);
                continue;
            }
            int so_error = 0;
            socklen_t len = sizeof(so_error);
            if (getsockopt(fd, SOL_SOCKET, SO_ERROR, &so_error, &len) != 0 || so_error != 0) {
                close(fd);
                continue;
            }
        }
        if (flags >= 0) fcntl(fd, F_SETFL, flags); // restore blocking mode
        int one = 1;
        setsockopt(fd, IPPROTO_TCP, TCP_NODELAY, &one, sizeof(one));
        connected_fd = fd;
        break;
    }
    freeaddrinfo(res);
    return connected_fd;
}

void throw_io_exception(JNIEnv* env, const char* message) {
    jclass cls = env->FindClass("java/io/IOException");
    if (cls != nullptr) {
        env->ThrowNew(cls, message);
        env->DeleteLocalRef(cls);
    }
}

jlong handshake_fd(JNIEnv* env, SSL_CTX* ctx, int fd, const std::string& host) {
    if (ctx == nullptr) {
        close(fd);
        throw_io_exception(env, "BoringSSL context is not initialized");
        return 0;
    }
    int flags = fcntl(fd, F_GETFL, 0);
    if (flags >= 0) fcntl(fd, F_SETFL, flags & ~O_NONBLOCK);
    int one = 1;
    setsockopt(fd, IPPROTO_TCP, TCP_NODELAY, &one, sizeof(one));

    SSL* ssl = SSL_new(ctx);
    if (ssl == nullptr) {
        close(fd);
        throw_io_exception(env, "SSL_new failed");
        return 0;
    }
    // Only DNS names carry SNI (RFC 6066); IP literals are not sent as SNI.
    bool is_ip = host.find(':') != std::string::npos ||
                 (host.find_first_not_of("0123456789.") == std::string::npos);
    if (!is_ip && SSL_set_tlsext_host_name(ssl, host.c_str()) != 1) {
        SSL_free(ssl);
        close(fd);
        throw_io_exception(env, "SSL_set_tlsext_host_name failed");
        return 0;
    }
    SSL_set_fd(ssl, fd);
    int ret = SSL_connect(ssl);
    if (ret != 1) {
        int ssl_err = SSL_get_error(ssl, ret);
        int saved_errno = errno;
        unsigned long err = ERR_get_error();
        char err_buf[256] = {0};
        if (err != 0) ERR_error_string_n(err, err_buf, sizeof(err_buf));
        char msg[512];
        snprintf(msg, sizeof(msg),
                 "BoringSSL handshake failed: ssl_error=%d errno=%d (%s) err=%s",
                 ssl_err, saved_errno, strerror(saved_errno), err_buf);
        SSL_free(ssl);
        close(fd);
        throw_io_exception(env, msg);
        return 0;
    }
    Connection* c = new Connection{ssl, fd, 1, false};
    return register_connection(c);
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_buka_reborn_data_remote_ssl_BukaTlsNative_nativeVersion(JNIEnv* env, jclass) {
    return env->NewStringUTF(OpenSSL_version(OPENSSL_VERSION));
}

JNIEXPORT jlong JNICALL
Java_com_buka_reborn_data_remote_ssl_BukaTlsNative_nativeConnect(
        JNIEnv* env, jclass, jlong ctx_handle, jstring host_j, jint port_j, jint timeout_ms) {
    if (host_j == nullptr) {
        throw_io_exception(env, "host is null");
        return 0;
    }
    const char* host = env->GetStringUTFChars(host_j, nullptr);
    if (host == nullptr) return 0;
    std::string host_copy(host);
    env->ReleaseStringUTFChars(host_j, host);

    int fd = connect_tcp(host_copy.c_str(), static_cast<int>(port_j), static_cast<int>(timeout_ms));
    if (fd < 0) {
        throw_io_exception(env, "BoringSSL TCP connect failed");
        return 0;
    }
    return handshake_fd(env, reinterpret_cast<SSL_CTX*>(ctx_handle), fd, host_copy);
}

/** Takes ownership of a dup() of OkHttp's already-connected raw socket fd. */
JNIEXPORT jlong JNICALL
Java_com_buka_reborn_data_remote_ssl_BukaTlsNative_nativeConnectFd(
        JNIEnv* env, jclass, jlong ctx_handle, jint raw_fd, jstring host_j) {
    if (host_j == nullptr) {
        throw_io_exception(env, "host is null");
        return 0;
    }
    const char* host = env->GetStringUTFChars(host_j, nullptr);
    if (host == nullptr) return 0;
    std::string host_copy(host);
    env->ReleaseStringUTFChars(host_j, host);

    int fd = dup(raw_fd);
    if (fd < 0) {
        throw_io_exception(env, "dup socket fd failed");
        return 0;
    }
    return handshake_fd(env, reinterpret_cast<SSL_CTX*>(ctx_handle), fd, host_copy);
}

JNIEXPORT void JNICALL
Java_com_buka_reborn_data_remote_ssl_BukaTlsNative_nativeSetTimeout(
        JNIEnv*, jclass, jlong handle, jint timeout_ms) {
    Connection* c = acquire(handle);
    if (c == nullptr) return;
    if (c->fd >= 0) {
        timeval tv{};
        tv.tv_sec = timeout_ms / 1000;
        tv.tv_usec = (timeout_ms % 1000) * 1000;
        setsockopt(c->fd, SOL_SOCKET, SO_RCVTIMEO, &tv, sizeof(tv));
        setsockopt(c->fd, SOL_SOCKET, SO_SNDTIMEO, &tv, sizeof(tv));
    }
    release(c);
}

JNIEXPORT jint JNICALL
Java_com_buka_reborn_data_remote_ssl_BukaTlsNative_nativeWrite(
        JNIEnv* env, jclass, jlong handle, jbyteArray data, jint off, jint len) {
    Connection* c = acquire(handle);
    if (c == nullptr) return -2;
    if (data == nullptr || len <= 0 || c->ssl == nullptr) {
        release(c);
        return -2;
    }
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (bytes == nullptr) {
        release(c);
        return -2;
    }
    int n = SSL_write(c->ssl, bytes + off, len);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    int result;
    if (n > 0) result = n;
    else result = SSL_get_error(c->ssl, n) == SSL_ERROR_ZERO_RETURN ? -1 : -2;
    release(c);
    return result;
}

JNIEXPORT jint JNICALL
Java_com_buka_reborn_data_remote_ssl_BukaTlsNative_nativeRead(
        JNIEnv* env, jclass, jlong handle, jbyteArray buffer, jint off, jint len) {
    Connection* c = acquire(handle);
    if (c == nullptr) return -2;
    if (buffer == nullptr || len <= 0 || c->ssl == nullptr) {
        release(c);
        return -2;
    }
    jbyte* bytes = env->GetByteArrayElements(buffer, nullptr);
    if (bytes == nullptr) {
        release(c);
        return -2;
    }
    int n = SSL_read(c->ssl, bytes + off, len);
    env->ReleaseByteArrayElements(buffer, bytes, 0);
    int result;
    if (n > 0) result = n;
    else result = SSL_get_error(c->ssl, n) == SSL_ERROR_ZERO_RETURN ? -1 : -2;
    release(c);
    return result;
}

JNIEXPORT jobjectArray JNICALL
Java_com_buka_reborn_data_remote_ssl_BukaTlsNative_nativePeerCertificates(
        JNIEnv* env, jclass, jlong handle) {
    Connection* c = acquire(handle);
    if (c == nullptr || c->ssl == nullptr) {
        if (c != nullptr) release(c);
        return nullptr;
    }
    jobjectArray result = nullptr;
    STACK_OF(X509)* chain = SSL_get_peer_cert_chain(c->ssl);
    int count = chain != nullptr ? sk_X509_num(chain) : 0;
    if (count > 0) {
        jclass byte_array_cls = env->FindClass("[B");
        if (byte_array_cls != nullptr) {
            result = env->NewObjectArray(count, byte_array_cls, nullptr);
            for (int i = 0; i < count; ++i) {
                X509* cert = sk_X509_value(chain, i);
                unsigned char* der = nullptr;
                int der_len = i2d_X509(cert, &der);
                if (der_len <= 0) continue;
                jbyteArray arr = env->NewByteArray(der_len);
                env->SetByteArrayRegion(arr, 0, der_len, reinterpret_cast<const jbyte*>(der));
                env->SetObjectArrayElement(result, i, arr);
                env->DeleteLocalRef(arr);
                OPENSSL_free(der);
            }
            env->DeleteLocalRef(byte_array_cls);
        }
    }
    release(c);
    return result;
}

JNIEXPORT jstring JNICALL
Java_com_buka_reborn_data_remote_ssl_BukaTlsNative_nativeCipherName(
        JNIEnv* env, jclass, jlong handle) {
    Connection* c = acquire(handle);
    if (c == nullptr || c->ssl == nullptr) {
        if (c != nullptr) release(c);
        return nullptr;
    }
    const SSL_CIPHER* cipher = SSL_get_current_cipher(c->ssl);
    jstring name = cipher != nullptr ? env->NewStringUTF(SSL_CIPHER_get_name(cipher)) : nullptr;
    release(c);
    return name;
}

JNIEXPORT jlong JNICALL
Java_com_buka_reborn_data_remote_ssl_BukaTlsNative_nativeNewContext(JNIEnv*, jclass) {
    return reinterpret_cast<jlong>(context());
}

JNIEXPORT void JNICALL
Java_com_buka_reborn_data_remote_ssl_BukaTlsNative_nativeClose(JNIEnv*, jclass, jlong handle) {
    if (handle == 0) return;
    Connection* c = nullptr;
    int fd = -1;
    {
        std::lock_guard<std::mutex> lk(g_mu);
        auto it = g_conns.find(handle);
        if (it == g_conns.end()) return;   // 已经关闭过，重复 close 安全返回
        c = it->second;
        g_conns.erase(it);
        if (c != nullptr) {
            c->closing = true;
            fd = c->fd;
        }
    }
    if (c == nullptr) return;
    // 唤醒仍在阻塞的 SSL_read / SSL_write，让它们尽快返回并释放引用。
    if (fd >= 0) shutdown(fd, SHUT_RDWR);
    release(c);   // 释放句柄表持有的那一份引用
}

} // extern "C"
